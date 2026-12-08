package fr.modpack.personalbeacons;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

final class BeaconActions {
    private static final String COOLDOWNS = "personalbeacons:cooldowns";
    private static final String DROPPED_BY = "personalbeacons:dropped_by";
    private static final String DROP_TIME = "personalbeacons:drop_time";
    private static final TagKey<Item> MAGNET_IGNORED = TagKey.create(Registries.ITEM,
        ResourceLocation.fromNamespaceAndPath(PersonalBeacons.ID, "magnet_ignored"));
    private static final Map<MinecraftServer, Map<UUID, Set<BeaconTile>>> SOURCES = new IdentityHashMap<>();

    private BeaconActions() {}

    static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, BeaconActions::onDamage);
        bus.addListener(BeaconActions::onTick);
        bus.addListener(BeaconActions::onToss);
        bus.addListener((ServerStoppingEvent event) -> SOURCES.remove(event.getServer()));
    }

    static void add(MinecraftServer server, UUID owner, BeaconTile beacon) {
        SOURCES.computeIfAbsent(server, key -> new HashMap<>())
            .computeIfAbsent(owner, key -> new HashSet<>()).add(beacon);
    }

    static void remove(MinecraftServer server, UUID owner, BeaconTile beacon) {
        Map<UUID, Set<BeaconTile>> owners = SOURCES.get(server);
        Set<BeaconTile> beacons = owners == null ? null : owners.get(owner);
        if (beacons != null && beacons.remove(beacon) && beacons.isEmpty()) {
            owners.remove(owner);
        }
    }

    private static Set<BeaconTile> sources(ServerPlayer player) {
        Map<UUID, Set<BeaconTile>> owners = SOURCES.get(player.server);
        return owners == null ? Set.of() : owners.getOrDefault(player.getUUID(), Set.of());
    }

    @Nullable
    private static BeaconTile source(ServerPlayer player, Modifier modifier) {
        BeaconTile best = null;
        int cost = BeaconConfig.activationCost(modifier);
        for (BeaconTile beacon : sources(player)) {
            if (isReady(beacon, modifier) && (best == null || beacon.canSpend(cost))) {
                best = beacon;
                if (best.canSpend(cost)) {
                    break;
                }
            }
        }
        return best;
    }

    private static boolean isReady(BeaconTile beacon, Modifier modifier) {
        return beacon.getLevel() instanceof ServerLevel level && beacon.canActivate(level) && beacon.hasModule(modifier);
    }

    static boolean activate(ServerPlayer player, @Nullable BeaconTile beacon, Modifier modifier,
                            boolean report, BooleanSupplier effect) {
        if (!player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (beacon == null || !beacon.isOwner(player) || !isReady(beacon, modifier)) {
            return fail(player, report, "offline");
        }
        int cost = BeaconConfig.activationCost(modifier);
        long now = player.server.overworld().getGameTime();
        CompoundTag data = player.getPersistentData();
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag cooldowns = persisted.getCompound(COOLDOWNS);
        long remaining = cooldowns.getLong(modifier.suffix) - now;
        if (remaining > 0) {
            return fail(player, report, "cooldown", (remaining + 19) / 20);
        }
        if (!beacon.canSpend(cost)) {
            return fail(player, report, "energy");
        }
        if (!effect.getAsBoolean()) {
            return false;
        }
        beacon.spend(cost);
        int duration = BeaconConfig.cooldown(modifier);
        if (duration > 0) {
            cooldowns.putLong(modifier.suffix, now + duration);
            persisted.put(COOLDOWNS, cooldowns);
            data.put(Player.PERSISTED_NBT_TAG, persisted);
        }
        return true;
    }

    static boolean fail(ServerPlayer player, boolean report, String reason, Object... args) {
        if (report) {
            player.displayClientMessage(Component.translatable("personalbeacons.action." + reason, args), true);
        }
        return false;
    }

    static void thrust(ServerPlayer player) {
        if (!player.isFallFlying()) {
            fail(player, true, "gliding");
            return;
        }
        activate(player, source(player, Modifier.ELYTRA_THRUST), Modifier.ELYTRA_THRUST, true, () -> {
            Vec3 velocity = player.getDeltaMovement().add(player.getLookAngle().scale(1.0));
            player.setDeltaMovement(velocity.lengthSqr() > 9.0 ? velocity.normalize().scale(3.0) : velocity);
            player.hurtMarked = true;
            return true;
        });
    }

    private static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getNewDamage() <= 0) {
            return;
        }
        Modifier modifier;
        double damageFactor;
        if (event.getSource().is(DamageTypes.FALL)) {
            modifier = Modifier.SHOCK_ABSORBER;
            damageFactor = 0.25;
        } else if (!event.getSource().is(DamageTypes.FELL_OUT_OF_WORLD)
            && !event.getSource().is(DamageTypes.GENERIC_KILL)
            && event.getNewDamage() >= BeaconConfig.ARMOR_THRESHOLD.get()) {
            modifier = Modifier.ADAPTIVE_ARMOR;
            damageFactor = 0.5;
        } else {
            return;
        }
        activate(player, source(player, modifier), modifier, false, () -> {
            event.setNewDamage((float) (event.getNewDamage() * damageFactor));
            return true;
        });
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()
            || sources(player).isEmpty()) {
            return;
        }
        if (player.tickCount % 5 == 0 && !player.isShiftKeyDown()) {
            magnet(player);
        }
        if (player.tickCount % 20 == 0) {
            purge(player);
        }
    }

    private static void purge(ServerPlayer player) {
        BeaconTile beacon = source(player, Modifier.PURGE);
        if (beacon == null) {
            return;
        }
        for (MobEffectInstance instance : new ArrayList<>(player.getActiveEffects())) {
            if (instance.getEffect().value().isBeneficial() || !BeaconConfig.PURGE_EFFECTS.get()
                .contains(instance.getEffect().unwrapKey().orElseThrow().location().toString())) {
                continue;
            }
            activate(player, beacon, Modifier.PURGE, false, () -> player.removeEffect(instance.getEffect()));
            return;
        }
    }

    private static void onToss(ItemTossEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player) {
            CompoundTag data = event.getEntity().getPersistentData();
            data.putUUID(DROPPED_BY, player.getUUID());
            data.putLong(DROP_TIME, player.server.overworld().getGameTime());
        }
    }

    private static void magnet(ServerPlayer player) {
        List<BeaconTile> magnets = sources(player).stream().filter(beacon -> beacon.options.magnetEnabled
            && isReady(beacon, Modifier.FILTERED_MAGNET) && beacon.canSpend(BeaconConfig.activationCost(Modifier.FILTERED_MAGNET)))
            .toList();
        if (magnets.isEmpty()) {
            return;
        }
        int radius = BeaconConfig.MAGNET_RADIUS.get();
        List<ItemEntity> items = player.serverLevel().getEntitiesOfClass(ItemEntity.class,
            player.getBoundingBox().inflate(radius), item -> canAttract(player, item, radius));
        items.sort(Comparator.comparingDouble(player::distanceToSqr));
        int attracted = 0;
        for (ItemEntity item : items) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item.getItem().getItem());
            for (BeaconTile beacon : magnets) {
                if ((!beacon.options.magnetItems.isEmpty() && !beacon.options.magnetItems.contains(id))
                    || !activate(player, beacon, Modifier.FILTERED_MAGNET, false, () -> pull(player, item))) {
                    continue;
                }
                if (++attracted == 4) {
                    return;
                }
                break;
            }
        }
    }

    private static boolean pull(ServerPlayer player, ItemEntity item) {
        Vec3 offset = player.position().add(0, 0.4, 0).subtract(item.position());
        item.setDeltaMovement(offset.scale(Math.min(0.35, 0.85 / offset.length())));
        item.hasImpulse = true;
        return true;
    }

    private static boolean canAttract(ServerPlayer player, ItemEntity item, int radius) {
        CompoundTag data = item.getPersistentData();
        return item.isAlive() && !item.hasPickUpDelay() && !item.getItem().is(MAGNET_IGNORED)
            && (item.getTarget() == null || item.getTarget().equals(player.getUUID()))
            && (!data.hasUUID(DROPPED_BY) || data.getUUID(DROPPED_BY).equals(player.getUUID())
                || player.server.overworld().getGameTime() - data.getLong(DROP_TIME) >= 100)
            && player.distanceToSqr(item) <= radius * radius && player.distanceToSqr(item) > 0.25
            && player.hasLineOfSight(item);
    }
}

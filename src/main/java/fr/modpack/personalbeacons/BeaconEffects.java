package fr.modpack.personalbeacons;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

public final class BeaconEffects {
    private static final int POTION_DURATION = 600;
    private static final int ZONE_DURATION = 60;
    // Vanilla pulses at 200 ticks or less. Leave two refresh cycles of headroom.
    private static final int ZONE_NIGHT_VISION_DURATION = 260;
    private static final float BASE_FLIGHT_SPEED = 0.05F;
    private static final float FLIGHT_SPEED_PER_MODULE = 0.01F;

    private static final String FLIGHT_OVERLAY = "personalbeacons:flight_overlay";
    private static final String ORIGINAL_SPEED = "personalbeacons:pre_beacon_flying_speed";
    private static final ResourceLocation FLIGHT_ID =
            ResourceLocation.fromNamespaceAndPath("personalbeacons", "creative_flight");
    private static final AttributeModifier FLIGHT_MODIFIER =
            new AttributeModifier(FLIGHT_ID, 1D, AttributeModifier.Operation.ADD_VALUE);
    private static final Map<MinecraftServer, FlightRegistry> REGISTRIES = new IdentityHashMap<>();

    private BeaconEffects() {
    }

    public static void register(IEventBus gameBus) {
        gameBus.addListener(BeaconEffects::onLogin);
        gameBus.addListener(BeaconEffects::onLogout);
        gameBus.addListener(EventPriority.LOWEST, BeaconEffects::onDeath);
        gameBus.addListener(BeaconEffects::onClone);
        gameBus.addListener(BeaconEffects::onRespawn);
        gameBus.addListener(BeaconEffects::onDimensionChange);
        gameBus.addListener(BeaconEffects::onServerStopping);
    }

    public static void apply(ServerLevel world, BlockPos controller, ServerPlayer owner,
                             int tier, Map<BeaconModule, Integer> modifiers) {
        if (!owner.isAlive()) {
            revoke(world, controller);
            return;
        }

        for (Map.Entry<BeaconModule, Integer> entry : modifiers.entrySet()) {
            Holder<MobEffect> potion = entry.getKey().potion();
            int level = Math.min(tier, entry.getValue());
            if (potion != null && level > 0) {
                applyPotion(owner, potion, level - 1, potion.equals(MobEffects.HEALTH_BOOST), POTION_DURATION);
            }
        }

        boolean grantsFlight = modifiers.getOrDefault(Modifier.CREATIVE_FLIGHT, 0) > 0;
        int speedModules = modifiers.getOrDefault(Modifier.FLIGHT_SPEED, 0);
        if (!grantsFlight && speedModules <= 0) {
            revoke(world, controller);
            return;
        }

        float speed = speedModules > 0 ? BASE_FLIGHT_SPEED + speedModules * FLIGHT_SPEED_PER_MODULE : 0F;
        MinecraftServer server = world.getServer();
        REGISTRIES.computeIfAbsent(server, unused -> new FlightRegistry()).setContribution(
                server, new Source(world, controller), owner, new FlightContribution(grantsFlight, speed));
    }

    static void applyZone(ServerPlayer player, int tier, Map<BeaconModule, Integer> installed, Set<BeaconModule> shared) {
        for (BeaconModule effect : shared) {
            Holder<MobEffect> potion = effect.potion();
            int level = Math.min(tier, installed.getOrDefault(effect, 0));
            if (potion != null && level > 0) {
                int duration = potion.equals(MobEffects.NIGHT_VISION) ? ZONE_NIGHT_VISION_DURATION : ZONE_DURATION;
                applyPotion(player, potion, level - 1, potion.equals(MobEffects.HEALTH_BOOST), duration);
            }
        }
    }

    private static void applyPotion(ServerPlayer owner, Holder<MobEffect> potion, int amplifier,
                                    boolean preserveHealth, int duration) {
        int refreshAt = duration == ZONE_NIGHT_VISION_DURATION ? 240 : duration / 2;
        MobEffectInstance existing = owner.getEffect(potion);
        if (existing != null && (existing.getAmplifier() > amplifier
                || (existing.getAmplifier() == amplifier && (existing.isInfiniteDuration()
                || existing.getDuration() >= refreshAt)))) {
            return;
        }

        float currentHealth = owner.getHealth();
        owner.addEffect(new MobEffectInstance(potion, duration, amplifier, false, false, true));
        if (preserveHealth) {
            owner.setHealth(currentHealth);
        }
    }

    public static void revoke(ServerLevel world, BlockPos controller) {
        MinecraftServer server = world.getServer();
        FlightRegistry registry = REGISTRIES.get(server);
        if (registry != null) {
            registry.removeSource(server, new Source(world, controller));
        }
    }

    public static void reset(MinecraftServer server) {
        REGISTRIES.remove(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            updateFlight(player, false, 0F, false);
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        reset(event.getServer());
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayer(player);
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayer(player);
        }
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayer(player);
        }
    }

    private static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath() && event.getEntity() instanceof ServerPlayer player) {
            // Returning from the End replaces the player while its distant beacons may remain active.
            CompoundTag oldData = event.getOriginal().getPersistentData();
            CompoundTag newData = player.getPersistentData();
            if (oldData.getBoolean(FLIGHT_OVERLAY)) {
                newData.putBoolean(FLIGHT_OVERLAY, true);
            }
            if (oldData.contains(ORIGINAL_SPEED)) {
                newData.putFloat(ORIGINAL_SPEED, oldData.getFloat(ORIGINAL_SPEED));
            }
        }
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (event.isEndConquered()) {
                refreshPlayer(player);
            } else {
                clearPlayer(player);
            }
        }
    }

    private static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refreshPlayer(player);
        }
    }

    private static void clearPlayer(ServerPlayer player) {
        FlightRegistry registry = REGISTRIES.get(player.serverLevel().getServer());
        if (registry != null) {
            registry.removePlayer(player.getUUID());
        }
        updateFlight(player, false, 0F, false);
    }

    private static void refreshPlayer(ServerPlayer player) {
        FlightRegistry registry = REGISTRIES.get(player.serverLevel().getServer());
        if (registry != null) {
            registry.updatePlayer(player, true);
        } else {
            updateFlight(player, false, 0F, false);
        }
    }

    private static void updateFlight(ServerPlayer player, boolean grantsFlight, float speed, boolean resend) {
        Abilities abilities = player.getAbilities();
        CompoundTag data = player.getPersistentData();
        AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        boolean changed = false;

        if (grantsFlight && flight != null) {
            if (!flight.hasModifier(FLIGHT_ID)) {
                flight.addTransientModifier(FLIGHT_MODIFIER);
                data.putBoolean(FLIGHT_OVERLAY, true);
            }
        } else {
            boolean hadFlight = data.getBoolean(FLIGHT_OVERLAY);
            if (flight != null) {
                hadFlight |= flight.removeModifier(FLIGHT_ID);
            }
            data.remove(FLIGHT_OVERLAY);
            if (hadFlight && abilities.flying && !player.mayFly()) {
                abilities.flying = false;
                changed = true;
            }
        }

        // The transient permission never enters the player save. Flying speed does, so keep its baseline.
        if (speed > 0F && !data.contains(ORIGINAL_SPEED)) {
            data.putFloat(ORIGINAL_SPEED, abilities.getFlyingSpeed());
        }
        if (data.contains(ORIGINAL_SPEED)) {
            if (speed <= 0F) {
                speed = data.getFloat(ORIGINAL_SPEED);
                data.remove(ORIGINAL_SPEED);
            }
            if (Float.compare(abilities.getFlyingSpeed(), speed) != 0) {
                abilities.setFlyingSpeed(speed);
                changed = true;
            }
        }

        if ((changed || resend) && player.connection != null) {
            player.onUpdateAbilities();
        }
    }

    private static final class FlightRegistry {
        private final Map<Source, UUID> owners = new HashMap<>();
        private final Map<UUID, Map<Source, FlightContribution>> contributions = new HashMap<>();

        private void setContribution(MinecraftServer server, Source source, ServerPlayer owner,
                                     FlightContribution contribution) {
            UUID ownerId = owner.getUUID();
            UUID previousOwner = owners.get(source);
            if (previousOwner != null && !previousOwner.equals(ownerId)) {
                removeSource(server, source);
            }
            owners.put(source, ownerId);
            contributions.computeIfAbsent(ownerId, unused -> new HashMap<>()).put(source, contribution);
            updatePlayer(owner, false);
        }

        private void removeSource(MinecraftServer server, Source source) {
            UUID ownerId = owners.remove(source);
            if (ownerId == null) {
                return;
            }
            Map<Source, FlightContribution> bySource = contributions.get(ownerId);
            bySource.remove(source);
            if (bySource.isEmpty()) {
                contributions.remove(ownerId);
            }
            ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
            if (owner != null) {
                updatePlayer(owner, false);
            }
        }

        private void removePlayer(UUID ownerId) {
            Map<Source, FlightContribution> removed = contributions.remove(ownerId);
            if (removed != null) {
                removed.keySet().forEach(owners::remove);
            }
        }

        private void updatePlayer(ServerPlayer player, boolean resend) {
            Map<Source, FlightContribution> bySource = contributions.get(player.getUUID());
            boolean grantsFlight = false;
            float speed = 0F;
            if (bySource != null) {
                for (FlightContribution contribution : bySource.values()) {
                    grantsFlight |= contribution.grantsFlight();
                    speed = Math.max(speed, contribution.speed());
                }
            }
            updateFlight(player, grantsFlight, speed, resend && (grantsFlight || speed > 0F));
        }
    }

    private record FlightContribution(boolean grantsFlight, float speed) {
    }

    private record Source(ResourceKey<Level> dimension, BlockPos position) {
        private Source(ServerLevel world, BlockPos position) {
            this(world.dimension(), position.immutable());
        }
    }
}

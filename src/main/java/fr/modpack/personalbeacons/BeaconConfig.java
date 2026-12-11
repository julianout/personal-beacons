package fr.modpack.personalbeacons;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

public final class BeaconConfig {
    private static final Map<Modifier, ModConfigSpec.IntValue> COSTS = new EnumMap<>(Modifier.class);
    private static final Map<Modifier, ActionConfig> ACTIONS = new EnumMap<>(Modifier.class);
    private static final Map<Modifier, ModConfigSpec.BooleanValue> ENABLED = new EnumMap<>(Modifier.class);
    private static final Map<Modifier, ModConfigSpec.IntValue> MINIMUM_TIERS = new EnumMap<>(Modifier.class);
    private static final AtomicLong RELOAD_REVISION = new AtomicLong();
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue CAPACITY;
    static final ModConfigSpec.IntValue BASE_COST;
    static final ModConfigSpec.BooleanValue PROTECT_STRUCTURE;
    static final ModConfigSpec.DoubleValue ARMOR_THRESHOLD;
    static final ModConfigSpec.IntValue MAGNET_RADIUS;
    static final ModConfigSpec.IntValue ZONE_RADIUS_PER_TIER;
    static final ModConfigSpec.BooleanValue SHARING_ENABLED;
    static final ModConfigSpec.IntValue SHARING_PLAYERS_PER_BLOCK;
    static final ModConfigSpec.IntValue SHARING_ENERGY_PER_PLAYER;
    static final ModConfigSpec.BooleanValue RECALL_CROSS_DIMENSION;
    static final ModConfigSpec.ConfigValue<List<? extends String>> RECALL_DIMENSIONS;
    static final ModConfigSpec.ConfigValue<List<? extends String>> PURGE_EFFECTS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("energy");
        CAPACITY = builder.comment("Forge Energy buffer of each controller.")
            .defineInRange("capacity", 1_000_000, 1, Integer.MAX_VALUE);
        BASE_COST = builder.comment("FE per server tick with at least one active module installed.")
            .defineInRange("baseCost", 512, 0, 1_000_000);
        builder.pop();
        builder.push("permissions");
        PROTECT_STRUCTURE = builder.comment("Only the owner may alter a controller or its bound components.")
            .define("protectStructure", true);
        builder.pop();
        builder.comment("Additional FE per server tick for one installed block.").push("modifiers");
        for (Modifier modifier : Modifier.values()) {
            if (modifier.isActive()) {
                COSTS.put(modifier, builder.defineInRange(modifier.suffix, modifier.isAction() ? 0 : 64, 0, 8192));
            }
        }
        builder.pop();
        builder.comment("Disabled modules still fill their slot, but provide no effects or energy cost.")
            .push("modifierAvailability");
        for (Modifier modifier : Modifier.values()) {
            if (!modifier.isActive()) {
                continue;
            }
            builder.push(modifier.suffix);
            ENABLED.put(modifier, builder.define("enabled", true));
            if (!modifier.isAction()) {
                MINIMUM_TIERS.put(modifier, builder.defineInRange("minimumTier", modifier.minimumTier, 1, 6));
            }
            builder.pop();
        }
        builder.pop();
        builder.push("actions");
        for (Modifier modifier : Modifier.values()) {
            if (modifier.isAction()) {
                builder.push(modifier.suffix);
                MINIMUM_TIERS.put(modifier, builder.defineInRange("minimumTier", modifier.minimumTier, 1, 6));
                ACTIONS.put(modifier, new ActionConfig(
                    builder.defineInRange("activationFE", modifier.activationCost, 0, Integer.MAX_VALUE),
                    builder.defineInRange("cooldownTicks", modifier.cooldown, 0, 72000)
                ));
                builder.pop();
            }
        }
        ARMOR_THRESHOLD = builder.comment("Damage after armor, in health points. Two points equal one heart.")
            .defineInRange("armorThreshold", 6.0, 0.1, 1024.0);
        MAGNET_RADIUS = builder.defineInRange("magnetRadius", 5, 1, 16);
        PURGE_EFFECTS = builder.defineListAllowEmpty("purgeEffects",
            List.of("minecraft:poison", "minecraft:weakness", "minecraft:slowness", "minecraft:mining_fatigue"),
            BeaconConfig::isResourceId);
        RECALL_CROSS_DIMENSION = builder.define("recallCrossDimension", false);
        RECALL_DIMENSIONS = builder.comment("Empty allows any dimension. Otherwise both ends must be on this list.")
            .defineListAllowEmpty("recallDimensions", List.<String>of(), BeaconConfig::isResourceId);
        builder.pop();
        builder.push("zone");
        ZONE_RADIUS_PER_TIER = builder.defineInRange("radiusPerTier", 8, 1, 24);
        builder.pop();
        builder.push("sharing");
        SHARING_ENABLED = builder.comment("Allow zone sharing when a sharing block occupies a modifier slot.")
            .define("enabled", true);
        SHARING_PLAYERS_PER_BLOCK = builder.comment("Additional players per installed sharing block. 0 gives unlimited slots with at least one block.")
            .defineInRange("playersPerBlock", 1, 0, Integer.MAX_VALUE);
        SHARING_ENERGY_PER_PLAYER = builder.comment("Extra FE per guest who receives the shared potions each second. The owner is free.")
            .defineInRange("energyPerPlayer", 10_240, 0, Integer.MAX_VALUE);
        builder.pop();
        SPEC = builder.build();
    }

    private BeaconConfig() {}

    static int modifierCost(BeaconModule modifier) {
        return modifier instanceof BeaconApi.ModifierDefinition addon ? addon.energyCost() : COSTS.get(modifier).get();
    }

    public static boolean isModifierEnabled(Modifier modifier) {
        return modifier.isActive() && (!SPEC.isLoaded() || ENABLED.get(modifier).get());
    }

    public static int minimumTier(Modifier modifier) {
        return modifier.isActive() && SPEC.isLoaded() ? MINIMUM_TIERS.get(modifier).get() : modifier.minimumTier;
    }

    static boolean isModifierEnabled(BeaconModule modifier) {
        return !(modifier instanceof Modifier builtin) || isModifierEnabled(builtin);
    }

    static int minimumTier(BeaconModule modifier) {
        return modifier instanceof Modifier builtin ? minimumTier(builtin) : ((BeaconApi.ModifierDefinition) modifier).minimumTier();
    }

    static boolean allows(BeaconModule modifier, int tier) {
        return isModifierEnabled(modifier) && tier >= minimumTier(modifier);
    }

    static long reloadRevision() {
        return RELOAD_REVISION.get();
    }

    static void onReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == SPEC) {
            RELOAD_REVISION.incrementAndGet();
        }
    }

    static void onTagsUpdated(TagsUpdatedEvent event) {
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
            RELOAD_REVISION.incrementAndGet();
        }
    }

    static int activationCost(Modifier modifier) {
        return ACTIONS.get(modifier).cost().get();
    }

    static int cooldown(Modifier modifier) {
        return ACTIONS.get(modifier).cooldown().get();
    }

    private static boolean isResourceId(Object value) {
        return value instanceof String name && ResourceLocation.tryParse(name) != null;
    }

    private record ActionConfig(ModConfigSpec.IntValue cost, ModConfigSpec.IntValue cooldown) {}
}

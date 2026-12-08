package fr.modpack.personalbeacons;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

final class BeaconConfig {
    private static final Map<Modifier, ModConfigSpec.IntValue> COSTS = new EnumMap<>(Modifier.class);
    private static final Map<Modifier, ActionConfig> ACTIONS = new EnumMap<>(Modifier.class);
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue CAPACITY;
    static final ModConfigSpec.IntValue BASE_COST;
    static final ModConfigSpec.BooleanValue PROTECT_STRUCTURE;
    static final ModConfigSpec.DoubleValue ARMOR_THRESHOLD;
    static final ModConfigSpec.IntValue MAGNET_RADIUS;
    static final ModConfigSpec.IntValue ZONE_RADIUS_PER_TIER;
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
        builder.push("actions");
        for (Modifier modifier : Modifier.values()) {
            if (modifier.isAction()) {
                builder.push(modifier.suffix);
                ACTIONS.put(modifier, new ActionConfig(
                    builder.defineInRange("minimumTier", modifier.minimumTier, 1, 6),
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
        SPEC = builder.build();
    }

    private BeaconConfig() {}

    static int modifierCost(Modifier modifier) {
        return COSTS.get(modifier).get();
    }

    static int minimumTier(Modifier modifier) {
        return modifier.isAction() ? ACTIONS.get(modifier).minimumTier().get() : 1;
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

    private record ActionConfig(ModConfigSpec.IntValue minimumTier, ModConfigSpec.IntValue cost,
                                ModConfigSpec.IntValue cooldown) {}
}

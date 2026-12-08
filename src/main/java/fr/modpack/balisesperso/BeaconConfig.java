package fr.modpack.balisesperso;

import java.util.EnumMap;
import java.util.Map;
import net.neoforged.neoforge.common.ModConfigSpec;

final class BeaconConfig {
    private static final Map<Modifier, ModConfigSpec.IntValue> COSTS = new EnumMap<>(Modifier.class);
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue CAPACITY;
    static final ModConfigSpec.IntValue BASE_COST;
    static final ModConfigSpec.BooleanValue PROTECT_STRUCTURE;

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
                COSTS.put(modifier, builder.defineInRange(modifier.suffix, 64, 0, 8192));
            }
        }
        builder.pop();
        SPEC = builder.build();
    }

    private BeaconConfig() {}

    static int modifierCost(Modifier modifier) {
        return COSTS.get(modifier).get();
    }
}

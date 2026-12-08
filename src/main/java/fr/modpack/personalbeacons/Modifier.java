package fr.modpack.personalbeacons;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;

public enum Modifier {
    NEUTRAL("null"),
    SPEED("speed", () -> MobEffects.MOVEMENT_SPEED),
    HASTE("haste", () -> MobEffects.DIG_SPEED),
    STRENGTH("strength", () -> MobEffects.DAMAGE_BOOST),
    JUMP_BOOST("jump_boost", () -> MobEffects.JUMP),
    REGENERATION("regeneration", () -> MobEffects.REGENERATION),
    RESISTANCE("resistance", () -> MobEffects.DAMAGE_RESISTANCE),
    FIRE_RESISTANCE("fire_resistance", () -> MobEffects.FIRE_RESISTANCE),
    WATER_BREATHING("water_breathing", () -> MobEffects.WATER_BREATHING),
    INVISIBILITY("invisibility", () -> MobEffects.INVISIBILITY),
    NIGHT_VISION("night_vision", () -> MobEffects.NIGHT_VISION),
    HEALTH_BOOST("health_boost", () -> MobEffects.HEALTH_BOOST),
    ABSORPTION("absorption", () -> MobEffects.ABSORPTION),
    SATURATION("saturation", () -> MobEffects.SATURATION),
    GLOWING("glowing", () -> MobEffects.GLOWING),
    LUCK("luck", () -> MobEffects.LUCK),
    CREATIVE_FLIGHT("creative_flight"),
    FLIGHT_SPEED("flight_speed"),
    SHOCK_ABSORBER("shock_absorber", 1, 1500, 0),
    FILTERED_MAGNET("filtered_magnet", 2, 300, 0),
    PURGE("purge", 3, 5000, 200),
    ELYTRA_THRUST("elytra_thrust", 4, 8000, 60),
    ADAPTIVE_ARMOR("adaptive_armor", 5, 12000, 200),
    EMERGENCY_RECALL("emergency_recall", 6, 75000, 1200);

    public final String suffix;
    private final Supplier<Holder<MobEffect>> potion;
    final int minimumTier;
    final int activationCost;
    final int cooldown;

    Modifier(String suffix, @Nullable Supplier<Holder<MobEffect>> potion) {
        this(suffix, potion, 1, 0, 0);
    }

    Modifier(String suffix, int minimumTier, int activationCost, int cooldown) {
        this(suffix, null, minimumTier, activationCost, cooldown);
    }

    private Modifier(String suffix, @Nullable Supplier<Holder<MobEffect>> potion,
                     int minimumTier, int activationCost, int cooldown) {
        this.suffix = suffix;
        this.potion = potion;
        this.minimumTier = minimumTier;
        this.activationCost = activationCost;
        this.cooldown = cooldown;
    }

    Modifier(String suffix) {
        this(suffix, null);
    }

    public String blockId() {
        return "modifier_" + suffix;
    }

    public boolean isActive() {
        return this != NEUTRAL;
    }

    public boolean isPotion() {
        return potion != null;
    }

    boolean isAction() {
        return activationCost > 0;
    }

    @Nullable
    Holder<MobEffect> potion() {
        return potion == null ? null : potion.get();
    }
}

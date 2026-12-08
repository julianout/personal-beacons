package fr.modpack.balisesperso;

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
    FLIGHT_SPEED("flight_speed");

    public final String suffix;
    private final Supplier<Holder<MobEffect>> potion;

    Modifier(String suffix, @Nullable Supplier<Holder<MobEffect>> potion) {
        this.suffix = suffix;
        this.potion = potion;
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

    @Nullable
    Holder<MobEffect> potion() {
        return potion == null ? null : potion.get();
    }
}

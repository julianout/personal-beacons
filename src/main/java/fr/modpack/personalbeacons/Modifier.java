package fr.modpack.personalbeacons;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;

public enum Modifier implements BeaconModule {
    NEUTRAL("null", 0xA8A8A8),
    SPEED("speed", 0x58CAD9, () -> MobEffects.MOVEMENT_SPEED),
    HASTE("haste", 0xEEBA48, () -> MobEffects.DIG_SPEED),
    STRENGTH("strength", 0xE96764, () -> MobEffects.DAMAGE_BOOST),
    JUMP_BOOST("jump_boost", 0x82D46B, () -> MobEffects.JUMP),
    REGENERATION("regeneration", 0xF188B6, () -> MobEffects.REGENERATION),
    RESISTANCE("resistance", 0x94A7EC, () -> MobEffects.DAMAGE_RESISTANCE),
    FIRE_RESISTANCE("fire_resistance", 0xEF924C, () -> MobEffects.FIRE_RESISTANCE),
    WATER_BREATHING("water_breathing", 0x51B5EC, () -> MobEffects.WATER_BREATHING),
    INVISIBILITY("invisibility", 0xACA6CE, () -> MobEffects.INVISIBILITY),
    NIGHT_VISION("night_vision", 0xA78DE9, () -> MobEffects.NIGHT_VISION),
    HEALTH_BOOST("health_boost", 0xE87891, () -> MobEffects.HEALTH_BOOST),
    ABSORPTION("absorption", 0xE7C355, () -> MobEffects.ABSORPTION),
    SATURATION("saturation", 0xEE9C68, () -> MobEffects.SATURATION),
    GLOWING("glowing", 0xE2D575, () -> MobEffects.GLOWING),
    LUCK("luck", 0x6ECF9C, () -> MobEffects.LUCK),
    CREATIVE_FLIGHT("creative_flight", 0xB29AF5),
    FLIGHT_SPEED("flight_speed", 0x70D4E8),
    SHOCK_ABSORBER("shock_absorber", 0x73CDAA, 1, 1500, 0),
    FILTERED_MAGNET("filtered_magnet", 0xDC85D0, 2, 300, 0),
    PURGE("purge", 0x72D5AE, 3, 5000, 200),
    ELYTRA_THRUST("elytra_thrust", 0x68BCEB, 4, 8000, 60),
    ADAPTIVE_ARMOR("adaptive_armor", 0xA6B4E3, 5, 12000, 200),
    EMERGENCY_RECALL("emergency_recall", 0xECAF65, 6, 75000, 1200);

    public final String suffix;
    private final ResourceLocation id;
    private final int nameColor;
    private final Supplier<Holder<MobEffect>> potion;
    final int minimumTier;
    final int activationCost;
    final int cooldown;

    Modifier(String suffix, int nameColor, @Nullable Supplier<Holder<MobEffect>> potion) {
        this(suffix, nameColor, potion, 1, 0, 0);
    }

    Modifier(String suffix, int nameColor, int minimumTier, int activationCost, int cooldown) {
        this(suffix, nameColor, null, minimumTier, activationCost, cooldown);
    }

    private Modifier(String suffix, int nameColor, @Nullable Supplier<Holder<MobEffect>> potion,
                     int minimumTier, int activationCost, int cooldown) {
        this.suffix = suffix;
        this.id = ResourceLocation.fromNamespaceAndPath(PersonalBeacons.ID, suffix);
        this.nameColor = nameColor;
        this.potion = potion;
        this.minimumTier = minimumTier;
        this.activationCost = activationCost;
        this.cooldown = cooldown;
    }

    Modifier(String suffix, int nameColor) {
        this(suffix, nameColor, null);
    }

    @Override public ResourceLocation id() { return id; }
    @Override public Block moduleBlock() { return ModContent.MODIFIERS.get(this).get(); }
    @Override public int nameColor() { return nameColor; }
    @Override public Component lore() { return Component.translatable("personalbeacons.lore." + suffix); }
    @Override public Component effectName() { return Component.translatable("personalbeacons.effect." + suffix); }
    @Override public String storageKey() { return suffix; }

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
    public Holder<MobEffect> potion() {
        return potion == null ? null : potion.get();
    }
}

package fr.modpack.personalbeacons;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

sealed interface BeaconModule permits Modifier, BeaconApi.ModifierDefinition {
    ResourceLocation id();
    Block moduleBlock();
    int nameColor();
    Component lore();
    Component effectName();
    @Nullable Holder<MobEffect> potion();

    default boolean isActive() { return true; }
    default boolean isPotion() { return true; }
    default String storageKey() { return id().toString(); }
}

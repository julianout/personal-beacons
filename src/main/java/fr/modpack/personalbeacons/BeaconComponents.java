package fr.modpack.personalbeacons;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

final class BeaconComponents {
    private static final TagKey<Block> PANELS = tag("panels");
    private static final List<TagKey<Block>> FRAMES = IntStream.rangeClosed(1, 6)
        .mapToObj(tier -> tag("frames/tier_" + tier)).toList();
    private static final Map<Modifier, TagKey<Block>> MODIFIERS = new EnumMap<>(Modifier.class);

    static {
        for (Modifier modifier : Modifier.values()) {
            MODIFIERS.put(modifier, tag("modifiers/" + modifier.suffix));
        }
    }

    private BeaconComponents() {}

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(PersonalBeacons.ID, name));
    }

    static boolean isFrame(BlockState state, int minimumTier) {
        if (!usable(state)) {
            return false;
        }
        for (int rank = minimumTier - 1; rank < FRAMES.size(); rank++) {
            if (state.is(FRAMES.get(rank))) {
                return true;
            }
        }
        return false;
    }

    static boolean isPanel(BlockState state) {
        return usable(state) && state.is(PANELS);
    }

    static boolean isSharingBlock(BlockState state) {
        return state.is(ModContent.SHARING_BLOCK.get());
    }

    @Nullable
    static BeaconModule modifier(BlockState state) {
        if (!usable(state) || isSharingBlock(state)) {
            return null;
        }
        BeaconModule declared = BeaconApi.declaredModifier(state.getBlock());
        BeaconModule result = declared instanceof BeaconApi.ModifierDefinition ? declared : null;
        for (Map.Entry<Modifier, TagKey<Block>> entry : MODIFIERS.entrySet()) {
            if (state.is(entry.getValue())) {
                if (result != null) {
                    // A block must resolve to one effect, including the neutral effect.
                    return null;
                }
                result = entry.getKey();
            }
        }
        return result;
    }

    static boolean isComponent(BlockState state) {
        return isSharingBlock(state) || isPanel(state) || isFrame(state, 1) || modifier(state) != null;
    }

    static boolean usable(BlockState state) {
        return !state.isAir() && !state.hasBlockEntity() && state.getFluidState().isEmpty();
    }
}

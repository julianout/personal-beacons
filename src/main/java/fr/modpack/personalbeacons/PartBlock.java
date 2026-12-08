package fr.modpack.personalbeacons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

final class PartBlock extends Block {
    private final boolean transparent;

    PartBlock(boolean transparent) {
        super(properties(transparent));
        this.transparent = transparent;
    }

    private static Properties properties(boolean transparent) {
        Properties properties = Properties.of().strength(2.5F, 6.0F).pushReaction(PushReaction.BLOCK)
            .sound(transparent ? SoundType.GLASS : SoundType.METAL);
        return transparent ? properties.noOcclusion() : properties;
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacent, Direction face) {
        return transparent && adjacent.is(this) || super.skipRendering(state, adjacent, face);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (!replacement.is(this) && level instanceof ServerLevel serverLevel) {
            BeaconClaims.componentBroken(serverLevel, pos);
        }
        super.onRemove(state, level, pos, replacement, moving);
    }
}

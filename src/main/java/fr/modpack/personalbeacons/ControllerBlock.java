package fr.modpack.personalbeacons;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class ControllerBlock extends BaseEntityBlock {
    private static final MapCodec<ControllerBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        Codec.intRange(1, Integer.MAX_VALUE).fieldOf("tier").forGetter(block -> block.tier),
        propertiesCodec()
    ).apply(instance, ControllerBlock::new));
    static final EnumProperty<Status> STATUS = EnumProperty.create("status", Status.class);
    final int tier;

    ControllerBlock(int tier) {
        this(tier, Properties.of().strength(4.0F, 8.0F).pushReaction(PushReaction.BLOCK).noOcclusion()
            .sound(SoundType.METAL).lightLevel(state -> state.getValue(STATUS) == Status.ACTIVE ? 4 : 0));
    }

    public ControllerBlock(int tier, Properties properties) {
        super(properties);
        this.tier = tier;
        registerDefaultState(stateDefinition.any().setValue(STATUS, Status.INCOMPLETE));
    }

    public final int tier() {
        return tier;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STATUS);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BeaconTile(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModContent.CONTROLLER_ENTITY.get(), BeaconTile::tick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (placer instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof BeaconTile beacon) {
            beacon.setOwner(player);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        ItemStack mainHand = player.getMainHandItem();
        if (!mainHand.isEmpty() && !(mainHand.getItem() instanceof BlockItem)) {
            return InteractionResult.PASS;
        }
        if (mainHand.isEmpty()) {
            ItemStack offhand = player.getOffhandItem();
            if (offhand.is(ModContent.ASSEMBLER.get()) || offhand.is(ModContent.TERMINAL.get())) {
                return InteractionResult.PASS;
            }
        }
        if (player instanceof ServerPlayer serverPlayer && !serverPlayer.isSpectator()
            && level.getBlockEntity(pos) instanceof BeaconTile beacon) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new BeaconMenu(id, inventory, beacon),
                Component.translatable("personalbeacons.screen.title", tier)), buf -> buf.writeVarInt(tier));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (!replacement.is(this) && level instanceof ServerLevel serverLevel) {
            if (level.getBlockEntity(pos) instanceof BeaconTile beacon) {
                beacon.dropNeutralReserve(serverLevel);
                beacon.breakStructure(serverLevel);
            } else {
                BeaconClaims.get(serverLevel).release(pos);
            }
        }
        super.onRemove(state, level, pos, replacement, moving);
    }

    enum Status implements StringRepresentable {
        INCOMPLETE, INACTIVE, ACTIVE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}

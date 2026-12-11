package fr.modpack.personalbeacons;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

final class AssemblerItem extends Item {
    private static final Map<ServerPlayer, Integer> LAST_DIAGNOSTIC = new WeakHashMap<>();

    AssemblerItem() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return useAssembler(context);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return useAssembler(context);
    }

    private InteractionResult useAssembler(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        BlockPos target = context.getClickedPos();
        BlockState targetState = context.getLevel().getBlockState(target);
        Block block = targetState.getBlock();
        boolean dismantle = player.isShiftKeyDown();
        boolean nativePart = block instanceof PartBlock;
        if (!(block instanceof ControllerBlock) && !(dismantle
            && (nativePart || BeaconComponents.isComponent(targetState)))) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer) {
            if (!mayAlter(level, target, serverPlayer)) {
                tell(serverPlayer, "protected");
            } else if (level.getBlockEntity(target) instanceof BeaconTile beacon) {
                if (!dismantle) {
                    build(level, beacon, serverPlayer);
                } else if (serverPlayer.getAbilities().instabuild) {
                    dismantleParts(level, beacon, serverPlayer);
                } else {
                    serverPlayer.gameMode.destroyBlock(target);
                }
            } else if (dismantle && (nativePart || BeaconClaims.isBound(level, target))) {
                serverPlayer.gameMode.destroyBlock(target);
            }
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    private static void build(ServerLevel level, BeaconTile beacon, ServerPlayer player) {
        StructurePlans.Plan plan = beacon.plan();
        BlockPos controller = beacon.getBlockPos();
        boolean creative = player.getAbilities().instabuild;
        BeaconClaims claims = BeaconClaims.get(level);
        boolean placed = false;
        boolean incomplete = false;
        for (StructurePlans.Cell cell : plan.cells) {
            BlockPos target = controller.offset(cell.offset);
            BeaconTile.CellState state = BeaconTile.inspectCell(level, claims, controller, plan, cell, target);
            if (state == BeaconTile.CellState.CORRECT) {
                continue;
            }
            incomplete = true;
            if (state != BeaconTile.CellState.EMPTY || !claims.canBind(level, target, controller)
                || !mayAlter(level, target, player)) {
                continue;
            }
            ItemStack supply = creative ? new ItemStack(plan.defaultBlock(cell.role))
                : findSupply(player.getInventory(), cell.role, plan);
            if (isSupply(supply, cell.role, plan) && place(level, player, target, supply)) {
                placed = true;
                if (!creative) {
                    supply.shrink(1);
                    player.getInventory().setChanged();
                    break;
                }
            }
        }
        if (placed) {
            beacon.structureChanged();
        } else if (incomplete) {
            tell(player, "unavailable");
        }
    }

    private static ItemStack findSupply(Inventory inventory, StructurePlans.Role role, StructurePlans.Plan plan) {
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (isSupply(stack, role, plan)) {
                return stack;
            }
        }
        ItemStack offhand = inventory.offhand.getFirst();
        return isSupply(offhand, role, plan) ? offhand : ItemStack.EMPTY;
    }

    private static boolean isSupply(ItemStack stack, StructurePlans.Role role, StructurePlans.Plan plan) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) {
            return false;
        }
        BlockState state = item.getBlock().defaultBlockState();
        return plan.accepts(role, state) && (role != StructurePlans.Role.MODIFIER
            || !BeaconComponents.isSharingBlock(state) || BeaconConfig.SHARING_ENABLED.get());
    }

    private static boolean place(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack supply) {
        if (!player.mayUseItemAt(pos, Direction.UP, supply)) {
            return false;
        }
        BlockState original = level.getBlockState(pos);
        BlockState placement = ((BlockItem) supply.getItem()).getBlock().defaultBlockState();
        if (!original.isAir() || !placement.canSurvive(level, pos)
            || !level.isUnobstructed(placement, pos, CollisionContext.of(player))) {
            return false;
        }
        int flags = Block.UPDATE_ALL;
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos, flags);
        if (!level.setBlock(pos, placement, Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS)) {
            return false;
        }
        if (EventHooks.onBlockPlace(player, snapshot, Direction.UP)) {
            snapshot.restore(flags);
            return false;
        }
        if (!level.getBlockState(pos).equals(placement)) {
            return false;
        }
        level.markAndNotifyBlock(pos, level.getChunkAt(pos), original, placement, flags, 512);
        CriteriaTriggers.PLACED_BLOCK.trigger(player, pos, supply);
        return true;
    }

    private static boolean mayAlter(ServerLevel level, BlockPos pos, ServerPlayer player) {
        return level.mayInteract(player, pos)
            && !player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())
            && BeaconClaims.canEdit(level, pos, player);
    }

    private static void dismantleParts(ServerLevel level, BeaconTile beacon, ServerPlayer player) {
        BlockPos controller = beacon.getBlockPos();
        BeaconClaims claims = BeaconClaims.get(level);
        boolean removed = false;
        beacon.beginDismantling();
        try {
            for (StructurePlans.Cell cell : beacon.plan().cells) {
                BlockPos target = controller.offset(cell.offset);
                if (!level.hasChunkAt(target) || !mayAlter(level, target, player)) {
                    continue;
                }
                BeaconClaims.Claim claim = claims.at(level, target);
                if (claim != null && claim.controller().equals(controller)
                    && beacon.plan().accepts(cell.role, level.getBlockState(target))) {
                    removed |= player.gameMode.destroyBlock(target);
                }
            }
        } finally {
            beacon.finishDismantling(level, removed);
        }
    }

    static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        Player player = event.getEntity();
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START || player.isShiftKeyDown()
            || !player.getMainHandItem().is(ModContent.ASSEMBLER.get())) {
            return;
        }
        BlockPos controller = event.getPos();
        if (!(event.getLevel().getBlockState(controller).getBlock() instanceof ControllerBlock)) {
            return;
        }
        event.setCanceled(true);
        if (event.getLevel() instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer
            && level.getBlockEntity(controller) instanceof BeaconTile beacon && allowMessage(serverPlayer)) {
            inspect(level, beacon, serverPlayer);
        }
    }

    private static void inspect(ServerLevel level, BeaconTile beacon, ServerPlayer player) {
        BlockPos controller = beacon.getBlockPos();
        int targetTier = beacon.isOwner(player) ? Math.max(beacon.tier(), beacon.options.previewTier) : beacon.tier();
        StructurePlans.Plan plan = StructurePlans.get(targetTier);
        boolean upgrading = targetTier > beacon.tier();
        BeaconClaims claims = BeaconClaims.get(level);
        Map<StructurePlans.Role, Integer> missing = new EnumMap<>(StructurePlans.Role.class);
        int framesToReplace = 0;
        int blockedCells = 0;
        Map<BlockPos, BlueprintPreview.Mark> preview = new LinkedHashMap<>();
        BlockPos firstObstacle = null;
        for (StructurePlans.Cell cell : plan.cells) {
            BlockPos target = controller.offset(cell.offset);
            BeaconTile.CellState state = BeaconTile.inspectCell(level, claims, controller, plan, cell, target);
            if (state != BeaconTile.CellState.CORRECT) {
                missing.merge(cell.role, 1, Integer::sum);
            }
            switch (state) {
                case CORRECT -> preview.put(target, BlueprintPreview.Mark.CORRECT);
                case EMPTY -> preview.put(target, BlueprintPreview.Mark.MISSING);
                case OBSTRUCTED, INCOMPATIBLE, OUT_OF_WORLD -> {
                    if (upgrading && state == BeaconTile.CellState.INCOMPATIBLE
                        && cell.role == StructurePlans.Role.FRAME
                        && BeaconComponents.isFrame(level.getBlockState(target), 1)
                        && claims.canBind(level, target, controller)) {
                        preview.put(target, BlueprintPreview.Mark.REPLACE);
                        framesToReplace++;
                    } else {
                        preview.put(target, BlueprintPreview.Mark.OBSTACLE);
                        blockedCells++;
                        if (firstObstacle == null) {
                            firstObstacle = cell.offset;
                        }
                    }
                }
                case UNLOADED -> blockedCells++;
            }
        }
        beacon.describe(player);
        if (upgrading) {
            player.sendSystemMessage(Component.translatable("personalbeacons.msg.upgrade_preview", targetTier, framesToReplace, blockedCells));
        }
        plan.counts.forEach((role, required) -> player.sendSystemMessage(Component.translatable(
            "personalbeacons.msg.requirements", Component.translatable(role.translationKey()),
            required, missing.getOrDefault(role, 0)
        )));
        if (firstObstacle != null) {
            player.sendSystemMessage(Component.translatable("personalbeacons.msg.obstacle",
                firstObstacle.getX(), firstObstacle.getY(), firstObstacle.getZ()));
        }
        if (!preview.isEmpty()) {
            BlueprintPreview.send(player, controller, preview);
        }
    }

    private static boolean allowMessage(ServerPlayer player) {
        Integer previous = LAST_DIAGNOSTIC.get(player);
        if (previous != null && player.tickCount >= previous && player.tickCount - previous < 12) {
            return false;
        }
        LAST_DIAGNOSTIC.put(player, player.tickCount);
        return true;
    }

    private static void tell(ServerPlayer player, String message) {
        if (allowMessage(player)) {
            player.displayClientMessage(Component.translatable("personalbeacons.msg." + message), true);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("personalbeacons.msg.controls"));
    }
}

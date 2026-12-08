package fr.modpack.personalbeacons;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

final class ModuleExchange {
    private static final Comparator<StructurePlans.Cell> MODULE_ORDER = Comparator
        .comparingInt((StructurePlans.Cell cell) -> -cell.offset.getY()).thenComparingInt(cell -> cell.offset.getZ())
        .thenComparingInt(cell -> cell.offset.getX());

    private ModuleExchange() {}

    static ItemStack asItem(BlockState state) {
        ItemStack stack = new ItemStack(state.getBlock());
        return state == state.getBlock().defaultBlockState() && !state.hasBlockEntity() && state.getFluidState().isEmpty()
            && stack.getItem() instanceof BlockItem item && item.getBlock() == state.getBlock() ? stack : ItemStack.EMPTY;
    }

    @Nullable
    static BlockState asState(ItemStack stack) {
        if (!stack.isEmpty() && stack.getItem() instanceof BlockItem item) {
            BlockState state = item.getBlock().defaultBlockState();
            if (ItemStack.isSameItemSameComponents(asItem(state), stack)) {
                return state;
            }
        }
        return null;
    }

    static Result install(ServerPlayer player, BeaconTile beacon, ItemStack stack, BooleanSupplier validInput,
                          Runnable consume) {
        if (!(beacon.getLevel() instanceof ServerLevel level) || !canEdit(player, beacon, level)) {
            return Result.of(Code.PROTECTED);
        }
        BlockState installed = asState(stack);
        if (installed == null) {
            return Result.of(Code.INVALID);
        }
        Result rejection = installRejection(beacon, level, stack, installed);
        if (rejection != null) {
            return rejection;
        }
        Candidate candidate = findInstallSlot(player, beacon, level, stack, installed);
        return candidate == null ? Result.of(Code.NO_SLOT)
            : installAt(player, beacon, level, candidate, installed, validInput, consume);
    }

    static Set<Integer> installableItems(ServerPlayer player, BeaconTile beacon, ServerLevel level) {
        Set<BlockState> checked = new HashSet<>();
        Set<Integer> installable = new HashSet<>();
        Inventory inventory = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack stack = inventory.getItem(i);
            BlockState state = asState(stack);
            if (state != null && checked.add(state) && installRejection(beacon, level, stack, state) == null
                && findInstallSlot(player, beacon, level, stack, state) != null) {
                installable.add(BuiltInRegistries.ITEM.getId(stack.getItem()));
            }
        }
        return Set.copyOf(installable);
    }

    @Nullable
    private static Result installRejection(BeaconTile beacon, ServerLevel level, ItemStack stack, BlockState installed) {
        BeaconModule modifier = BeaconComponents.modifier(installed);
        boolean sharing = BeaconComponents.isSharingBlock(installed);
        if ((!sharing && (modifier == null || !modifier.isActive())) || !stack.getItem().isEnabled(level.enabledFeatures())) {
            return Result.of(Code.INVALID);
        }
        if (modifier != null) {
            if (!BeaconConfig.isModifierEnabled(modifier)) {
                return Result.of(Code.DISABLED);
            }
            int tier = BeaconConfig.minimumTier(modifier);
            if (tier > beacon.tier()) {
                return new Result(Code.TIER, tier);
            }
        }
        return null;
    }

    @Nullable
    private static Candidate findInstallSlot(ServerPlayer player, BeaconTile beacon, ServerLevel level, ItemStack stack,
                                             BlockState installed) {
        List<StructurePlans.Cell> modules = beacon.plan().cells.stream()
            .filter(cell -> cell.role == StructurePlans.Role.MODIFIER).sorted(MODULE_ORDER).toList();
        Candidate neutral = null;
        for (StructurePlans.Cell cell : modules) {
            BlockPos pos = beacon.getBlockPos().offset(cell.offset);
            if (!mayEditCell(player, beacon, level, pos) || !canPlace(player, level, pos, installed, stack)) {
                continue;
            }
            BlockState current = level.getBlockState(pos);
            if (current.isAir()) {
                return new Candidate(cell.offset, pos, current);
            }
            if (neutral == null && BeaconComponents.modifier(current) == Modifier.NEUTRAL
                && !asItem(current).isEmpty() && beacon.reservedNeutral(cell.offset) == null) {
                neutral = new Candidate(cell.offset, pos, current);
            }
        }
        return neutral;
    }

    private static Result installAt(ServerPlayer player, BeaconTile beacon, ServerLevel level, Candidate candidate,
                                    BlockState installed, BooleanSupplier validInput, Runnable consume) {
        return exchange(player, beacon, level, candidate.pos, candidate.state, installed, validInput, () -> {
            consume.run();
            if (!candidate.state.isAir()) {
                beacon.storeNeutral(candidate.offset, candidate.state);
            }
        }) ? Result.of(Code.INSTALLED) : Result.of(Code.BLOCKED);
    }

    static Result remove(ServerPlayer player, BeaconTile beacon, StructurePlans.Cell cell, BlockState expected,
                         boolean confirmGap) {
        if (!(beacon.getLevel() instanceof ServerLevel level) || !canEdit(player, beacon, level)) {
            return Result.of(Code.PROTECTED);
        }
        BlockPos pos = beacon.getBlockPos().offset(cell.offset);
        if (cell.role != StructurePlans.Role.MODIFIER || !mayEditCell(player, beacon, level, pos)
            || level.getBlockState(pos) != expected) {
            return Result.of(Code.CHANGED);
        }
        ItemStack output = asItem(expected);
        BeaconModule current = BeaconComponents.modifier(expected);
        if (output.isEmpty() || (!BeaconComponents.isSharingBlock(expected) && (current == null || !current.isActive()))) {
            return Result.of(Code.INVALID);
        }

        BlockState reserved = beacon.reservedNeutral(cell.offset);
        boolean usesReserve = reserved != null && BeaconComponents.modifier(reserved) == Modifier.NEUTRAL
            && canPlace(player, level, pos, reserved, asItem(reserved));
        Inventory inventory = player.getInventory();
        int neutralSlot = usesReserve ? -1 : findNeutralSlot(player, level, pos, inventory);
        BlockState replacement = usesReserve ? reserved : neutralSlot == -1 ? Blocks.AIR.defaultBlockState()
            : asState(inventory.getItem(neutralSlot));
        if (replacement == null) {
            return Result.of(Code.CHANGED);
        }
        if (replacement.isAir() && !confirmGap) {
            return Result.of(Code.PREVIEW_GAP);
        }
        List<InventoryChange> changes = planReturn(inventory, neutralSlot, output);
        if (changes.isEmpty()) {
            return Result.of(Code.INVENTORY_FULL);
        }
        boolean removed = exchange(player, beacon, level, pos, expected, replacement,
            () -> changes.stream().allMatch(change -> ItemStack.matches(change.before, inventory.getItem(change.slot))),
            () -> {
                for (InventoryChange change : changes) {
                    inventory.setItem(change.slot, change.after);
                }
                inventory.setChanged();
                if (usesReserve) {
                    beacon.storeNeutral(cell.offset, null);
                }
            });
        return Result.of(!removed ? Code.BLOCKED : replacement.isAir() ? Code.REMOVED_GAP : Code.REMOVED);
    }

    private static int findNeutralSlot(ServerPlayer player, ServerLevel level, BlockPos pos, Inventory inventory) {
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack stack = inventory.getItem(i);
            BlockState state = asState(stack);
            if (state != null && BeaconComponents.modifier(state) == Modifier.NEUTRAL
                && canPlace(player, level, pos, state, stack)) {
                return i;
            }
        }
        return -1;
    }

    private static List<InventoryChange> planReturn(Inventory inventory, int neutralSlot, ItemStack output) {
        ItemStack neutral = neutralSlot == -1 ? ItemStack.EMPTY : inventory.getItem(neutralSlot).copy();
        ItemStack remaining = neutral.isEmpty() ? ItemStack.EMPTY : neutral.copyWithCount(neutral.getCount() - 1);
        int firstEmpty = -1;
        int destination = -1;
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack stack = i == neutralSlot ? remaining : inventory.getItem(i);
            if (ItemStack.isSameItemSameComponents(stack, output) && stack.getCount() < stack.getMaxStackSize()) {
                destination = i;
                break;
            }
            if (firstEmpty == -1 && stack.isEmpty()) {
                firstEmpty = i;
            }
        }
        if (destination == -1) {
            destination = firstEmpty;
        }
        if (destination == -1) {
            return List.of();
        }
        List<InventoryChange> result = new ArrayList<>(2);
        if (neutralSlot != -1 && neutralSlot != destination) {
            result.add(new InventoryChange(neutralSlot, neutral, remaining));
        }
        ItemStack previous = inventory.getItem(destination).copy();
        ItemStack returned = destination == neutralSlot || previous.isEmpty() ? output
            : previous.copyWithCount(previous.getCount() + 1);
        result.add(new InventoryChange(destination, previous, returned));
        return result;
    }

    private static boolean exchange(ServerPlayer player, BeaconTile beacon, ServerLevel level, BlockPos pos,
                                    BlockState oldState, BlockState newState, BooleanSupplier validateInventory,
                                    Runnable commitInventory) {
        if (!validateInventory.getAsBoolean() || !mayEditCell(player, beacon, level, pos)) {
            return false;
        }
        if (!oldState.isAir() && NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, oldState, player)).isCanceled()) {
            return false;
        }
        if (level.getBlockState(pos) != oldState || !validateInventory.getAsBoolean()) {
            return false;
        }
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos, Block.UPDATE_ALL);
        beacon.exchangingModule(true);
        try {
            if (!level.setBlock(pos, newState, Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS)) {
                return false;
            }
            if ((!newState.isAir() && EventHooks.onBlockPlace(player, snapshot, Direction.UP))
                || !validateInventory.getAsBoolean() || level.getBlockState(pos) != newState
                || !mayEditCell(player, beacon, level, pos)) {
                snapshot.restore(Block.UPDATE_ALL);
                return false;
            }
            commitInventory.run();
            beacon.moduleChanged(level);
            level.markAndNotifyBlock(pos, level.getChunkAt(pos), oldState, newState, Block.UPDATE_ALL, Block.UPDATE_LIMIT);
            return true;
        } finally {
            beacon.exchangingModule(false);
        }
    }

    static boolean canEdit(ServerPlayer player, BeaconTile beacon, ServerLevel level) {
        BlockPos pos = beacon.getBlockPos();
        return !player.isSpectator() && player.serverLevel() == level && player.canInteractWithBlock(pos, 0)
            && level.hasChunkAt(pos) && level.getBlockEntity(pos) == beacon && level.mayInteract(player, pos)
            && !player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())
            && beacon.canEdit(player);
    }

    private static boolean mayEditCell(ServerPlayer player, BeaconTile beacon, ServerLevel level, BlockPos pos) {
        return canEdit(player, beacon, level) && level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos)
            && level.mayInteract(player, pos) && !player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())
            && BeaconClaims.get(level).canBind(level, pos, beacon.getBlockPos());
    }

    private static boolean canPlace(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, ItemStack stack) {
        return player.mayUseItemAt(pos, Direction.UP, stack) && state.canSurvive(level, pos)
            && level.isUnobstructed(state, pos, CollisionContext.of(player));
    }

    enum Code {
        NONE, INSTALLED, REMOVED, REMOVED_GAP, PREVIEW_GAP, INVALID, TIER, NO_SLOT, PROTECTED, CHANGED, BLOCKED,
        INVENTORY_FULL, DISABLED
    }

    record Result(Code code, int tier) {
        static Result of(Code code) {
            return new Result(code, 0);
        }
    }

    private record Candidate(BlockPos offset, BlockPos pos, BlockState state) {}
    private record InventoryChange(int slot, ItemStack before, ItemStack after) {}
}

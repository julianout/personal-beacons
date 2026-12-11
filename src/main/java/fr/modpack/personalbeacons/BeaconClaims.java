package fr.modpack.personalbeacons;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

final class BeaconClaims extends SavedData {
    private static final String NAME = "personalbeacons_claims";
    private static final Factory<BeaconClaims> FACTORY = new Factory<>(BeaconClaims::new, BeaconClaims::load, null);
    private final Map<BlockPos, Claim> byPart = new HashMap<>();
    private final Map<BlockPos, Set<BlockPos>> byController = new HashMap<>();

    static BeaconClaims get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    private static BeaconClaims load(CompoundTag tag, HolderLookup.Provider registries) {
        BeaconClaims data = new BeaconClaims();
        ListTag structures = tag.getList("Structures", Tag.TAG_COMPOUND);
        for (int i = 0; i < structures.size(); i++) {
            CompoundTag entry = structures.getCompound(i);
            BlockPos controller = BlockPos.of(entry.getLong("Controller"));
            UUID owner = entry.hasUUID("Owner") ? entry.getUUID("Owner") : null;
            Claim claim = new Claim(controller, owner);
            for (long packed : entry.getLongArray("Parts")) {
                BlockPos pos = BlockPos.of(packed);
                if (!pos.equals(controller) && data.byPart.putIfAbsent(pos, claim) == null) {
                    data.byController.computeIfAbsent(controller, ignored -> new HashSet<>()).add(pos);
                }
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag structures = new ListTag();
        byController.forEach((controller, parts) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Controller", controller.asLong());
            entry.putLongArray("Parts", parts.stream().mapToLong(BlockPos::asLong).sorted().toArray());
            UUID owner = byPart.get(parts.iterator().next()).owner();
            if (owner != null) {
                entry.putUUID("Owner", owner);
            }
            structures.add(entry);
        });
        tag.put("Structures", structures);
        return tag;
    }

    @Nullable
    Claim at(ServerLevel level, BlockPos part) {
        Claim claim = byPart.get(part);
        if (claim != null && level.hasChunkAt(claim.controller())
            && !(level.getBlockState(claim.controller()).getBlock() instanceof ControllerBlock)) {
            release(claim.controller());
            return null;
        }
        return claim;
    }

    boolean canBind(ServerLevel level, BlockPos part, BlockPos controller) {
        Claim claim = at(level, part);
        return claim == null || claim.controller().equals(controller);
    }

    boolean canBindFromLiveController(ServerLevel level, BlockPos part, BlockPos controller) {
        Claim claim = byPart.get(part);
        return claim == null || claim.controller().equals(controller) || at(level, part) == null;
    }

    // The part set is replaced as a unit. Its identity tracks only this controller's binding.
    boolean stillBound(BlockPos controller, @Nullable Set<BlockPos> binding) {
        return binding != null && byController.get(controller) == binding;
    }

    Set<BlockPos> attachValidated(BlockPos controller, @Nullable UUID owner, List<BlockPos> parts) {
        // The controller has already checked every part's claim on the server thread.
        Claim newClaim = new Claim(controller.immutable(), owner);
        Set<BlockPos> previousParts = byController.get(controller);
        if (previousParts != null && previousParts.size() == parts.size()
            && parts.stream().allMatch(pos -> newClaim.equals(byPart.get(pos)))) {
            return previousParts;
        }
        Set<BlockPos> newParts = Set.copyOf(parts);
        release(controller);
        newParts.forEach(pos -> byPart.put(pos, newClaim));
        byController.put(controller.immutable(), newParts);
        setDirty();
        return newParts;
    }

    void release(BlockPos controller) {
        Set<BlockPos> parts = byController.remove(controller);
        if (parts != null) {
            parts.forEach(byPart::remove);
            setDirty();
        }
    }

    static void componentBroken(ServerLevel level, BlockPos part) {
        BeaconClaims claims = get(level);
        Claim claim = claims.at(level, part);
        if (claim == null) {
            return;
        }
        if (level.hasChunkAt(claim.controller()) && level.getBlockEntity(claim.controller()) instanceof BeaconTile beacon) {
            if (!beacon.exchangingModule()) {
                beacon.breakStructure(level);
            }
        } else {
            claims.release(claim.controller());
        }
    }

    static boolean canEdit(ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (!BeaconConfig.PROTECT_STRUCTURE.get()) {
            return true;
        }
        if (level.getBlockEntity(pos) instanceof BeaconTile beacon) {
            return beacon.canEdit(player);
        }
        return canEdit(findClaim(level, pos), player);
    }

    static boolean isBound(ServerLevel level, BlockPos pos) {
        return findClaim(level, pos) != null;
    }

    @Nullable
    private static Claim findClaim(ServerLevel level, BlockPos pos) {
        BeaconClaims claims = level.getDataStorage().get(FACTORY, NAME);
        return claims == null ? null : claims.at(level, pos);
    }

    private static boolean canEdit(@Nullable Claim claim, ServerPlayer player) {
        return claim == null || claim.owner() == null || Objects.equals(claim.owner(), player.getUUID());
    }

    static void onPlayerBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        BlockPos target = event.getPos();
        Claim claim = findClaim(level, target);
        boolean controller = event.getState().getBlock() instanceof ControllerBlock;
        boolean allowed = !BeaconConfig.PROTECT_STRUCTURE.get()
            || (controller ? canEdit(level, target, player) : canEdit(claim, player));
        if (!allowed) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("personalbeacons.msg.protected"), true);
        } else if (claim != null && !(event.getState().getBlock() instanceof PartBlock)
            && level.hasChunkAt(claim.controller()) && level.getBlockEntity(claim.controller()) instanceof BeaconTile beacon) {
            // External blocks do not call PartBlock.onRemove. Recheck once the break event has finished.
            beacon.structureChanged();
        }
    }

    record Claim(BlockPos controller, @Nullable UUID owner) {}
}

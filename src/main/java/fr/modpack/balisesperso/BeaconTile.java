package fr.modpack.balisesperso;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

final class BeaconTile extends BlockEntity {
    private static final int CYCLE_TICKS = 20;
    private static final long RECHECK_TICKS = 60;
    private final Map<Modifier, Integer> modifiers = new EnumMap<>(Modifier.class);
    private final IEnergyStorage energy = new InputEnergy();
    @Nullable
    private UUID owner;
    private String ownerName = "";
    private int storedEnergy;
    private int cycle;
    private long nextValidation = Long.MIN_VALUE;
    private long lastValidation = Long.MIN_VALUE;
    private boolean formed;
    private boolean running;
    // Keep ownership in place through a creative removal so other event handlers still see it.
    private boolean dismantling;
    private Reason problem = Reason.MISSING;

    BeaconTile(BlockPos pos, BlockState state) {
        super(ModContent.CONTROLLER_ENTITY.get(), pos, state);
    }

    static void tick(Level level, BlockPos pos, BlockState state, BeaconTile beacon) {
        if (level instanceof ServerLevel serverLevel) {
            beacon.update(serverLevel);
        }
    }

    int tier() {
        return ((ControllerBlock) getBlockState().getBlock()).tier;
    }

    StructurePlans.Plan plan() {
        return StructurePlans.get(tier());
    }

    IEnergyStorage energy() {
        return energy;
    }

    boolean canEdit(ServerPlayer player) {
        return !BeaconConfig.PROTECT_STRUCTURE.get() || owner == null || owner.equals(player.getUUID());
    }

    void setOwner(ServerPlayer player) {
        if (owner == null) {
            owner = player.getUUID();
            ownerName = player.getGameProfile().getName();
            nextValidation = Long.MIN_VALUE;
            setChanged();
        }
    }

    private void update(ServerLevel level) {
        int capacity = BeaconConfig.CAPACITY.get();
        if (storedEnergy > capacity) {
            storedEnergy = capacity;
            setChanged();
        }
        checkStructure(level);
        ServerPlayer recipient = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        if (formed) {
            int cost = energyCost();
            if (level.hasNeighborSignal(worldPosition)) {
                problem = Reason.REDSTONE;
            } else if (modifiers.isEmpty()) {
                problem = Reason.NO_EFFECT;
            } else if (recipient == null || !recipient.isAlive()) {
                problem = Reason.OWNER;
            } else if (storedEnergy < cost) {
                problem = Reason.ENERGY;
            } else {
                problem = Reason.READY;
                running = true;
                if (cost != 0) {
                    storedEnergy -= cost;
                    setChanged();
                }
                if (++cycle == CYCLE_TICKS) {
                    BeaconEffects.apply(level, worldPosition, recipient, tier(), modifiers);
                    cycle = 0;
                }
            }
        }
        if (problem != Reason.READY) {
            stop(level);
        }
        ControllerBlock.Status status = status();
        BlockState state = getBlockState();
        if (state.getValue(ControllerBlock.STATUS) != status) {
            level.setBlock(worldPosition, state.setValue(ControllerBlock.STATUS, status), Block.UPDATE_CLIENTS);
        }
    }

    private void checkStructure(ServerLevel level) {
        StructurePlans.Plan plan = plan();
        if (!plan.isWithinBuildHeight(level, worldPosition)) {
            invalidateLayout(level, Reason.OUT_OF_WORLD, true);
            return;
        }
        if (!plan.areChunksLoaded(level, worldPosition)) {
            invalidateLayout(level, Reason.UNLOADED, false);
            return;
        }
        long now = level.getGameTime();
        if (now == lastValidation || now < nextValidation) {
            return;
        }
        lastValidation = now;
        nextValidation = now + RECHECK_TICKS;
        BeaconClaims claims = BeaconClaims.get(level);
        List<BlockPos> parts = new ArrayList<>(plan.cells.size());
        Map<Modifier, Integer> found = new EnumMap<>(Modifier.class);
        for (StructurePlans.Cell cell : plan.cells) {
            BlockPos partPos = worldPosition.offset(cell.offset);
            CellState cellState = inspectCell(level, claims, worldPosition, tier(), cell, partPos);
            if (cellState != CellState.CORRECT) {
                invalidateLayout(level, cellState.reason, cellState != CellState.UNLOADED);
                return;
            }
            parts.add(partPos);
            if (cell.role == StructurePlans.Role.MODIFIER) {
                Modifier installed = BeaconComponents.modifier(level.getBlockState(partPos));
                if (installed != null && installed.isActive()) {
                    found.merge(installed, 1, Integer::sum);
                }
            }
        }
        if (!claims.attach(level, worldPosition, owner, parts)) {
            invalidateLayout(level, Reason.INCOMPATIBLE, true);
            return;
        }
        if (!modifiers.equals(found)) {
            stop(level);
            modifiers.clear();
            modifiers.putAll(found);
        }
        formed = true;
    }

    static CellState inspectCell(ServerLevel level, BeaconClaims claims, BlockPos controller, int tier,
                                StructurePlans.Cell cell, BlockPos part) {
        if (level.isOutsideBuildHeight(part)) {
            return CellState.OUT_OF_WORLD;
        }
        if (!level.hasChunkAt(part)) {
            return CellState.UNLOADED;
        }
        BlockState state = level.getBlockState(part);
        if (state.isAir()) {
            return CellState.EMPTY;
        }
        if (!cell.role.accepts(state, tier)) {
            return state.getBlock() instanceof PartBlock || BeaconComponents.isComponent(state)
                ? CellState.INCOMPATIBLE : CellState.OBSTRUCTED;
        }
        return claims.canBind(level, part, controller) ? CellState.CORRECT : CellState.INCOMPATIBLE;
    }

    void structureChanged() {
        nextValidation = Long.MIN_VALUE;
    }

    void beginDismantling() {
        dismantling = true;
    }

    void finishDismantling(ServerLevel level, boolean removed) {
        dismantling = false;
        if (removed) {
            breakStructure(level);
        }
    }

    void breakStructure(ServerLevel level) {
        invalidateLayout(level, Reason.MISSING, !dismantling);
        structureChanged();
    }

    private void invalidateLayout(ServerLevel level, Reason reason, boolean releaseParts) {
        if (releaseParts) {
            BeaconClaims.get(level).release(worldPosition);
        }
        if (reason == Reason.UNLOADED) {
            structureChanged();
        }
        formed = false;
        problem = reason;
        modifiers.clear();
        stop(level);
    }

    private void stop(ServerLevel level) {
        if (running) {
            BeaconEffects.revoke(level, worldPosition);
            running = false;
        }
        cycle = 0;
    }

    private int energyCost() {
        if (modifiers.isEmpty()) {
            return 0;
        }
        int total = BeaconConfig.BASE_COST.get();
        for (Map.Entry<Modifier, Integer> entry : modifiers.entrySet()) {
            total += BeaconConfig.modifierCost(entry.getKey()) * entry.getValue();
        }
        return total;
    }

    private ControllerBlock.Status status() {
        if (!formed) {
            return ControllerBlock.Status.INCOMPLETE;
        }
        return running ? ControllerBlock.Status.ACTIVE : ControllerBlock.Status.INACTIVE;
    }

    void describe(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("balisesperso.msg.summary", tier(),
            Component.translatable("balisesperso.status." + status().getSerializedName()), problem.description()));
        Object name = ownerName.isBlank() ? Component.translatable("balisesperso.msg.unknown_owner") : ownerName;
        player.sendSystemMessage(Component.translatable("balisesperso.msg.owner", name));
        player.sendSystemMessage(Component.translatable("balisesperso.msg.energy", storedEnergy,
            BeaconConfig.CAPACITY.get(), energyCost()));
        MutableComponent effects = Component.empty();
        if (modifiers.isEmpty()) {
            effects.append(Component.translatable("balisesperso.msg.none"));
        } else {
            boolean first = true;
            for (Map.Entry<Modifier, Integer> entry : modifiers.entrySet()) {
                if (!first) {
                    effects.append(", ");
                }
                effects.append(Component.translatable("balisesperso.effect." + entry.getKey().suffix));
                effects.append(" ×" + entry.getValue());
                first = false;
            }
        }
        player.sendSystemMessage(Component.translatable("balisesperso.msg.effects", effects));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) {
            tag.putUUID("Owner", owner);
            tag.putString("OwnerName", ownerName);
        }
        tag.putInt("Energy", storedEnergy);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = owner == null ? "" : tag.getString("OwnerName");
        storedEnergy = Math.max(0, tag.getInt("Energy"));
        structureChanged();
    }

    @Override
    public void onChunkUnloaded() {
        if (level instanceof ServerLevel serverLevel) {
            stop(serverLevel);
        }
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel serverLevel) {
            stop(serverLevel);
        }
        super.setRemoved();
    }

    enum CellState {
        CORRECT(null), EMPTY(Reason.MISSING), INCOMPATIBLE(Reason.INCOMPATIBLE), OBSTRUCTED(Reason.OBSTRUCTED),
        UNLOADED(Reason.UNLOADED), OUT_OF_WORLD(Reason.OUT_OF_WORLD);

        final Reason reason;

        CellState(Reason reason) {
            this.reason = reason;
        }
    }

    enum Reason {
        MISSING, INCOMPATIBLE, OBSTRUCTED, UNLOADED, REDSTONE, ENERGY, OWNER, NO_EFFECT, READY, OUT_OF_WORLD;

        Component description() {
            return Component.translatable("balisesperso.reason." + name().toLowerCase(Locale.ROOT));
        }
    }

    private final class InputEnergy implements IEnergyStorage {
        @Override
        public int receiveEnergy(int requested, boolean simulate) {
            if (!canReceive()) {
                return 0;
            }
            int accepted = Math.max(0, Math.min(requested, getMaxEnergyStored() - storedEnergy));
            if (!simulate && accepted > 0) {
                storedEnergy += accepted;
                setChanged();
            }
            return accepted;
        }

        @Override
        public int extractEnergy(int requested, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return Math.min(storedEnergy, getMaxEnergyStored());
        }

        @Override
        public int getMaxEnergyStored() {
            return level instanceof ServerLevel ? BeaconConfig.CAPACITY.get() : 1_000_000;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return !isRemoved() && level instanceof ServerLevel;
        }
    }
}

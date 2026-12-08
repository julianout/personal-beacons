package fr.modpack.personalbeacons;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

final class BeaconTile extends BlockEntity {
    private static final int CYCLE_TICKS = 20;
    private static final long RECHECK_TICKS = 60;
    private final Map<Modifier, Integer> modifiers = new EnumMap<>(Modifier.class);
    final BeaconOptions options = new BeaconOptions();
    private final Map<BlockPos, BlockState> neutralReserve = new HashMap<>();
    private boolean exchangingModule;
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

    boolean isOwner(ServerPlayer player) {
        return player.getUUID().equals(owner);
    }

    boolean hasModule(Modifier modifier) {
        return modifiers.containsKey(modifier) && tier() >= BeaconConfig.minimumTier(modifier);
    }

    boolean canActivate(ServerLevel level) {
        return running && !options.zone && !isRemoved() && plan().areChunksLoaded(level, worldPosition)
            && !level.hasNeighborSignal(worldPosition);
    }

    boolean canSpend(int amount) {
        return storedEnergy >= amount;
    }

    void spend(int amount) {
        storedEnergy -= amount;
        if (amount > 0) {
            setChanged();
        }
    }

    int zoneRadius() {
        return tier() * BeaconConfig.ZONE_RADIUS_PER_TIER.get();
    }

    Reason problem() {
        return problem;
    }

    int currentEnergyCost() {
        return energyCost();
    }

    boolean exchangingModule() {
        return exchangingModule;
    }

    void exchangingModule(boolean value) {
        exchangingModule = value;
    }

    @Nullable
    BlockState reservedNeutral(BlockPos offset) {
        return neutralReserve.get(offset);
    }

    void storeNeutral(BlockPos offset, @Nullable BlockState state) {
        if (state == null) {
            neutralReserve.remove(offset);
        } else {
            neutralReserve.put(offset.immutable(), state);
        }
    }

    void moduleChanged(ServerLevel level) {
        stop(level);
        structureChanged();
        setChanged();
    }

    void dropNeutralReserve(ServerLevel level) {
        Vec3 center = worldPosition.getCenter();
        List<BlockState> stored = List.copyOf(neutralReserve.values());
        neutralReserve.clear();
        for (BlockState state : stored) {
            var stack = ModuleExchange.asItem(state);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, center.x, center.y, center.z, stack);
            }
        }
    }

    void settingsChanged(ServerLevel level) {
        stop(level);
        setChanged();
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
            } else if (!options.zone && (recipient == null || !recipient.isAlive())) {
                problem = Reason.OWNER;
            } else if (storedEnergy < cost) {
                problem = Reason.ENERGY;
            } else {
                problem = Reason.READY;
                if (!running) {
                    running = true;
                    if (!options.zone && owner != null) {
                        BeaconActions.add(level.getServer(), owner, this);
                    }
                }
                spend(cost);
                if (++cycle == CYCLE_TICKS) {
                    if (options.zone) {
                        applyZone(level);
                    } else {
                        BeaconEffects.apply(level, worldPosition, recipient, tier(), modifiers);
                    }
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

    private void applyZone(ServerLevel level) {
        int radius = zoneRadius();
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && !player.isSpectator()
                && (isOwner(player) || options.guests.contains(player.getUUID()))
                && player.position().distanceToSqr(worldPosition.getCenter()) <= radius * radius) {
                BeaconEffects.applyZone(player, tier(), modifiers, options.shared);
            }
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
                if (installed != null && installed.isActive() && tier() >= BeaconConfig.minimumTier(installed)) {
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
            if (owner != null) {
                BeaconActions.remove(level.getServer(), owner, this);
            }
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
        player.sendSystemMessage(Component.translatable("personalbeacons.msg.summary", tier(),
            Component.translatable("personalbeacons.status." + status().getSerializedName()), problem.description()));
        Object name = ownerName.isBlank() ? Component.translatable("personalbeacons.msg.unknown_owner") : ownerName;
        player.sendSystemMessage(Component.translatable("personalbeacons.msg.owner", name));
        player.sendSystemMessage(Component.translatable("personalbeacons.msg.energy", storedEnergy,
            BeaconConfig.CAPACITY.get(), energyCost()));
        MutableComponent effects = Component.empty();
        if (modifiers.isEmpty()) {
            effects.append(Component.translatable("personalbeacons.msg.none"));
        } else {
            boolean first = true;
            for (Map.Entry<Modifier, Integer> entry : modifiers.entrySet()) {
                if (!first) {
                    effects.append(", ");
                }
                effects.append(Component.translatable("personalbeacons.effect." + entry.getKey().suffix));
                effects.append(" ×" + entry.getValue());
                first = false;
            }
        }
        player.sendSystemMessage(Component.translatable("personalbeacons.msg.effects", effects));
        if (level instanceof ServerLevel serverLevel) {
            describeLockedModules(serverLevel, player);
        }
    }

    private void describeLockedModules(ServerLevel level, ServerPlayer player) {
        int currentTier = tier();
        Map<Modifier, Integer> locked = new EnumMap<>(Modifier.class);
        for (StructurePlans.Cell cell : plan().cells) {
            BlockPos part = worldPosition.offset(cell.offset);
            if (cell.role != StructurePlans.Role.MODIFIER || !level.hasChunkAt(part)) {
                continue;
            }
            Modifier modifier = BeaconComponents.modifier(level.getBlockState(part));
            if (modifier != null && BeaconConfig.minimumTier(modifier) > currentTier) {
                locked.merge(modifier, 1, Integer::sum);
            }
        }
        locked.forEach((modifier, count) -> player.sendSystemMessage(Component.translatable(
            "personalbeacons.msg.module_tier", Component.translatable("personalbeacons.effect." + modifier.suffix),
            count, BeaconConfig.minimumTier(modifier)
        )));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) {
            tag.putUUID("Owner", owner);
            tag.putString("OwnerName", ownerName);
        }
        tag.putInt("Energy", storedEnergy);
        tag.put("Options", options.save());
        ListTag reserves = new ListTag();
        neutralReserve.forEach((offset, state) -> {
            CompoundTag entry = new CompoundTag();
            entry.put("Offset", NbtUtils.writeBlockPos(offset));
            entry.put("Neutral", NbtUtils.writeBlockState(state));
            reserves.add(entry);
        });
        tag.put("NeutralReserve", reserves);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = owner == null ? "" : tag.getString("OwnerName");
        storedEnergy = Math.max(0, tag.getInt("Energy"));
        options.load(tag.getCompound("Options"));
        neutralReserve.clear();
        ListTag reserves = tag.getList("NeutralReserve", Tag.TAG_COMPOUND);
        for (StructurePlans.Cell cell : plan().cells) {
            if (cell.role != StructurePlans.Role.MODIFIER) {
                continue;
            }
            for (int i = 0; i < Math.min(reserves.size(), 24); i++) {
                CompoundTag entry = reserves.getCompound(i);
                if (NbtUtils.readBlockPos(entry, "Offset").filter(cell.offset::equals).isPresent()) {
                    BlockState state = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK),
                        entry.getCompound("Neutral"));
                    if (!ModuleExchange.asItem(state).isEmpty()) {
                        neutralReserve.put(cell.offset, state);
                    }
                    break;
                }
            }
        }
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
            return Component.translatable("personalbeacons.reason." + name().toLowerCase(Locale.ROOT));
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

package fr.modpack.personalbeacons;

import it.unimi.dsi.fastutil.HashCommon;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

final class BeaconTile extends BlockEntity {
    private static final int CYCLE_TICKS = 20;
    private static final long RECHECK_TICKS = 60;
    private final Map<BeaconModule, Integer> modifiers = new LinkedHashMap<>();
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
    private long validatedConfigRevision = Long.MIN_VALUE;
    @Nullable private Set<BlockPos> validatedBinding;
    private long layoutRevision;
    private long energyCostRevision = Long.MIN_VALUE;
    private long cachedEnergyCost;
    @Nullable private StructurePlans.Plan cachedPlan;
    private List<BlockPos> partPositions = List.of();
    private BlockState[] partStates = new BlockState[0];
    private boolean formed;
    private boolean running;
    private boolean runningZone;
    private int installedSharingBlocks;
    private int lastSharingEnergy;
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
        return ((ControllerBlock) getBlockState().getBlock()).tier();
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

    boolean hasModule(BeaconModule modifier) {
        return modifiers.containsKey(modifier) && BeaconConfig.allows(modifier, tier());
    }

    boolean canActivate(ServerLevel level) {
        return running && !runningZone && !zoneMode() && !isRemoved() && plan().areChunksLoaded(level, worldPosition)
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
        return (int) Math.min(Integer.MAX_VALUE, (long) tier() * BeaconConfig.ZONE_RADIUS_PER_TIER.get());
    }

    boolean zoneMode() {
        return options.zone && sharingCapacity() > 0;
    }

    int sharingCapacity() {
        if (installedSharingBlocks == 0 || !BeaconConfig.SHARING_ENABLED.get()) {
            return 0;
        }
        int perBlock = BeaconConfig.SHARING_PLAYERS_PER_BLOCK.get();
        return perBlock == 0 ? Integer.MAX_VALUE : (int) Math.min(Integer.MAX_VALUE, (long) installedSharingBlocks * perBlock);
    }

    Reason problem() {
        return problem;
    }

    int currentEnergyCost() {
        if (zoneMode() && !hasSharedEffect()) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, energyCost() + Math.ceilDiv(lastSharingEnergy, CYCLE_TICKS));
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

    void setEnabled(ServerLevel level, boolean enabled) {
        if (options.enabled != enabled) {
            options.enabled = enabled;
            settingsChanged(level);
        }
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
            int slots = options.zone ? sharingCapacity() : 0;
            boolean zone = slots > 0;
            if (running && runningZone != zone) {
                stop(level);
            }
            long cost = energyCost();
            if (!options.enabled) {
                problem = Reason.DISABLED;
            } else if (level.hasNeighborSignal(worldPosition)) {
                problem = Reason.REDSTONE;
            } else if (modifiers.isEmpty() || (zone && !hasSharedEffect())) {
                problem = Reason.NO_EFFECT;
            } else if (!zone && (recipient == null || !recipient.isAlive())) {
                problem = Reason.OWNER;
            } else if (storedEnergy < cost) {
                problem = Reason.ENERGY;
            } else {
                problem = Reason.READY;
                if (!running) {
                    running = true;
                    runningZone = zone;
                    if (!zone && owner != null) {
                        BeaconActions.add(level.getServer(), owner, this);
                    }
                }
                spend((int) cost);
                if (++cycle == CYCLE_TICKS) {
                    if (zone) {
                        applyZone(level, slots);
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

    private boolean hasSharedEffect() {
        return !java.util.Collections.disjoint(options.shared, modifiers.keySet());
    }

    private void applyZone(ServerLevel level, int slots) {
        lastSharingEnergy = 0;
        int radius = zoneRadius();
        int price = BeaconConfig.SHARING_ENERGY_PER_PLAYER.get();
        int payableSlots = price == 0 ? slots : Math.min(slots, storedEnergy / price);
        Set<UUID> teammates = payableSlots > 0 && owner != null && ModList.get().isLoaded("ftbteams")
            ? FtbTeamsCompat.teammates(owner) : Set.of();
        Vec3 center = worldPosition.getCenter();
        List<ServerPlayer> guests = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.position().distanceToSqr(center) > (double) radius * radius) {
                continue;
            }
            if (isOwner(player)) {
                BeaconEffects.applyZone(player, tier(), modifiers, options.shared);
            } else if (payableSlots > 0 && (options.guests.contains(player.getUUID()) || teammates.contains(player.getUUID()))) {
                guests.add(player);
            }
        }
        if (guests.size() > payableSlots) {
            guests.sort(Comparator.comparingDouble((ServerPlayer player) -> player.position().distanceToSqr(center))
                .thenComparing(ServerPlayer::getUUID));
        }
        int served = Math.min(payableSlots, guests.size());
        lastSharingEnergy = served * price;
        spend(lastSharingEnergy);
        for (ServerPlayer guest : guests.subList(0, served)) {
            BeaconEffects.applyZone(guest, tier(), modifiers, options.shared);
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
        long configRevision = BeaconConfig.reloadRevision();
        boolean sameRules = configRevision == validatedConfigRevision && cachedPlan == plan;
        if (sameRules && (now == lastValidation || now < nextValidation)) {
            return;
        }
        boolean canReuse = formed && sameRules && nextValidation != Long.MIN_VALUE;
        validatedConfigRevision = configRevision;
        lastValidation = now;
        // Keep periodic validations spread across ticks after a batch of chunks loads.
        long phase = Math.floorMod(HashCommon.murmurHash3(worldPosition.asLong()), RECHECK_TICKS);
        nextValidation = now + Math.floorMod(phase - Math.floorMod(now, RECHECK_TICKS) - 1, RECHECK_TICKS) + 1;
        BeaconClaims claims = BeaconClaims.get(level);
        boolean sameClaims = canReuse && claims.stillBound(worldPosition, validatedBinding);
        if (sameClaims && partsUnchanged(level)) {
            return;
        }
        layoutRevision++;
        if (cachedPlan != plan) {
            partPositions = plan.cells.stream().map(cell -> worldPosition.offset(cell.offset)).toList();
            partStates = new BlockState[partPositions.size()];
            cachedPlan = plan;
        }
        Map<BeaconModule, Integer> found = new LinkedHashMap<>();
        Map<BlockState, BeaconModule> resolvedModules = new IdentityHashMap<>();
        int sharingBlocks = 0;
        for (int i = 0; i < plan.cells.size(); i++) {
            var role = plan.cells.get(i).role;
            var partPos = partPositions.get(i);
            var state = level.getBlockState(partPos);
            partStates[i] = state;
            boolean modifierSlot = role == StructurePlans.Role.MODIFIER;
            boolean sharing = modifierSlot && BeaconComponents.isSharingBlock(state);
            var module = modifierSlot && !sharing
                ? resolvedModules.computeIfAbsent(state, BeaconComponents::modifier)
                : null;
            boolean accepts = modifierSlot ? sharing || module != null : plan.accepts(role, state);
            if (!accepts) {
                invalidateLayout(level, rejectedCell(state).reason, true);
                return;
            }
            if (!sameClaims && !claims.canBindFromLiveController(level, partPos, worldPosition)) {
                invalidateLayout(level, Reason.INCOMPATIBLE, true);
                return;
            }
            if (sharing) {
                sharingBlocks++;
            } else if (module != null) {
                found.merge(module, 1, Integer::sum);
            }
        }
        if (!sameClaims) {
            validatedBinding = claims.attachValidated(worldPosition, owner, partPositions);
        }
        found.keySet().removeIf(module -> !BeaconConfig.allows(module, plan.tier));
        if (!modifiers.equals(found)) {
            stop(level);
            modifiers.clear();
            modifiers.putAll(found);
            energyCostRevision = Long.MIN_VALUE;
        }
        installedSharingBlocks = sharingBlocks;
        formed = true;
    }

    private boolean partsUnchanged(ServerLevel level) {
        for (int i = 0; i < partPositions.size(); i++) {
            if (level.getBlockState(partPositions.get(i)) != partStates[i]) {
                return false;
            }
        }
        return true;
    }

    static CellState inspectCell(ServerLevel level, BeaconClaims claims, BlockPos controller, StructurePlans.Plan plan,
                                StructurePlans.Cell cell, BlockPos part) {
        if (level.isOutsideBuildHeight(part)) {
            return CellState.OUT_OF_WORLD;
        }
        if (!level.hasChunkAt(part)) {
            return CellState.UNLOADED;
        }
        BlockState state = level.getBlockState(part);
        if (!plan.accepts(cell.role, state)) {
            return rejectedCell(state);
        }
        return claims.canBind(level, part, controller) ? CellState.CORRECT : CellState.INCOMPATIBLE;
    }

    private static CellState rejectedCell(BlockState state) {
        if (state.isAir()) {
            return CellState.EMPTY;
        }
        return state.getBlock() instanceof PartBlock || BeaconComponents.isComponent(state)
            ? CellState.INCOMPATIBLE : CellState.OBSTRUCTED;
    }

    long layoutRevision() {
        return layoutRevision;
    }

    void structureChanged() {
        layoutRevision++;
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
        if (formed || problem != reason) {
            layoutRevision++;
        }
        validatedBinding = null;
        formed = false;
        problem = reason;
        modifiers.clear();
        energyCostRevision = Long.MIN_VALUE;
        installedSharingBlocks = 0;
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
        lastSharingEnergy = 0;
    }

    private long energyCost() {
        if (modifiers.isEmpty()) {
            return 0;
        }
        long revision = BeaconConfig.reloadRevision();
        if (revision == energyCostRevision) {
            return cachedEnergyCost;
        }
        long total = BeaconConfig.BASE_COST.get();
        for (Map.Entry<BeaconModule, Integer> entry : modifiers.entrySet()) {
            total += (long) BeaconConfig.modifierCost(entry.getKey()) * entry.getValue();
        }
        cachedEnergyCost = total;
        energyCostRevision = revision;
        return total;
    }

    private ControllerBlock.Status status() {
        if (!formed) {
            return ControllerBlock.Status.INCOMPLETE;
        }
        return running ? ControllerBlock.Status.ACTIVE : ControllerBlock.Status.INACTIVE;
    }

    void describe(ServerPlayer player) {
        player.sendSystemMessage(statusSummary());
        Object name = ownerName.isBlank() ? Component.translatable("personalbeacons.msg.unknown_owner") : ownerName;
        player.sendSystemMessage(Component.translatable("personalbeacons.msg.owner", name));
        player.sendSystemMessage(energySummary(currentEnergyCost()));
        player.sendSystemMessage(effectsSummary(modifiers));
        if (level instanceof ServerLevel serverLevel) {
            describeLockedModules(serverLevel, player);
        }
    }

    Component jadeEffects() {
        Map<BeaconModule, Integer> active = Map.of();
        if (running) {
            if (runningZone) {
                active = new LinkedHashMap<>();
                for (BeaconModule potion : options.shared) {
                    Integer count = modifiers.get(potion);
                    if (count != null) {
                        active.put(potion, count);
                    }
                }
            } else {
                active = modifiers;
            }
        }
        return effectsSummary(active);
    }

    private Component statusSummary() {
        Component statusText = Component.translatable("personalbeacons.status." + status().getSerializedName());
        return problem == Reason.ENERGY
            ? Component.translatable("personalbeacons.msg.summary_status", tier(), statusText)
            : Component.translatable("personalbeacons.msg.summary", tier(), statusText, problem.description());
    }

    private Component energySummary(int consumption) {
        return Component.translatable("personalbeacons.msg.energy", storedEnergy,
            BeaconConfig.CAPACITY.get(), consumption);
    }

    private static Component effectsSummary(Map<BeaconModule, Integer> modifiers) {
        MutableComponent effects = Component.empty();
        if (modifiers.isEmpty()) {
            effects.append(Component.translatable("personalbeacons.msg.none"));
        } else {
            boolean first = true;
            for (Map.Entry<BeaconModule, Integer> entry : modifiers.entrySet()) {
                if (!first) {
                    effects.append(", ");
                }
                effects.append(entry.getKey().effectName());
                effects.append(" ×" + entry.getValue());
                first = false;
            }
        }
        return Component.translatable("personalbeacons.msg.effects", effects);
    }

    private void describeLockedModules(ServerLevel level, ServerPlayer player) {
        int currentTier = tier();
        Map<BeaconModule, Integer> locked = new LinkedHashMap<>();
        for (StructurePlans.Cell cell : plan().cells) {
            BlockPos part = worldPosition.offset(cell.offset);
            if (cell.role != StructurePlans.Role.MODIFIER || !level.hasChunkAt(part)) {
                continue;
            }
            BeaconModule modifier = BeaconComponents.modifier(level.getBlockState(part));
            if (modifier != null && modifier.isActive() && !BeaconConfig.allows(modifier, currentTier)) {
                locked.merge(modifier, 1, Integer::sum);
            }
        }
        locked.forEach((modifier, count) -> {
            Component name = modifier.effectName();
            Component message = BeaconConfig.isModifierEnabled(modifier)
                ? Component.translatable("personalbeacons.msg.module_tier", name, count, BeaconConfig.minimumTier(modifier))
                : Component.translatable("personalbeacons.msg.module_disabled", name, count);
            player.sendSystemMessage(message);
        });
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
        if (!reserves.isEmpty()) {
            Set<BlockPos> slots = new HashSet<>();
            for (StructurePlans.Cell cell : plan().cells) {
                if (cell.role == StructurePlans.Role.MODIFIER) {
                    slots.add(cell.offset);
                }
            }
            var blocks = registries.lookupOrThrow(Registries.BLOCK);
            for (int i = 0; i < Math.min(reserves.size(), BeaconApi.MAX_CELLS); i++) {
                CompoundTag entry = reserves.getCompound(i);
                NbtUtils.readBlockPos(entry, "Offset").filter(slots::remove).ifPresent(offset -> {
                    BlockState state = NbtUtils.readBlockState(blocks, entry.getCompound("Neutral"));
                    if (!ModuleExchange.asItem(state).isEmpty()) {
                        neutralReserve.put(offset, state);
                    }
                });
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
        MISSING, INCOMPATIBLE, OBSTRUCTED, UNLOADED, REDSTONE, ENERGY, OWNER, NO_EFFECT, READY, OUT_OF_WORLD, DISABLED;

        Component description() {
            if (this == ENERGY) {
                return Component.translatable("personalbeacons.status.inactive");
            }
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

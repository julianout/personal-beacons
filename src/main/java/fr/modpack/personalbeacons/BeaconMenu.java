package fr.modpack.personalbeacons;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

final class BeaconMenu extends AbstractContainerMenu {
    static final int INSERT_SLOT = 0;
    static final int POWER_OFF = 0;
    static final int POWER_ON = 1;
    private final Inventory inventory;
    @Nullable private final BeaconTile beacon;
    final StructurePlans.Plan plan;
    @Nullable BeaconMenuPackets.View view;
    private int revision;
    private int ticks;
    private long layoutRevision = -1;
    private long configRevision = -1;
    private long nextEnvironmentCheck;
    private final ItemStack[] previousItems = new ItemStack[Inventory.INVENTORY_SIZE];
    private int highlighted = -1;
    private int feedbackIndex = -1;
    private int gapIndex = -1;
    private ModuleExchange.Result feedback = ModuleExchange.Result.of(ModuleExchange.Code.NONE);

    BeaconMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, null, buf.readVarInt());
    }

    BeaconMenu(int id, Inventory inventory, BeaconTile beacon) {
        this(id, inventory, beacon, beacon.tier());
    }

    private BeaconMenu(int id, Inventory inventory, @Nullable BeaconTile beacon, int tier) {
        super(ModContent.BEACON_MENU.get(), id);
        this.inventory = inventory;
        this.beacon = beacon;
        this.plan = StructurePlans.get(tier);
        addSlot(new Slot(new SimpleContainer(1), 0, 0, 0) {
            @Override
            public boolean isActive() {
                return false;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return false;
            }
        });
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            addSlot(inventorySlot(i, 0, 0));
        }
    }

    void positionInventory(int left, int top) {
        // The inventories and network slot IDs stay the same when the client repositions the slots.
        Slot first = getSlot(1);
        if (first.x == left && first.y == top) {
            return;
        }
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            Slot slot = inventorySlot(i, left, top);
            slot.index = i + 1;
            slots.set(slot.index, slot);
        }
    }

    private Slot inventorySlot(int index, int left, int top) {
        boolean hotbar = index >= 27;
        int inventoryIndex = hotbar ? index - 27 : 9 + index;
        int x = left + 18 * (index % 9);
        int y = top + (hotbar ? 58 : 18 * (index / 9));
        return new Slot(inventory, inventoryIndex, x, y);
    }

    @Override
    public boolean stillValid(Player player) {
        if (beacon == null) {
            return true;
        }
        BlockPos pos = beacon.getBlockPos();
        return player.level() == beacon.getLevel() && player.canInteractWithBlock(pos, 0)
            && player.level().hasChunkAt(pos) && player.level().getBlockEntity(pos) == beacon;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if ((button != POWER_OFF && button != POWER_ON) || !(player instanceof ServerPlayer serverPlayer)
            || beacon == null || !(beacon.getLevel() instanceof ServerLevel level) || !stillValid(player)
            || serverPlayer.isSpectator() || !beacon.isOwner(serverPlayer)) {
            return false;
        }
        beacon.setEnabled(level, button == POWER_ON);
        refresh(serverPlayer);
        return true;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (slot != INSERT_SLOT) {
            super.clicked(slot, button, type, player);
        } else if (type == ClickType.PICKUP && (button == 0 || button == 1) && player instanceof ServerPlayer serverPlayer) {
            install(serverPlayer, this::getCarried, () -> setCarried(getCarried().copyWithCount(getCarried().getCount() - 1)));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        if (slot > 0 && slot < slots.size() && player instanceof ServerPlayer serverPlayer) {
            Slot source = getSlot(slot);
            install(serverPlayer, source::getItem, () -> source.set(source.getItem().copyWithCount(source.getItem().getCount() - 1)));
        }
        return ItemStack.EMPTY;
    }

    private void install(ServerPlayer player, Supplier<ItemStack> source, Runnable consume) {
        ItemStack before = source.get().copy();
        if (beacon != null && !before.isEmpty() && stillValid(player)) {
            feedbackIndex = -1;
            gapIndex = -1;
            feedback = ModuleExchange.install(player, beacon, before, () -> ItemStack.matches(before, source.get()), consume);
            refresh(player);
        }
    }

    void removeModule(ServerPlayer player, int expectedRevision, int index, boolean confirmGap) {
        if (beacon == null || view == null || !stillValid(player)) {
            return;
        }
        feedbackIndex = index;
        if (revision != expectedRevision || index < 0 || index >= plan.cells.size() || view.cells().get(index).stateId() < 0) {
            feedback = ModuleExchange.Result.of(ModuleExchange.Code.CHANGED);
        } else {
            feedback = ModuleExchange.remove(player, beacon, plan.cells.get(index),
                Block.stateById(view.cells().get(index).stateId()), confirmGap && gapIndex == index);
        }
        gapIndex = feedback.code() == ModuleExchange.Code.PREVIEW_GAP ? index : -1;
        refresh(player);
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (beacon != null && inventory.player instanceof ServerPlayer player && (view == null || ++ticks % 10 == 0)) {
            refresh(player);
        }
    }

    private void refresh(ServerPlayer player) {
        if (beacon == null || !(beacon.getLevel() instanceof ServerLevel level) || !stillValid(player)) {
            return;
        }
        // Entity collisions, external blocks and protection rules can change without a beacon event.
        long now = level.getGameTime();
        boolean refreshLayout = view == null || now >= nextEnvironmentCheck
            || layoutRevision != beacon.layoutRevision() || configRevision != BeaconConfig.reloadRevision();
        if (refreshLayout) {
            layoutRevision = beacon.layoutRevision();
            configRevision = BeaconConfig.reloadRevision();
            nextEnvironmentCheck = now + 60;
        }
        var cells = refreshLayout ? readCells(level) : view.cells();
        boolean editable = ModuleExchange.canEdit(player, beacon, level);
        Set<Integer> installableItems = Set.of();
        if (editable) {
            boolean inventoryChanged = updateInventorySnapshot();
            installableItems = refreshLayout || inventoryChanged || !view.editable()
                ? ModuleExchange.installableItems(player, beacon, level) : view.installableItems();
        }
        var energy = beacon.energy();
        var next = new BeaconMenuPackets.View(containerId, revision, highlighted, Block.getId(beacon.getBlockState()), cells,
            energy.getEnergyStored(), energy.getMaxEnergyStored(), beacon.options.enabled, beacon.isOwner(player),
            editable, beacon.zoneMode(), feedbackIndex, feedback, installableItems);
        if (!next.equals(view)) {
            view = next;
            PacketDistributor.sendToPlayer(player, next);
        }
    }

    private boolean updateInventorySnapshot() {
        boolean changed = false;
        for (int i = 0; i < previousItems.length; i++) {
            ItemStack current = inventory.getItem(i);
            if (previousItems[i] == null || !ItemStack.matches(previousItems[i], current)) {
                previousItems[i] = current.copy();
                changed = true;
            }
        }
        return changed;
    }

    private List<BeaconMenuPackets.CellView> readCells(ServerLevel level) {
        BlockPos origin = beacon.getBlockPos();
        List<BeaconMenuPackets.CellView> cells = new ArrayList<>(plan.cells.size());
        int changed = -1;
        for (int i = 0; i < plan.cells.size(); i++) {
            StructurePlans.Cell cell = plan.cells.get(i);
            BlockPos pos = origin.offset(cell.offset);
            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                cells.add(BeaconMenuPackets.CellView.UNLOADED);
                continue;
            }
            var state = level.getBlockState(pos);
            BeaconModule modifier = cell.role == StructurePlans.Role.MODIFIER ? BeaconComponents.modifier(state) : null;
            boolean sharing = cell.role == StructurePlans.Role.MODIFIER && BeaconComponents.isSharingBlock(state);
            boolean enabled = sharing ? BeaconConfig.SHARING_ENABLED.get() : modifier != null && BeaconConfig.isModifierEnabled(modifier);
            var item = new BeaconMenuPackets.CellView(Block.getId(state),
                modifier == null ? 0 : BeaconConfig.minimumTier(modifier),
                enabled, (modifier != null || sharing) && beacon.reservedNeutral(cell.offset) != null);
            if (view != null && view.cells().get(i).stateId() != item.stateId()) {
                changed = i;
            }
            cells.add(item);
        }
        if (view == null || !cells.equals(view.cells())) {
            revision++;
            highlighted = changed;
            gapIndex = -1;
        }
        return List.copyOf(cells);
    }

    void receive(BeaconMenuPackets.View update) {
        if (containerId == update.menuId() && update.cells().size() == plan.cells.size()) {
            view = update;
        }
    }
}

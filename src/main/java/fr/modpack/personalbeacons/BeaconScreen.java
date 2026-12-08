package fr.modpack.personalbeacons;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = PersonalBeacons.ID, value = Dist.CLIENT)
final class BeaconScreen extends AbstractContainerScreen<BeaconMenu> {
    private static final int ROW_HEIGHT = BeaconScreenLayout.ROW_HEIGHT;
    private static final int FRAME = 0xFF242424;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int RECESS = 0xFF888888;
    private static final int TRIM = 0xFF555555;
    private static final int TEXT = 0xFF202020;
    private static final int MUTED = 0xFF444444;
    private static final int GREEN = 0xFF245E3C;
    private static final int WARNING = 0xFF75420B;
    private static final Component POWER_ON = Component.translatable("personalbeacons.screen.power_on");
    private static final Component POWER_OFF = Component.translatable("personalbeacons.screen.power_off");
    private final BeaconModelPreview preview = new BeaconModelPreview();
    private final List<PanelButton> removeButtons = new ArrayList<>();
    private BeaconScreenLayout layout = BeaconScreenLayout.fit(320, 240);
    private PanelButton powerButton;
    private int removeWidth;
    private List<ModuleRow> rows = List.of();
    private int scroll;
    private int dragButton = -1;
    private int insertButton = -1;
    private int revision = -1;
    private long highlightUntil;

    BeaconScreen(BeaconMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @SubscribeEvent
    static void register(RegisterMenuScreensEvent event) {
        event.register(ModContent.BEACON_MENU.get(), BeaconScreen::new);
    }

    @Override
    protected void init() {
        layout = BeaconScreenLayout.fit(width, height);
        imageWidth = layout.width();
        imageHeight = layout.height();
        super.init();
        quickCraftSlots.clear();
        isQuickCrafting = false;
        menu.positionInventory(layout.inventoryLeft() - leftPos, layout.inventoryTop() - topPos);
        dragButton = -1;
        insertButton = -1;
        removeButtons.clear();
        int powerWidth = Math.max(font.width(POWER_ON), font.width(POWER_OFF)) + 16;
        powerButton = addRenderableWidget(new PanelButton(layout.insideRight() - powerWidth, layout.y() + 5, powerWidth,
            POWER_ON, button -> {
                var view = menu.view;
                if (view != null && view.canTogglePower() && minecraft.gameMode != null) {
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                        view.enabled() ? BeaconMenu.POWER_OFF : BeaconMenu.POWER_ON);
                }
            }));
        var resetLabel = Component.translatable("personalbeacons.screen.reset");
        var resetCaption = layout.viewWidth() < 132 ? Component.literal("↺") : resetLabel;
        int resetWidth = font.width(resetCaption) + 10;
        var reset = new PanelButton(layout.split() - resetWidth - 7, layout.panelTop() + 3, resetWidth,
            resetCaption, button -> preview.reset());
        reset.setTooltip(Tooltip.create(resetLabel));
        addRenderableWidget(reset);
        removeWidth = Math.max(font.width(Component.translatable("personalbeacons.screen.remove")),
            font.width(Component.translatable("personalbeacons.screen.confirm"))) + 8;
        for (int i = 0; i < layout.rowCount(); i++) {
            final int line = i;
            var button = new PanelButton(removeLeft(), layout.rowsTop() + i * ROW_HEIGHT + 1, removeWidth,
                Component.translatable("personalbeacons.screen.remove"), widget -> remove(line));
            removeButtons.add(addRenderableWidget(button));
        }
        syncView();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        syncView();
    }

    @Override
    public void removed() {
        preview.close();
        super.removed();
    }

    private void syncView() {
        BeaconMenuPackets.View view = menu.view;
        if (view != null && view.revision() != revision) {
            revision = view.revision();
            highlightUntil = System.nanoTime() + 1_500_000_000L;
            var modules = new LinkedHashMap<BlockState, ModuleRow>();
            for (int i = 0; i < view.cells().size(); i++) {
                var cell = view.cells().get(i);
                if (menu.plan.cells.get(i).role != StructurePlans.Role.MODIFIER || cell.stateId() < 0) {
                    continue;
                }
                BlockState state = Block.stateById(cell.stateId());
                BeaconModule modifier = BeaconComponents.modifier(state);
                if (modifier == null ? !BeaconComponents.isSharingBlock(state) : !modifier.isActive()) {
                    continue;
                }
                ModuleRow previous = modules.get(state);
                int selected = previous == null || cell.reserved() ? i : previous.index;
                modules.put(state, new ModuleRow(state, modifier, cell.minimumTier(), cell.enabled(), selected,
                    previous == null ? 1 : previous.count + 1));
            }
            rows = List.copyOf(modules.values());
        }
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - layout.rowCount()));
        updateButtons();
    }

    private void updateButtons() {
        var view = menu.view;
        powerButton.visible = view != null;
        powerButton.active = view != null && view.canTogglePower();
        if (view != null) {
            powerButton.setMessage(view.enabled() ? POWER_ON : POWER_OFF);
        }
        for (int i = 0; i < removeButtons.size(); i++) {
            PanelButton button = removeButtons.get(i);
            button.visible = menu.view != null && scroll + i < rows.size();
            if (button.visible) {
                ModuleRow row = rows.get(scroll + i);
                button.active = menu.view.editable() && !ModuleExchange.asItem(row.state).isEmpty();
                button.setMessage(Component.translatable(askingToRemove(row) ? "personalbeacons.screen.confirm"
                    : "personalbeacons.screen.remove"));
            }
        }
    }

    private boolean askingToRemove(ModuleRow row) {
        return menu.view != null && menu.view.feedback().code() == ModuleExchange.Code.PREVIEW_GAP
            && menu.view.feedbackIndex() == row.index;
    }

    private void remove(int line) {
        if (menu.view != null && menu.view.editable() && scroll + line < rows.size()) {
            ModuleRow row = rows.get(scroll + line);
            PacketDistributor.sendToServer(new BeaconMenuPackets.Remove(menu.containerId, menu.view.revision(),
                row.index, askingToRemove(row)));
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.view != null && mouseX >= layout.insideRight() - 8 && mouseX < layout.insideRight()
            && mouseY >= layout.addTop() && mouseY < layout.bottom() - 6) {
            graphics.renderTooltip(font, Component.translatable("personalbeacons.screen.energy",
                menu.view.energy(), menu.view.capacity()), mouseX, mouseY);
        }
        int row = (mouseY - layout.rowsTop()) / ROW_HEIGHT + scroll;
        if (menu.view != null && layout.overRows(mouseX, mouseY) && mouseX < removeLeft() && row < rows.size()) {
            ModuleRow entry = rows.get(row);
            List<Component> details = new ArrayList<>();
            details.add(entry.state.getBlock().getName().withColor(ModifierPresentation.color(entry.modifier)));
            if (!entry.enabled) {
                details.add(Component.translatable("personalbeacons.screen.result.disabled"));
            } else if (entry.minimumTier > menu.plan.tier) {
                details.add(Component.translatable("personalbeacons.screen.result.tier", entry.minimumTier));
            } else if (menu.view.zone() && entry.modifier != null && !entry.modifier.isPotion()) {
                details.add(Component.translatable("personalbeacons.screen.personal_only"));
            }
            graphics.renderTooltip(font, details, java.util.Optional.empty(), mouseX, mouseY);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = layout.x();
        int y = layout.y();
        graphics.fill(x, y, layout.right(), layout.bottom(), FRAME);
        graphics.fill(x + 1, y + 1, layout.right() - 1, layout.bottom() - 1, TRIM);
        graphics.fill(x + 1, y + 1, layout.right() - 3, layout.bottom() - 3, 0xFFF2F2F2);
        graphics.fill(x + 3, y + 3, layout.right() - 3, layout.bottom() - 3, PANEL);
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), powerButton.getX() - x - 16),
            x + 8, y + 10, TEXT, false);
        graphics.fill(layout.leftPanel(), layout.panelTop() - 1, layout.insideRight(), layout.panelTop(), 0xFF9B9B9B);
        if (layout.viewHeight() > 0) {
            int viewX = layout.viewX();
            int viewY = layout.viewY();
            frame(graphics, viewX - 1, viewY - 1, layout.viewWidth() + 2, layout.viewHeight() + 2);
            graphics.fill(viewX, viewY, viewX + layout.viewWidth(), viewY + layout.viewHeight(), 0xFF666666);
        }
        graphics.drawString(font, Component.translatable("personalbeacons.screen.structure"),
            layout.leftPanel() + 4, layout.panelTop() + 6, TEXT, false);
        graphics.drawString(font, Component.translatable("personalbeacons.screen.modules"),
            layout.rightPanel() + 4, layout.panelTop() + 6, TEXT, false);
        var view = menu.view;
        renderInsert(graphics, mouseX, mouseY, view == null || view.editable());
        renderSlots(graphics);
        if (view != null) {
            renderEnergyBar(graphics, view);
            renderModuleFeedback(graphics, view.feedback());
            if (layout.viewHeight() > 0) {
                preview.draw(graphics, menu.plan, view, layout.viewX(), layout.viewY(), layout.viewWidth(),
                    layout.viewHeight(), System.nanoTime() < highlightUntil);
            }
            for (int i = 0; i < layout.rowCount() && scroll + i < rows.size(); i++) {
                renderRow(graphics, layout.rowsTop() + ROW_HEIGHT * i, rows.get(scroll + i));
            }
            if (layout.rowCount() > 0 && rows.size() > layout.rowCount()) {
                int track = layout.rowCount() * ROW_HEIGHT;
                int thumb = Math.max(8, track * layout.rowCount() / rows.size());
                int thumbTop = layout.rowsTop() + (track - thumb) * scroll / (rows.size() - layout.rowCount());
                int trackX = layout.addRight() - 2;
                graphics.fill(trackX, thumbTop, trackX + 1, thumbTop + thumb, TRIM);
            }
        }
        var controls = font.split(Component.translatable("personalbeacons.screen.camera"), layout.viewWidth());
        int controlsY = layout.viewY() + layout.viewHeight() + 3;
        int controlLines = Math.min(controls.size(), (layout.bottom() - controlsY - 5) / 9);
        for (int i = 0; i < controlLines; i++) {
            graphics.drawString(font, controls.get(i), layout.viewX(), controlsY + i * 9, MUTED, false);
        }
        graphics.drawString(font, playerInventoryTitle, layout.inventoryLeft(), layout.inventoryTop() - 11, MUTED, false);
    }

    private void renderInsert(GuiGraphics graphics, int mouseX, int mouseY, boolean editable) {
        int x = layout.addLeft();
        int y = layout.addTop();
        boolean hovering = editable && layout.overInsert(mouseX, mouseY);
        graphics.fill(x, y, layout.addRight(), layout.addBottom(), hovering ? 0xFFE0E0E0 : 0xFFB7B7B7);
        graphics.renderOutline(x, y, layout.addRight() - x, layout.addBottom() - y, TRIM);
        frame(graphics, x + 4, y + 4, 17, 17);
        graphics.drawString(font, "+", x + 12 - font.width("+") / 2, y + 9, TEXT, false);
        var lines = font.split(Component.translatable(editable ? "personalbeacons.screen.insert"
            : "personalbeacons.screen.read_only"), layout.addRight() - x - 30);
        int count = Math.min(2, lines.size());
        for (int i = 0; i < count; i++) {
            graphics.drawString(font, lines.get(i), x + 25, y + (25 - count * 9) / 2 + i * 9, TEXT, false);
        }
    }

    private void renderSlots(GuiGraphics graphics) {
        var view = menu.view;
        for (int i = 1; i < menu.slots.size(); i++) {
            var slot = menu.getSlot(i);
            int x = leftPos + slot.x - 1;
            int y = topPos + slot.y - 1;
            frame(graphics, x, y, 18, 18);
            ItemStack stack = slot.getItem();
            if (view != null && view.installableItems().contains(BuiltInRegistries.ITEM.getId(stack.getItem()))
                && ModuleExchange.asState(stack) != null) {
                graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFFFFFFFF);
            }
        }
    }

    private void renderEnergyBar(GuiGraphics graphics, BeaconMenuPackets.View view) {
        int right = layout.insideRight();
        int barX = right - 8;
        int barTop = layout.addTop();
        int barBottom = layout.bottom() - 6;
        frame(graphics, barX, barTop, 8, barBottom - barTop);
        graphics.fill(barX + 1, barTop + 1, right - 1, barBottom - 1, 0xFF292D2B);
        int capacityHeight = barBottom - barTop - 2;
        int filled = view.capacity() > 0
            ? Mth.clamp((int) (capacityHeight * (long) view.energy() / view.capacity()), 0, capacityHeight) : 0;
        if (filled > 0) {
            int fillTop = barBottom - 1 - filled;
            graphics.fillGradient(barX + 1, fillTop, right - 1, barBottom - 1, 0xFF55FFA6, 0xFF25BE79);
            graphics.fill(barX + 1, fillTop, barX + 2, barBottom - 1, 0xFF9AFFC8);
        }
    }

    private void renderModuleFeedback(GuiGraphics graphics, ModuleExchange.Result result) {
        if (result.code() != ModuleExchange.Code.NONE) {
            var message = Component.translatable("personalbeacons.screen.result." + result.code().name().toLowerCase(Locale.ROOT),
                result.tier());
            graphics.drawString(font, font.plainSubstrByWidth(message.getString(), layout.insideRight() - layout.addLeft()),
                layout.addLeft(), layout.y() + 20,
                switch (result.code()) {
                    case INSTALLED, REMOVED -> GREEN;
                    default -> WARNING;
                }, false);
        }
    }

    private int removeLeft() {
        return layout.addRight() - 5 - removeWidth;
    }

    private void renderRow(GuiGraphics graphics, int y, ModuleRow row) {
        int x = layout.addLeft();
        graphics.fill(x, y, layout.addRight() - 4, y + ROW_HEIGHT - 2, 0xFFB8B8B8);
        graphics.renderOutline(x, y, layout.addRight() - x - 4, ROW_HEIGHT - 2, 0xFF9A9A9A);
        ItemStack icon = new ItemStack(row.state.getBlock());
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 2, y + 2, 0);
        pose.scale(0.75F, 0.75F, 1F);
        graphics.renderItem(icon, 0, 0);
        pose.popPose();
        String label = row.modifier instanceof Modifier builtin && builtin.isPotion() && row.state.is(builtin.moduleBlock())
            ? builtin.effectName().getString() : row.state.getBlock().getName().getString();
        if (row.enabled && row.minimumTier > menu.plan.tier) {
            label = "T" + row.minimumTier + " · " + label;
        }
        String count = "×" + row.count;
        int countX = removeLeft() - font.width(count) - 3;
        graphics.drawString(font, font.plainSubstrByWidth(label, Math.max(0, countX - x - 18)), x + 16, y + 4,
            0xFF000000 | ModifierPresentation.color(row.modifier), true);
        graphics.drawString(font, count, countX, y + 4, MUTED, false);
    }

    private static void frame(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, RECESS);
        graphics.fill(x, y, x + width - 1, y + 1, TRIM);
        graphics.fill(x, y, x + 1, y + height - 1, TRIM);
        graphics.fill(x + 1, y + height - 1, x + width, y + height, 0xFFF2F2F2);
        graphics.fill(x + width - 1, y + 1, x + width, y + height, 0xFFF2F2F2);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 || button == 1) {
            if (layout.overInsert(mouseX, mouseY) && !menu.getCarried().isEmpty()) {
                slotClicked(menu.getSlot(BeaconMenu.INSERT_SLOT), BeaconMenu.INSERT_SLOT, button, ClickType.PICKUP);
                insertButton = button;
                return true;
            }
            if (layout.overModel(mouseX, mouseY) && menu.getCarried().isEmpty()) {
                dragButton = button;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragButton == button) {
            if (button == 0) {
                preview.yaw = (preview.yaw + (float) dx * 1.3F) % 360;
                preview.pitch = Mth.clamp(preview.pitch + (float) dy * 1.3F, -85, 85);
            } else {
                preview.panX = Mth.clamp(preview.panX + (float) dx, -100, 100);
                preview.panY = Mth.clamp(preview.panY + (float) dy, -80, 80);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (insertButton == button) {
            insertButton = -1;
            return true;
        }
        if (dragButton == button) {
            dragButton = -1;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (layout.overModel(mouseX, mouseY)) {
            preview.zoom = Mth.clamp(preview.zoom * (float) Math.pow(1.13, vertical), 0.45F, 3.2F);
            return true;
        }
        if (layout.overRows(mouseX, mouseY) && vertical != 0) {
            scroll = Mth.clamp(scroll - (int) Math.signum(vertical), 0, Math.max(0, rows.size() - layout.rowCount()));
            updateButtons();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    private record ModuleRow(BlockState state, @Nullable BeaconModule modifier, int minimumTier, boolean enabled, int index, int count) {}

    private static final class PanelButton extends Button {
        PanelButton(int x, int y, int width, Component label, OnPress action) {
            super(x, y, width, 14, label, action, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(getX(), getY(), getRight(), getBottom(), active && isHoveredOrFocused() ? 0xFFE5E5E5 : PANEL);
            graphics.renderOutline(getX(), getY(), getWidth(), getHeight(), active ? TRIM : RECESS);
            graphics.fill(getX() + 1, getY() + 1, getRight() - 1, getY() + 2, 0xFFF2F2F2);
            var font = Minecraft.getInstance().font;
            String label = font.plainSubstrByWidth(getMessage().getString(), getWidth() - 4);
            graphics.drawString(font, label, getX() + (getWidth() - font.width(label)) / 2,
                getY() + 3, active ? TEXT : MUTED, false);
        }
    }
}

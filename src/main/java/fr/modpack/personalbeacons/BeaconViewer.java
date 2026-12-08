package fr.modpack.personalbeacons;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

final class BeaconViewer {
    static final String STRUCTURE_CATEGORY = "beacon_structure";
    static final String MODIFIER_CATEGORY = "modifier_requirements";
    static final int WIDTH = 150;
    static final int STRUCTURE_HEIGHT = 128;
    static final int MODIFIER_HEIGHT = 58;
    static final int MODIFIER_SLOT_X = WIDTH / 2 - 8;

    private static final String PREFIX = "personalbeacons.viewer.";
    private static final int BACKGROUND = 0xff222c35;
    private static final int TEXT = 0xfff1f4f6;
    private static final int CONTROLLER_COLOR = 0xffe6d681;

    private BeaconViewer() {}

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(PersonalBeacons.ID, path);
    }

    static Component title(String category) {
        return Component.translatable("emi.category." + PersonalBeacons.ID + "." + category);
    }

    static ItemStack controller(int tier) {
        return new ItemStack(StructurePlans.get(tier).controller());
    }

    static ItemStack modifier(BeaconModule modifier) {
        return new ItemStack(modifier.moduleBlock());
    }

    static void drawModifierRequirement(GuiGraphics graphics, BeaconModule modifier) {
        var font = Minecraft.getInstance().font;
        boolean enabled = !modifier.isActive() || BeaconConfig.isModifierEnabled(modifier);
        graphics.fill(0, 21, WIDTH, MODIFIER_HEIGHT, BACKGROUND);
        var requirement = Component.translatable("personalbeacons.screen.result.tier", BeaconConfig.minimumTier(modifier));
        int y = enabled ? 35 : 25;
        for (var line : font.split(requirement, WIDTH - 8)) {
            graphics.drawCenteredString(font, line, WIDTH / 2, y, TEXT);
            y += font.lineHeight;
        }
        if (!enabled) {
            var disabled = Component.translatable("personalbeacons.screen.result.disabled");
            for (var line : font.split(disabled, WIDTH - 8)) {
                graphics.drawCenteredString(font, line, WIDTH / 2, y, 0xffffc274);
                y += font.lineHeight;
            }
        }
    }

    record Material(ItemStack stack, int color, StructurePlans.Role role) {}

    static List<Material> materials(StructurePlans.Plan plan) {
        List<Material> materials = new ArrayList<>();
        materials.add(new Material(controller(plan.tier), CONTROLLER_COLOR, null));
        for (var role : StructurePlans.Role.values()) {
            int color = switch (role) {
                case FRAME -> 0xff78d3d5;
                case PANEL -> 0xffacb9cc;
                case MODIFIER -> 0xffe3a1c9;
            };
            int count = plan.counts.getOrDefault(role, 0);
            materials.add(new Material(count == 0 ? ItemStack.EMPTY : new ItemStack(plan.defaultBlock(role), count),
                color, role));
        }
        return List.copyOf(materials);
    }

    static int materialX(int index) {
        return 17 + 34 * index;
    }

    static int materialY(int height) {
        return height - 17;
    }

    static final class LayerView {
        private static final int HEADER_HEIGHT = 16;
        private static final ScreenRectangle PREVIOUS = new ScreenRectangle(0, 0, 15, 14);
        private static final ScreenRectangle NEXT = new ScreenRectangle(WIDTH - 15, 0, 15, 14);

        private final List<Material> materials;
        private final Material[][][] cells;
        private final int radius;
        private final int lowest;
        private final int highest;
        private final int cellSize;
        private final int gridSize;
        private final int gridX;
        private final int gridY;
        private final int height;
        private int y;

        LayerView(StructurePlans.Plan plan, List<Material> materials, int height) {
            this.materials = materials;
            this.height = height;
            int radius = 0;
            int lowest = 0;
            int highest = 0;
            for (var cell : plan.cells) {
                BlockPos pos = cell.offset;
                radius = Math.max(radius, Math.max(Math.abs(pos.getX()), Math.abs(pos.getZ())));
                lowest = Math.min(lowest, pos.getY());
                highest = Math.max(highest, pos.getY());
            }
            this.radius = radius;
            this.lowest = lowest;
            this.highest = highest;
            y = highest;
            gridSize = 2 * radius + 1;
            cells = new Material[highest - lowest + 1][gridSize][gridSize];
            cells[-lowest][radius][radius] = materials.getFirst();
            for (var cell : plan.cells) {
                BlockPos pos = cell.offset;
                cells[pos.getY() - lowest][pos.getZ() + radius][pos.getX() + radius] =
                    materials.get(cell.role.ordinal() + 1);
            }
            int available = materialY(height) - HEADER_HEIGHT - 4;
            cellSize = Math.clamp(available / gridSize, 1, 16);
            gridX = (WIDTH - gridSize * cellSize) / 2;
            gridY = HEADER_HEIGHT + Math.max((available - gridSize * cellSize) / 2, 0);
        }

        void draw(GuiGraphics graphics, double mouseX, double mouseY) {
            var font = Minecraft.getInstance().font;
            drawButton(graphics, PREVIOUS, "<", y < highest, inside(PREVIOUS, mouseX, mouseY));
            drawButton(graphics, NEXT, ">", y > lowest, inside(NEXT, mouseX, mouseY));
            graphics.fill(17, 0, WIDTH - 17, 14, BACKGROUND);
            graphics.drawCenteredString(font, Component.translatable(PREFIX + "layer", y), WIDTH / 2, 3, TEXT);

            var layer = cells[y - lowest];
            graphics.fill(gridX, gridY, gridX + gridSize * cellSize, gridY + gridSize * cellSize, BACKGROUND);
            for (int z = 0; z < gridSize; z++) {
                for (int x = 0; x < gridSize; x++) {
                    Material material = layer[z][x];
                    if (material != null) {
                        drawMaterial(graphics, material, gridX + x * cellSize, gridY + z * cellSize, cellSize);
                    }
                }
            }
            for (int i = 0; i < materials.size(); i++) {
                drawMaterial(graphics, materials.get(i), materialX(i) - 9, materialY(height) + 4, 7);
            }
        }

        private static void drawMaterial(GuiGraphics graphics, Material material, int x, int y, int size) {
            int gap = size > 1 ? 1 : 0;
            graphics.fill(x, y, x + size - gap, y + size - gap, material.color());
            if (size >= 5) {
                if (material.role() == StructurePlans.Role.PANEL) {
                    graphics.fill(x, y + size / 2 - 1, x + size - gap, y + size / 2, BACKGROUND);
                } else if (material.role() == StructurePlans.Role.MODIFIER) {
                    graphics.fill(x + 1, y + 1, x + size - 2, y + size - 2, BACKGROUND);
                } else if (material.role() == null) {
                    graphics.fill(x + size / 2 - 1, y + size / 2 - 1, x + size / 2 + 1, y + size / 2 + 1, BACKGROUND);
                }
            }
        }

        private static void drawButton(GuiGraphics graphics, ScreenRectangle bounds, String label,
                                       boolean enabled, boolean hovered) {
            int bg = enabled && hovered ? 0xff426377 : BACKGROUND;
            graphics.fill(bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), bg);
            graphics.drawCenteredString(Minecraft.getInstance().font, label, bounds.left() + bounds.width() / 2,
                bounds.top() + 3, enabled ? TEXT : 0xff78848c);
        }

        List<Component> tooltip(double mouseX, double mouseY) {
            if (inside(PREVIOUS, mouseX, mouseY)) {
                return List.of(Component.translatable(PREFIX + "layer_above"));
            }
            if (inside(NEXT, mouseX, mouseY)) {
                return List.of(Component.translatable(PREFIX + "layer_below"));
            }
            if (mouseX < gridX || mouseX >= gridX + gridSize * cellSize
                || mouseY < gridY || mouseY >= gridY + gridSize * cellSize) {
                return List.of();
            }
            int x = (int) (mouseX - gridX) / cellSize;
            int z = (int) (mouseY - gridY) / cellSize;
            Material material = cells[y - lowest][z][x];
            return material == null ? List.of() : List.of(material.stack().getHoverName(),
                Component.translatable(PREFIX + "offset", x - radius, y, z - radius));
        }

        boolean click(double mouseX, double mouseY, int button) {
            if (button != 0) {
                return false;
            }
            if (y < highest && inside(PREVIOUS, mouseX, mouseY)) {
                y++;
            } else if (y > lowest && inside(NEXT, mouseX, mouseY)) {
                y--;
            } else {
                return false;
            }
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
            return true;
        }

        private static boolean inside(ScreenRectangle bounds, double x, double y) {
            return x >= bounds.left() && x < bounds.right() && y >= bounds.top() && y < bounds.bottom();
        }
    }
}

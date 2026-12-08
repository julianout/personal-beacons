package fr.modpack.personalbeacons;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

@EmiEntrypoint
public final class BeaconEmiPlugin implements EmiPlugin {
    @Override
    public void register(EmiRegistry registry) {
        var structures = new EmiRecipeCategory(BeaconViewer.id(BeaconViewer.STRUCTURE_CATEGORY),
            EmiStack.of(BeaconViewer.controller(1)));
        var modifiers = new EmiRecipeCategory(BeaconViewer.id(BeaconViewer.MODIFIER_CATEGORY),
            EmiStack.of(BeaconViewer.modifier(Modifier.CREATIVE_FLIGHT)));
        registry.addCategory(structures);
        registry.addCategory(modifiers);
        registry.addWorkstation(structures, EmiStack.of(ModContent.ASSEMBLER.get()));

        for (var plan : StructurePlans.all()) {
            registry.addRecipe(new StructureRecipe(structures, plan));
        }
        for (var modifier : BeaconApi.modules()) {
            registry.addRecipe(new ModifierRecipe(modifiers, modifier));
        }
    }

    private static final class StructureRecipe extends BasicEmiRecipe {
        private final StructurePlans.Plan plan;
        private final List<BeaconViewer.Material> materials;
        private final List<EmiStack> stacks;

        StructureRecipe(EmiRecipeCategory category, StructurePlans.Plan plan) {
            super(category, BeaconViewer.id("/beacon_structure/tier_" + plan.tier), BeaconViewer.WIDTH,
                BeaconViewer.STRUCTURE_HEIGHT);
            this.plan = plan;
            materials = BeaconViewer.materials(plan);
            stacks = materials.stream().map(material -> EmiStack.of(material.stack())).toList();
            outputs.add(stacks.getFirst());
            inputs.addAll(stacks.subList(1, stacks.size()));
        }

        @Override
        public boolean supportsRecipeTree() {
            return false;
        }

        @Override
        public boolean hideCraftable() {
            return true;
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            int height = widgets.getHeight();
            var view = new BeaconViewer.LayerView(plan, materials, height);
            widgets.add(new Widget() {
                @Override
                public Bounds getBounds() {
                    return new Bounds(0, 0, BeaconViewer.WIDTH, BeaconViewer.materialY(height) - 1);
                }

                @Override
                public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                    view.draw(graphics, mouseX, mouseY);
                }

                @Override
                public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
                    return view.tooltip(mouseX, mouseY).stream()
                        .map(text -> ClientTooltipComponent.create(text.getVisualOrderText())).toList();
                }

                @Override
                public boolean mouseClicked(int mouseX, int mouseY, int button) {
                    return view.click(mouseX, mouseY, button);
                }
            });
            for (int i = 0; i < stacks.size(); i++) {
                widgets.addSlot(stacks.get(i), BeaconViewer.materialX(i) - 1, BeaconViewer.materialY(height) - 1);
            }
        }
    }

    private static final class ModifierRecipe extends BasicEmiRecipe {
        private final BeaconModule modifier;

        ModifierRecipe(EmiRecipeCategory category, BeaconModule modifier) {
            super(category, modifier.id().withPrefix("/modifier_requirements/"), BeaconViewer.WIDTH,
                BeaconViewer.MODIFIER_HEIGHT);
            this.modifier = modifier;
            outputs.add(EmiStack.of(BeaconViewer.modifier(modifier)));
        }

        @Override
        public boolean supportsRecipeTree() {
            return false;
        }

        @Override
        public boolean hideCraftable() {
            return true;
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(outputs.getFirst(), BeaconViewer.MODIFIER_SLOT_X - 1, 0);
            widgets.addDrawable(0, 0, 0, 0,
                (graphics, mouseX, mouseY, delta) -> BeaconViewer.drawModifierRequirement(graphics, modifier));
        }
    }
}

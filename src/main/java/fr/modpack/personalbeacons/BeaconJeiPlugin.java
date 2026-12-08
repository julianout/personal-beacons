package fr.modpack.personalbeacons;

import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.inputs.IJeiGuiEventListener;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public final class BeaconJeiPlugin implements IModPlugin {
    private static final RecipeType<StructurePlans.Plan> STRUCTURES = RecipeType.create(PersonalBeacons.ID,
        BeaconViewer.STRUCTURE_CATEGORY, StructurePlans.Plan.class);
    private static final RecipeType<BeaconModule> MODIFIERS = RecipeType.create(PersonalBeacons.ID,
        BeaconViewer.MODIFIER_CATEGORY, BeaconModule.class);

    @Override
    public ResourceLocation getPluginUid() {
        return BeaconViewer.id("jei");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new StructureCategory(gui.createDrawableItemStack(BeaconViewer.controller(1))),
            new ModifierCategory(gui.createDrawableItemStack(BeaconViewer.modifier(Modifier.CREATIVE_FLIGHT))));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(STRUCTURES, StructurePlans.all());
        registration.addRecipes(MODIFIERS, BeaconApi.modules());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(STRUCTURES, ModContent.ASSEMBLER.get());
    }

    private abstract static class Category<T> implements IRecipeCategory<T> {
        private final RecipeType<T> type;
        private final IDrawable icon;
        private final int height;

        Category(RecipeType<T> type, IDrawable icon, int height) {
            this.type = type;
            this.icon = icon;
            this.height = height;
        }

        @Override
        public RecipeType<T> getRecipeType() {
            return type;
        }

        @Override
        public Component getTitle() {
            return BeaconViewer.title(type.getUid().getPath());
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public int getWidth() {
            return BeaconViewer.WIDTH;
        }

        @Override
        public int getHeight() {
            return height;
        }
    }

    private static final class StructureCategory extends Category<StructurePlans.Plan> {
        StructureCategory(IDrawable icon) {
            super(STRUCTURES, icon, BeaconViewer.STRUCTURE_HEIGHT);
        }

        @Override
        public ResourceLocation getRegistryName(StructurePlans.Plan plan) {
            return BeaconViewer.id("beacon_structure/tier_" + plan.tier);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, StructurePlans.Plan plan, IFocusGroup focuses) {
            List<BeaconViewer.Material> materials = BeaconViewer.materials(plan);
            for (int i = 0; i < materials.size(); i++) {
                var role = i == 0 ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT;
                builder.addSlot(role, BeaconViewer.materialX(i), BeaconViewer.materialY(getHeight()))
                    .setStandardSlotBackground().addItemStack(materials.get(i).stack());
            }
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder builder, StructurePlans.Plan plan, IFocusGroup focuses) {
            var widget = new StructureWidget(plan, getHeight());
            builder.addWidget(widget);
            builder.addGuiEventListener(widget);
        }
    }

    private static final class StructureWidget implements IRecipeWidget, IJeiGuiEventListener {
        private final BeaconViewer.LayerView view;
        private final ScreenRectangle area;

        StructureWidget(StructurePlans.Plan plan, int height) {
            view = new BeaconViewer.LayerView(plan, BeaconViewer.materials(plan), height);
            area = new ScreenRectangle(0, 0, BeaconViewer.WIDTH, BeaconViewer.materialY(height) - 1);
        }

        @Override
        public ScreenPosition getPosition() {
            return area.position();
        }

        @Override
        public ScreenRectangle getArea() {
            return area;
        }

        @Override
        public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
            view.draw(graphics, mouseX, mouseY);
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY) {
            tooltip.addAll(view.tooltip(mouseX, mouseY));
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return view.click(mouseX, mouseY, button);
        }
    }

    private static final class ModifierCategory extends Category<BeaconModule> {
        ModifierCategory(IDrawable icon) {
            super(MODIFIERS, icon, BeaconViewer.MODIFIER_HEIGHT);
        }

        @Override
        public ResourceLocation getRegistryName(BeaconModule modifier) {
            return modifier.id().withPrefix("modifier_requirements/");
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, BeaconModule modifier, IFocusGroup focuses) {
            builder.addOutputSlot(BeaconViewer.MODIFIER_SLOT_X, 1)
                .setStandardSlotBackground().addItemStack(BeaconViewer.modifier(modifier));
        }

        @Override
        public void draw(BeaconModule modifier, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
            BeaconViewer.drawModifierRequirement(graphics, modifier);
        }
    }
}

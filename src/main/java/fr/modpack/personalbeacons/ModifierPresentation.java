package fr.modpack.personalbeacons;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.jetbrains.annotations.Nullable;

final class ModifierPresentation {
    private static final int SHARING_COLOR = 0x88C7EF;

    private ModifierPresentation() {}

    static int color(@Nullable BeaconModule module) {
        return module == null ? SHARING_COLOR : module.nameColor();
    }

    static void addTooltip(ItemTooltipEvent event) {
        if (!(event.getItemStack().getItem() instanceof BlockItem item) || event.getToolTip().isEmpty()) {
            return;
        }
        var state = item.getBlock().defaultBlockState();
        var module = BeaconComponents.modifier(state);
        if (module == null) {
            module = BeaconApi.declaredModifier(item.getBlock());
        }
        if (module == null && !BeaconComponents.isSharingBlock(state)) {
            return;
        }
        var tooltip = event.getToolTip();
        tooltip.set(0, tooltip.getFirst().copy().withColor(color(module)));
        var lore = module == null ? Component.translatable("personalbeacons.lore.sharing") : module.lore();
        tooltip.add(1, lore.copy().withStyle(ChatFormatting.GRAY));
    }
}

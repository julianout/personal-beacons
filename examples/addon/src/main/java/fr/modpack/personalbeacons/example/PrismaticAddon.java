package fr.modpack.personalbeacons.example;

import fr.modpack.personalbeacons.BeaconApi;
import fr.modpack.personalbeacons.ControllerBlock;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(PrismaticAddon.ID)
public final class PrismaticAddon {
    public static final String ID = "prismaticbeacons";
    private static final int TIER = 7;
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredBlock<Block> CURRENT = BLOCKS.register("prismatic_current",
        () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.SEA_LANTERN)));
    private static final DeferredBlock<ControllerBlock> CONTROLLER = BLOCKS.register("prismatic_controller",
        () -> new ControllerBlock(TIER, BlockBehaviour.Properties.ofFullCopy(Blocks.AMETHYST_BLOCK).noOcclusion()));

    static {
        ITEMS.registerSimpleBlockItem(CURRENT);
        ITEMS.registerSimpleBlockItem(CONTROLLER);
    }

    public PrismaticAddon(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(PrismaticAddon::addCreativeItems);

        BeaconApi.registerModifier(new BeaconApi.ModifierDefinition(
            ResourceLocation.fromNamespaceAndPath(ID, "prismatic_current"),
            CURRENT, () -> MobEffects.DOLPHINS_GRACE, TIER, 120, 0x7BDBE2,
            Component.translatable("prismaticbeacons.lore.prismatic_current")));

        BeaconApi.registerTier(new BeaconApi.TierDefinition(
            TIER, CONTROLLER, () -> Blocks.AMETHYST_BLOCK, () -> Blocks.TINTED_GLASS,
            List.of(
                cell(-1, 0, 0, BeaconApi.Role.FRAME),
                cell(1, 0, 0, BeaconApi.Role.FRAME),
                cell(0, -1, -1, BeaconApi.Role.FRAME),
                cell(0, -1, 1, BeaconApi.Role.FRAME),
                cell(-1, -1, 0, BeaconApi.Role.PANEL),
                cell(1, -1, 0, BeaconApi.Role.PANEL),
                cell(0, -1, 0, BeaconApi.Role.PANEL),
                cell(0, 0, -1, BeaconApi.Role.MODIFIER),
                cell(0, 0, 1, BeaconApi.Role.MODIFIER)),
            0x65DAE2));
    }

    private static BeaconApi.Cell cell(int x, int y, int z, BeaconApi.Role role) {
        return new BeaconApi.Cell(new BlockPos(x, y, z), role);
    }

    private static void addCreativeItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.FUNCTIONAL_BLOCKS)) {
            event.accept(CONTROLLER.get());
            event.accept(CURRENT.get());
        }
    }
}

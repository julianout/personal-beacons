package fr.modpack.personalbeacons;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

final class ModContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(PersonalBeacons.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PersonalBeacons.ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, PersonalBeacons.ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PersonalBeacons.ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, PersonalBeacons.ID);
    private static final List<Supplier<? extends Item>> TAB_ITEMS = new ArrayList<>();

    static final List<DeferredBlock<ControllerBlock>> CONTROLLERS = new ArrayList<>(6);
    static final List<DeferredBlock<PartBlock>> FRAMES = new ArrayList<>(6);
    static final Map<Modifier, DeferredBlock<PartBlock>> MODIFIERS = new EnumMap<>(Modifier.class);
    static final DeferredBlock<PartBlock> PANEL;
    static final DeferredBlock<PartBlock> SHARING_BLOCK;
    static final Supplier<AssemblerItem> ASSEMBLER;
    static final Supplier<TerminalItem> TERMINAL;
    static final Supplier<MenuType<BeaconMenu>> BEACON_MENU = MENUS.register("beacon",
        () -> IMenuTypeExtension.create(BeaconMenu::new));

    static {
        for (int tier = 1; tier <= BeaconApi.BUILTIN_TIERS; tier++) {
            int rank = tier;
            CONTROLLERS.add(block("controller_" + rank, () -> new ControllerBlock(rank)));
            FRAMES.add(block("frame_" + rank, () -> new PartBlock(false)));
        }
        PANEL = block("panel", () -> new PartBlock(false));
        block("panel_clear", () -> new PartBlock(true));
        SHARING_BLOCK = block("sharing_block", () -> new PartBlock(false));
        for (Modifier modifier : Modifier.values()) {
            MODIFIERS.put(modifier, block(modifier.blockId(), () -> new PartBlock(false)));
        }
        for (String crystal : List.of("litherite", "erodium", "kyronite", "pladium", "ionite", "aethium", "lonsdaleite")) {
            block(crystal + "_block", ModContent::materialBlock);
            item(crystal + "_crystal", () -> new Item(new Item.Properties()));
        }
        block("mica", ModContent::materialBlock);
        ASSEMBLER = item("assembler", AssemblerItem::new);
        TERMINAL = item("terminal", TerminalItem::new);
        for (String id : List.of("beacon_core", "connector", "interconnect", "modifier_component", "speed_component")) {
            item(id, () -> new Item(new Item.Properties()));
        }
    }

    static final Supplier<BlockEntityType<BeaconTile>> CONTROLLER_ENTITY = ENTITIES.register("controller",
        () -> BlockEntityType.Builder.of(BeaconTile::new, BeaconApi.controllerBlocks()).build(null));

    static {
        TABS.register("personalbeacons", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.personalbeacons"))
            .icon(() -> CONTROLLERS.getFirst().get().asItem().getDefaultInstance())
            .displayItems((parameters, output) -> TAB_ITEMS.forEach(supplier -> output.accept(supplier.get())))
            .build());
    }

    private ModContent() {}

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        TABS.register(bus);
        MENUS.register(bus);
        bus.addListener(ModContent::registerEnergy);
    }

    private static void registerEnergy(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CONTROLLER_ENTITY.get(),
            (controller, face) -> controller.energy());
    }

    private static <T extends Block> DeferredBlock<T> block(String id, Supplier<T> factory) {
        DeferredBlock<T> block = BLOCKS.register(id, factory);
        TAB_ITEMS.add(ITEMS.registerSimpleBlockItem(block));
        return block;
    }

    private static <T extends Item> Supplier<T> item(String id, Supplier<T> factory) {
        Supplier<T> item = ITEMS.register(id, factory);
        TAB_ITEMS.add(item);
        return item;
    }

    private static Block materialBlock() {
        return new Block(BlockBehaviour.Properties.of().strength(2.0F, 5.0F).sound(SoundType.STONE)
            .requiresCorrectToolForDrops());
    }
}

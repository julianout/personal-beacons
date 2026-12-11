package fr.modpack.personalbeacons;

import io.netty.buffer.Unpooled;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder(PersonalBeacons.ID)
@PrefixGameTestTemplate(false)
public final class BeaconHighlightSmoke {
    @GameTest(template = "smoke_space")
    public static void menuHighlightsOnlyInstallableStacks(GameTestHelper test) {
        BlockPos origin = new BlockPos(3, 3, 3);
        test.setBlock(origin, ModContent.CONTROLLERS.getFirst().get());
        var plan = StructurePlans.get(1);
        for (var cell : plan.cells) {
            test.setBlock(origin.offset(cell.offset), cell.role.defaultBlock(1));
        }
        BeaconTile beacon = test.getBlockEntity(origin);
        var level = test.getLevel();
        var owner = test.makeMockServerPlayerInLevel();
        var guest = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(owner.connection.getConnection());
        NetworkRegistry.configureMockConnection(guest.connection.getConnection());
        var interaction = test.absolutePos(origin).getCenter().add(0, -0.5, 2);
        owner.setPos(interaction);
        guest.setPos(interaction);
        beacon.setOwner(owner);
        var ownerInventory = owner.getInventory();
        var haste = new ItemStack(ModContent.MODIFIERS.get(Modifier.HASTE).get());
        var hasteId = BuiltInRegistries.ITEM.getId(haste.getItem());
        var namedHaste = haste.copy();
        namedHaste.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        ownerInventory.setItem(0, namedHaste);
        ownerInventory.setItem(1, new ItemStack(Items.STONE));
        ownerInventory.setItem(2, new ItemStack(ModContent.MODIFIERS.get(Modifier.NEUTRAL).get()));
        ownerInventory.setItem(3, new ItemStack(ModContent.MODIFIERS.get(Modifier.FILTERED_MAGNET).get()));
        ownerInventory.setItem(10, haste);
        guest.getInventory().setItem(0, haste.copy());
        var ownerMenu = new BeaconMenu(1, ownerInventory, beacon);
        var guestMenu = new BeaconMenu(1, guest.getInventory(), beacon);
        ownerMenu.broadcastChanges();
        guestMenu.broadcastChanges();
        test.assertTrue(ownerMenu.view.installableItems().equals(Set.of(hasteId)),
            "Only the compatible effect should be offered at T1, expected " + hasteId + ", got " + ownerMenu.view.installableItems());
        test.assertTrue(ModuleExchange.asState(namedHaste) == null, "Named stacks should not be highlighted");
        test.assertTrue(guestMenu.view.installableItems().isEmpty(), "Read-only viewers should have no highlights");
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            BeaconMenuPackets.View.CODEC.encode(buf, ownerMenu.view);
            test.assertTrue(BeaconMenuPackets.View.CODEC.decode(buf).installableItems().equals(Set.of(hasteId)),
                "Eligibility must survive the round trip to the client");
        } finally {
            buf.release();
        }

        for (var cell : plan.cells) {
            if (cell.role == StructurePlans.Role.MODIFIER) {
                test.setBlock(origin.offset(cell.offset), ModContent.MODIFIERS.get(Modifier.HASTE).get());
            }
        }
        test.assertTrue(ModuleExchange.installableItems(owner, beacon, level).isEmpty(),
            "A full beacon should offer no items");
        test.assertTrue(ModuleExchange.install(owner, beacon, haste, () -> true, () -> {}).code()
            == ModuleExchange.Code.NO_SLOT, "A full beacon should deny the same item");
        test.succeed();
    }
}

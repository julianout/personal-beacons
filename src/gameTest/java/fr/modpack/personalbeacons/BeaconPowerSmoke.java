package fr.modpack.personalbeacons;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(PersonalBeacons.ID)
@PrefixGameTestTemplate(false)
public final class BeaconPowerSmoke {
    @GameTest(template = "smoke_space")
    public static void ownerCanStopAndRestartBeacon(GameTestHelper test) {
        BlockPos origin = new BlockPos(3, 3, 3);
        test.setBlock(origin, ModContent.CONTROLLERS.getFirst().get());
        int module = 0;
        for (var cell : StructurePlans.get(1).cells) {
            var block = cell.role.defaultBlock(1);
            if (cell.role == StructurePlans.Role.MODIFIER) {
                switch (module++) {
                    case 0 -> block = ModContent.MODIFIERS.get(Modifier.HASTE).get();
                    case 1 -> block = ModContent.SHARING_BLOCK.get();
                }
            }
            test.setBlock(origin.offset(cell.offset), block);
        }
        BeaconTile beacon = test.getBlockEntity(origin);
        var level = test.getLevel();
        var owner = test.makeMockServerPlayerInLevel();
        var guest = test.makeMockServerPlayerInLevel();
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(owner.connection.getConnection());
        var interaction = test.absolutePos(origin).getCenter().add(0, -0.5, 2);
        owner.setPos(interaction);
        guest.setPos(interaction);
        beacon.setOwner(owner);
        beacon.options.zone = true;
        beacon.options.shared.add(Modifier.HASTE);
        beacon.energy().receiveEnergy(50_000, false);
        var menu = new BeaconMenu(1, owner.getInventory(), beacon);
        var guestMenu = new BeaconMenu(1, guest.getInventory(), beacon);

        var oldOptions = new BeaconOptions();
        oldOptions.load(new net.minecraft.nbt.CompoundTag());
        test.assertTrue(oldOptions.enabled, "Old beacons must default to on");

        test.runAfterDelay(5, () -> {
            test.assertTrue(beacon.getBlockState().getValue(ControllerBlock.STATUS) == ControllerBlock.Status.ACTIVE,
                "Powered beacon must start");
            test.assertTrue(!guestMenu.clickMenuButton(guest, BeaconMenu.POWER_OFF), "Guest cannot turn off the beacon");
            test.assertTrue(menu.clickMenuButton(owner, BeaconMenu.POWER_OFF), "Owner can turn off the beacon");
            test.assertTrue(menu.clickMenuButton(owner, BeaconMenu.POWER_OFF), "Repeated off must not turn it on");
            var snapshot = beacon.saveWithoutMetadata(level.registryAccess());
            var reloaded = new BeaconTile(beacon.getBlockPos(), beacon.getBlockState());
            reloaded.loadWithComponents(snapshot, level.registryAccess());
            test.assertTrue(!reloaded.options.enabled, "Off must survive saving and loading");
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                BeaconMenuPackets.View.CODEC.encode(buf, menu.view);
                var view = BeaconMenuPackets.View.CODEC.decode(buf);
                test.assertTrue(!view.enabled() && view.canTogglePower(), "Menu packet must report off state and permission");
            } finally {
                buf.release();
            }
            int energyAtStop = beacon.energy().getEnergyStored();

            test.runAfterDelay(5, () -> {
                test.assertTrue(beacon.getBlockState().getValue(ControllerBlock.STATUS) == ControllerBlock.Status.INACTIVE,
                    "Off must disable the active block state and beam");
                test.assertTrue(beacon.energy().getEnergyStored() == energyAtStop, "Off must stop FE consumption");
                test.assertTrue(menu.clickMenuButton(owner, BeaconMenu.POWER_ON), "Owner can restart the beacon");
                test.runAfterDelay(5, () -> {
                    test.assertTrue(beacon.getBlockState().getValue(ControllerBlock.STATUS) == ControllerBlock.Status.ACTIVE,
                        "On must restart a powered beacon");
                    test.assertTrue(beacon.energy().getEnergyStored() < energyAtStop, "On must resume FE consumption");
                    test.succeed();
                });
            });
        });
    }
}

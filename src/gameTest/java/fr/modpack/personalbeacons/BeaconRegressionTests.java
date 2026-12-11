package fr.modpack.personalbeacons;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder(PersonalBeacons.ID)
@PrefixGameTestTemplate(false)
public final class BeaconRegressionTests {
    @GameTest(template = "smoke_space")
    public static void zoneNeedsInstalledSelection(GameTestHelper test) {
        BlockPos origin = new BlockPos(3, 3, 3);
        test.setBlock(origin, ModContent.CONTROLLERS.getFirst().get());
        int slot = 0;
        for (var cell : StructurePlans.get(1).cells) {
            var block = cell.role.defaultBlock(1);
            if (cell.role == StructurePlans.Role.MODIFIER) {
                switch (slot++) {
                    case 0 -> block = ModContent.MODIFIERS.get(Modifier.HASTE).get();
                    case 1 -> block = ModContent.SHARING_BLOCK.get();
                }
            }
            test.setBlock(origin.offset(cell.offset), block);
        }
        BeaconTile beacon = test.getBlockEntity(origin);
        beacon.options.zone = true;
        beacon.options.shared.add(Modifier.SPEED);
        beacon.energy().receiveEnergy(50_000, false);
        test.runAfterDelay(5, () -> {
            test.assertTrue(beacon.problem() == BeaconTile.Reason.NO_EFFECT && beacon.currentEnergyCost() == 0
                && beacon.energy().getEnergyStored() == 50_000, "No installed selection must mean zero FE");
            beacon.options.shared.add(Modifier.HASTE);
            test.runAfterDelay(5, () -> {
                int stored = beacon.energy().getEnergyStored();
                test.assertTrue(stored < 50_000 && beacon.problem() == BeaconTile.Reason.READY, "Selection should start the zone");
                beacon.options.shared.clear();
                test.runAfterDelay(5, () -> {
                    test.assertTrue(beacon.energy().getEnergyStored() == stored
                        && beacon.getBlockState().getValue(ControllerBlock.STATUS) == ControllerBlock.Status.INACTIVE,
                        "Clearing the selection must stop the beam and the FE drain");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "smoke_space")
    public static void assemblerSkipsOccupiedCells(GameTestHelper test) {
        BlockPos origin = new BlockPos(3, 3, 3);
        test.setBlock(origin, ModContent.CONTROLLERS.getFirst().get());
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.setGameMode(GameType.CREATIVE);
        BlockPos controller = test.absolutePos(origin);
        var cell = StructurePlans.get(1).cells.getFirst();
        BlockPos target = controller.offset(cell.offset);
        player.setPos(target.getCenter().add(0, -0.5, 0));
        ItemStack assembler = new ItemStack(ModContent.ASSEMBLER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, assembler);
        var hit = new BlockHitResult(controller.getCenter(), Direction.UP, controller, false);
        var use = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        assembler.getItem().onItemUseFirst(assembler, use);
        test.assertTrue(test.getLevel().isEmptyBlock(target), "Assembler enclosed player");
        player.setPos(controller.above().getCenter());
        assembler.getItem().onItemUseFirst(assembler, use);
        test.assertTrue(test.getLevel().getBlockState(target).is(cell.role.defaultBlock(1)), "Free cell skipped");
        test.succeed();
    }

    @GameTest(template = "smoke_space")
    public static void bindingsAreLocal(GameTestHelper test) {
        var claims = new BeaconClaims();
        var a = BlockPos.ZERO;
        var b = a.east(8);
        var binding = claims.attachValidated(a, null, List.of(a.above()));
        claims.attachValidated(b, null, List.of(b.above()));
        claims.release(b);
        test.assertTrue(claims.stillBound(a, binding), "Unrelated controller invalidated the binding");
        claims.release(a);
        claims.attachValidated(a, null, List.of(a.above()));
        test.assertTrue(!claims.stillBound(a, binding), "Reusing coordinates must not revive the old binding");
        test.succeed();
    }

    @GameTest(template = "smoke_space")
    public static void zoneVisionStaysStable(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        var modules = Map.<BeaconModule, Integer>of(Modifier.NIGHT_VISION, 1, Modifier.SPEED, 1);
        BeaconEffects.applyZone(player, 1, modules, modules.keySet());
        test.assertTrue(player.getEffect(MobEffects.NIGHT_VISION).getDuration() > 200, "Vision would flicker");
        test.assertTrue(player.getEffect(MobEffects.MOVEMENT_SPEED).getDuration() == 60, "Speed duration changed");
        test.succeed();
    }

    @GameTest(template = "smoke_space")
    public static void disabledSharingAndMenuCache(GameTestHelper test) {
        var origin = new BlockPos(3, 3, 3);
        test.setBlock(origin, ModContent.CONTROLLERS.getFirst().get());
        BeaconTile beacon = test.getBlockEntity(origin);
        var owner = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(owner.connection.getConnection());
        owner.setPos(test.absolutePos(origin).getCenter().add(0, 0, 2));
        beacon.setOwner(owner);
        var menu = new BeaconMenu(1, owner.getInventory(), beacon);
        menu.broadcastChanges();
        var cells = menu.view.cells();
        owner.getInventory().setItem(1, new ItemStack(ModContent.SHARING_BLOCK.get()));
        beacon.energy().receiveEnergy(100, false);
        for (int i = 0; i < 10; i++) menu.broadcastChanges();
        test.assertTrue(cells == menu.view.cells() && menu.view.energy() == 100
            && menu.view.installableItems().size() == 1, "Inventory and energy should update without rebuilding cells");
        boolean enabled = BeaconConfig.SHARING_ENABLED.get();
        try {
            BeaconConfig.SHARING_ENABLED.set(false);
            test.assertTrue(ModuleExchange.installableItems(owner, beacon, test.getLevel()).isEmpty(), "Sharing highlighted");
            var result = ModuleExchange.install(owner, beacon, owner.getInventory().getItem(1), () -> true,
                () -> test.fail("Disabled sharing block consumed"));
            test.assertTrue(result.code() == ModuleExchange.Code.DISABLED, "Sharing installation not refused");
        } finally {
            BeaconConfig.SHARING_ENABLED.set(enabled);
        }
        test.succeed();
    }
}

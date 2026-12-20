package dev.oculifelis.appliedhardlight.test;

import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.crafting.CraftingJobStatus;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import net.minecraft.network.chat.Component;
import appeng.api.networking.IGrid;
import appeng.api.networking.GridFlags;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.HardlightTileBlock;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.CraftOverride;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.network.AHNetwork;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@Mod("appliedhardlight_test")
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class AppliedHardlightGameTests {

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void opticalEmitterMultiHopMirrorBridge(GameTestHelper helper) {
        BlockPos pCtrl = new BlockPos(1, 2, 1);
        BlockPos pEmitA = new BlockPos(1, 2, 2);
        BlockPos pMirror = new BlockPos(1, 2, 6);
        BlockPos pEmitB = new BlockPos(5, 2, 6);
        BlockPos pTable = new BlockPos(6, 2, 6);

        helper.setBlock(pCtrl, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pEmitA, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.setBlock(pMirror, AHBlocks.FLUIX_MIRROR.get().defaultBlockState());
        helper.setBlock(pEmitB, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.setBlock(pTable, AHBlocks.GRID_HOLOTABLE.get().defaultBlockState());

        helper.runAfterDelay(10, () -> {
            HardlightEmitterBlockEntity a = helper.getBlockEntity(pEmitA);
            FluixMirrorBlockEntity m = helper.getBlockEntity(pMirror);
            m.setNextTargetPos(helper.absolutePos(pEmitB));
            a.setNextHopPos(helper.absolutePos(pMirror));
        });

        helper.runAfterDelay(55, () -> {
            HardlightEmitterBlockEntity a = helper.getBlockEntity(pEmitA);
            GridHolotableBlockEntity table = helper.getBlockEntity(pTable);
            if (!a.isBeamActive() || a.getResolvedPath().size() != 3) {
                helper.fail("Expected 3-point mirror beam path; active=" + a.isBeamActive() + " pts=" + a.getResolvedPath().size());
                return;
            }
            IGrid gA = a.getMainNode().getGrid();
            IGrid gT = table.getMainNode().getGrid();
            if (gA == null || gA != gT) {
                helper.fail("Expected Emitter A -> Fluix Mirror -> Emitter B -> Holotable to share one ME grid");
                return;
            }
            helper.assertTrue(a.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(),
                    "The emitter should accept a Capacity Card while online");
            helper.assertTrue(a.getMainNode().getNode().hasFlag(GridFlags.DENSE_CAPACITY),
                    "The installed card should give the live emitter dense channels");
            helper.assertTrue(AEItems.CAPACITY_CARD.is(a.getUpgrades().extractItem(0, 1, false)),
                    "The emitter Capacity Card should be removable");
            helper.assertTrue(!a.getMainNode().getNode().hasFlag(GridFlags.DENSE_CAPACITY),
                    "Removing the card should restore standard channels");
            // Scan while the beam still joins the powered network.
            table.rescanGrid();
            if (table.getPackedNodes().length < 4 || table.getPackedEdges().length < 3) {
                helper.fail("Expected Grid Holotable to scan the linked nodes and edges; nodes=" + table.getPackedNodes().length / 4
                            + " edges=" + table.getPackedEdges().length / 3);
                return;
            }
            double linkedPower = a.getMainNode().getNode().getIdlePowerUsage();
            a.setNextHopPos(null);
            double unlinkedPower = a.getMainNode().getNode().getIdlePowerUsage();
            helper.assertTrue(linkedPower > unlinkedPower
                            && Math.abs(unlinkedPower - dev.oculifelis.appliedhardlight.config.AHConfig.EMITTER_BASE_POWER.get()) < 1e-6,
                    "Unlinking should drop the emitter to base power; linked=" + linkedPower + " unlinked=" + unlinkedPower);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void hardlightTileDoesNotSuffocate(GameTestHelper helper) {
        BlockPos rel = new BlockPos(2, 2, 2);
        helper.setBlock(rel, AHBlocks.HARDLIGHT_TILE.get().defaultBlockState());
        BlockPos abs = helper.absolutePos(rel);
        BlockState tile = helper.getLevel().getBlockState(abs);
        helper.assertTrue(!tile.isSuffocating(helper.getLevel(), abs),
                "Hardlight tiles should not suffocate entities inside them");
        helper.assertTrue(!tile.isViewBlocking(helper.getLevel(), abs),
                "Hardlight tiles should not block the view of a player inside them");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void bridgeWideProjectsAndRetractsCleanly(GameTestHelper helper) {
        BlockPos pPower = new BlockPos(5, 2, 1);
        BlockPos pProj = new BlockPos(5, 2, 2);
        helper.setBlock(pPower, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState()
                .setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));

        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = helper.getBlockEntity(pProj);
            helper.assertTrue(be.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(),
                    "The first Capacity Card should fit");
            helper.assertTrue(be.getUpgrades().insertItem(1, AEItems.CAPACITY_CARD.stack(), false).isEmpty(),
                    "The second Capacity Card should fit");
        });

        helper.runAfterDelay(35, () -> {
            BridgeProjectorBlockEntity be = helper.getBlockEntity(pProj);
            if (be.getProjectedCount() < 15) {
                helper.fail("Expected 5-wide Hardlight Bridge to extend at least 15 tiles; got " + be.getProjectedCount());
                return;
            }
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 2, 3));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(4, 2, 3));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(6, 2, 3));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(3, 2, 3));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(7, 2, 3));
            // The bridge stops at the test structure's barrier wall, so a powered projector shows amber here.
            BridgeProjectorBlockEntity.Status shown = helper.getBlockState(pProj).getValue(BridgeProjectorBlock.STATUS);
            helper.assertTrue(shown == BridgeProjectorBlockEntity.Status.OBSTRUCTED,
                    "The powered projector blocked by the test wall should show amber, not " + shown);
            BlockState mid = helper.getBlockState(new BlockPos(5, 2, 4));
            BlockState edge = helper.getBlockState(new BlockPos(3, 2, 4));
            BlockState first = helper.getBlockState(new BlockPos(5, 2, 3));
            boolean joined = mid.getValue(HardlightTileBlock.NORTH) && mid.getValue(HardlightTileBlock.SOUTH)
                    && mid.getValue(HardlightTileBlock.EAST) && mid.getValue(HardlightTileBlock.WEST)
                    && edge.getValue(HardlightTileBlock.EAST) && !edge.getValue(HardlightTileBlock.WEST)
                    && !first.getValue(HardlightTileBlock.NORTH) && first.getValue(HardlightTileBlock.SOUTH);
            if (!joined) {
                helper.fail("Walkway cells did not join: " + mid + " / " + edge + " / " + first);
                return;
            }
            helper.assertTrue(AEItems.CAPACITY_CARD.is(be.getUpgrades().extractItem(1, 1, false)),
                    "The second Capacity Card should be removable");
        });

        helper.runAfterDelay(55, () -> {
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(4, 2, 3));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(6, 2, 3));
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(3, 2, 3));
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(7, 2, 3));
            helper.destroyBlock(pProj);
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 2, 3));
            helper.succeed();
        });
    }

    private static net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock clickBlock(
            GameTestHelper helper, net.minecraft.world.entity.player.Player player, BlockPos rel) {
        return clickBlock(helper, player, rel, Direction.UP);
    }

    private static net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock clickBlock(
            GameTestHelper helper, net.minecraft.world.entity.player.Player player, BlockPos rel, Direction face) {
        BlockPos abs = helper.absolutePos(rel);
        var event = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                player, net.minecraft.world.InteractionHand.MAIN_HAND, abs,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs), face, abs, false));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    @GameTest(template = "empty", timeoutTicks = 140)
    public static void bridgeWrenchRotatesAndDismantles(GameTestHelper helper) {
        BlockPos pPower = new BlockPos(5, 2, 1);
        BlockPos pProj = new BlockPos(5, 2, 2);
        helper.setBlock(pPower, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState()
                .setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, AEItems.CERTUS_QUARTZ_WRENCH.stack());
        net.minecraft.resources.ResourceLocation amber = AppliedHardlightMod.id("amber");

        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = helper.getBlockEntity(pProj);
            helper.assertTrue(be.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(),
                    "The Capacity Card should fit");
            be.setThemeId(amber);
        });

        helper.runAfterDelay(30, () -> {
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 2, 4));
            IGrid before = ((BridgeProjectorBlockEntity) helper.getBlockEntity(pProj)).getMainNode().getGrid();
            // As in AE2, each click turns it clockwise around the clicked face: top face south -> west, south face west -> up.
            var first = clickBlock(helper, player, pProj, Direction.UP);
            helper.assertTrue(first.isCanceled(), "A wrench click should be taken by the projector");
            helper.assertTrue(helper.getBlockState(pProj).getValue(BridgeProjectorBlock.FACING) == Direction.WEST,
                    "A wrench click on the top face should turn the projector from south to west");
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 2, 4));
            clickBlock(helper, player, pProj, Direction.SOUTH);
            helper.assertTrue(helper.getBlockState(pProj).getValue(BridgeProjectorBlock.FACING) == Direction.UP,
                    "A wrench click on the south face should turn it from west to up");
            BridgeProjectorBlockEntity be = helper.getBlockEntity(pProj);
            helper.assertTrue(AEItems.CAPACITY_CARD.is(be.getUpgrades().getStackInSlot(0)),
                    "The Capacity Card should stay in the projector after turning");
            helper.assertTrue(amber.equals(be.getThemeId()), "The theme should stay after turning");
            helper.assertTrue(be.getMainNode().getGrid() == before && before != null,
                    "The projector should stay on the same ME grid after turning");
            helper.assertTrue(be.getWallAxis() == Direction.Axis.Z,
                    "A west-facing bridge turned up should keep its width along north-south");
            helper.assertTrue(player.getMainHandItem().is(AEItems.CERTUS_QUARTZ_WRENCH.asItem()), "The wrench should stay in hand");
        });

        helper.runAfterDelay(70, () -> {
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 3, 2));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 5, 2));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 4, 1));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 4, 3));
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(4, 4, 2));
            // A click on the face it points out of turns the wall a quarter turn, like AE2's spin.
            clickBlock(helper, player, pProj, Direction.UP);
            BridgeProjectorBlockEntity spun = helper.getBlockEntity(pProj);
            helper.assertTrue(helper.getBlockState(pProj).getValue(BridgeProjectorBlock.FACING) == Direction.UP
                    && spun.getWallAxis() == Direction.Axis.X, "A click on the top face of an up projector should turn its wall to east-west");
            // North face: up -> west; then the top face three times: west -> north -> east -> south.
            clickBlock(helper, player, pProj, Direction.NORTH);
            helper.assertTrue(helper.getBlockState(pProj).getValue(BridgeProjectorBlock.FACING) == Direction.WEST,
                    "A click on the north face should turn it from up to west");
            for (int i = 0; i < 3; i++) clickBlock(helper, player, pProj, Direction.UP);
            helper.assertTrue(helper.getBlockState(pProj).getValue(BridgeProjectorBlock.FACING) == Direction.SOUTH,
                    "Three top-face clicks should turn it from west back to south");
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 3, 2));
        });

        helper.runAfterDelay(100, () -> {
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 2, 4));
            player.setShiftKeyDown(true);
            var sneak = clickBlock(helper, player, pProj);
            helper.assertTrue(sneak.isCanceled(), "A sneak wrench click should be taken by the projector");
            helper.assertBlockNotPresent(AHBlocks.BRIDGE_PROJECTOR.get(), pProj);
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 2, 3));
            helper.assertTrue(player.getInventory().countItem(AHBlocks.BRIDGE_PROJECTOR.get().asItem()) == 1,
                    "A sneak wrench click should give the projector back as an item");
            helper.assertTrue(player.getInventory().countItem(AEItems.CAPACITY_CARD.asItem()) == 1,
                    "The Capacity Card should go to the player's inventory with it, as AE2's wrench does");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void bridgeProjectsUpAndDown(GameTestHelper helper) {
        BlockPos pUp = new BlockPos(2, 2, 2);
        BlockPos pDown = new BlockPos(8, 6, 8);
        helper.setBlock(new BlockPos(1, 2, 2), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pUp, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.UP));
        helper.setBlock(new BlockPos(7, 6, 8), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pDown, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.DOWN));
        helper.setBlock(new BlockPos(8, 1, 8), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());

        // Placement: looking up at a ceiling hangs it to project down, looking down at a floor makes it project up.
        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        ItemStack item = new ItemStack(AHBlocks.BRIDGE_PROJECTOR.get());
        BlockPos abs = helper.absolutePos(new BlockPos(5, 4, 5));
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs), Direction.DOWN, abs, false);
        player.setYRot(0);
        player.setXRot(-80);
        BlockState ceiling = AHBlocks.BRIDGE_PROJECTOR.get().getStateForPlacement(
                new net.minecraft.world.item.context.BlockPlaceContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, item, hit));
        helper.assertTrue(ceiling.getValue(BridgeProjectorBlock.FACING) == Direction.DOWN, "Looking up should place it projecting down");
        player.setXRot(80);
        BlockState floor = AHBlocks.BRIDGE_PROJECTOR.get().getStateForPlacement(
                new net.minecraft.world.item.context.BlockPlaceContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, item, hit));
        helper.assertTrue(floor.getValue(BridgeProjectorBlock.FACING) == Direction.UP, "Looking down should place it projecting up");
        player.setXRot(10);
        BlockState level = AHBlocks.BRIDGE_PROJECTOR.get().getStateForPlacement(
                new net.minecraft.world.item.context.BlockPlaceContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, item, hit));
        helper.assertTrue(level.getValue(BridgeProjectorBlock.FACING) == Direction.NORTH,
                "Looking ahead (south) should place it projecting back north toward the player");

        helper.runAfterDelay(2, () -> {
            // The wall of an up or down bridge spreads across the placer's view.
            player.setYRot(90);
            AHBlocks.BRIDGE_PROJECTOR.get().setPlacedBy(helper.getLevel(), helper.absolutePos(pDown),
                    helper.getBlockState(pDown), player, item);
            BridgeProjectorBlockEntity down = helper.getBlockEntity(pDown);
            helper.assertTrue(down.getWallAxis() == Direction.Axis.Z, "A player looking west should get a north-south wall");
            helper.assertTrue(down.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(),
                    "The Capacity Card should fit");
        });

        helper.runAfterDelay(60, () -> {
            for (int y = 3; y <= 6; y++) helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(2, y, 2));
            for (int y = 2; y <= 5; y++) {
                helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(8, y, 8));
                helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(8, y, 7));
                helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(8, y, 9));
            }
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(7, 4, 8));
            helper.assertTrue(helper.getBlockState(pDown).getValue(BridgeProjectorBlock.STATUS) == BridgeProjectorBlockEntity.Status.OBSTRUCTED,
                    "The down bridge should stop on the stone and show amber");
            helper.assertTrue(((BridgeProjectorBlockEntity) helper.getBlockEntity(pUp)).getProjectedCount() >= 4,
                    "The up bridge should stand at least four tiles tall");

            // Up and down bridges are climbable walls; a level walkway is not.
            net.minecraft.world.level.Level lvl = helper.getLevel();
            BlockPos wall = helper.absolutePos(new BlockPos(2, 4, 2));
            helper.assertTrue(dev.oculifelis.appliedhardlight.block.HardlightClimb.isWallTile(lvl, wall), "An up bridge tile should be a wall");
            net.minecraft.world.phys.AABB beside = new net.minecraft.world.phys.AABB(
                    wall.getX() + 1.0, wall.getY(), wall.getZ() + 0.2, wall.getX() + 1.6, wall.getY() + 1.8, wall.getZ() + 0.8);
            helper.assertTrue(dev.oculifelis.appliedhardlight.block.HardlightClimb.touchingWall(lvl, beside),
                    "A player pressed against the up bridge should be able to climb it");
            net.minecraft.world.phys.AABB away = beside.move(1.0, 0, 0);
            helper.assertTrue(!dev.oculifelis.appliedhardlight.block.HardlightClimb.touchingWall(lvl, away),
                    "A player a block away should not climb");
            helper.setBlock(new BlockPos(10, 2, 2), AHBlocks.HARDLIGHT_TILE.get().defaultBlockState());
            helper.assertTrue(!dev.oculifelis.appliedhardlight.block.HardlightClimb.isWallTile(lvl, helper.absolutePos(new BlockPos(10, 2, 2))),
                    "A lone level walkway tile should not be a wall");

            helper.destroyBlock(pUp);
            helper.destroyBlock(pDown);
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(2, 3, 2));
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(8, 5, 8));
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void bridgeHoldsWhileGridBoots(GameTestHelper helper) {
        // Rules the projector follows each tick: hold the bridge while the ME grid boots, retract only for real outages.
        int max = BridgeProjectorBlockEntity.MAX_BOOT_HOLD_TICKS;
        helper.assertTrue(BridgeProjectorBlockEntity.decideAction(false, true, true, true, 0) == BridgeProjectorBlockEntity.TickAction.RETRACT,
                "Redstone off should retract");
        helper.assertTrue(BridgeProjectorBlockEntity.decideAction(true, false, false, false, 0) == BridgeProjectorBlockEntity.TickAction.HOLD,
                "A node that is not ready yet should hold the bridge");
        helper.assertTrue(BridgeProjectorBlockEntity.decideAction(true, true, false, false, 10) == BridgeProjectorBlockEntity.TickAction.HOLD,
                "A booting grid should hold the bridge");
        helper.assertTrue(BridgeProjectorBlockEntity.decideAction(true, true, false, false, max) == BridgeProjectorBlockEntity.TickAction.RETRACT,
                "A grid that never finishes booting should retract after the hold limit");
        helper.assertTrue(BridgeProjectorBlockEntity.decideAction(true, true, true, true, 0) == BridgeProjectorBlockEntity.TickAction.RUN,
                "A booted, online grid should run");
        helper.assertTrue(BridgeProjectorBlockEntity.decideAction(true, true, true, false, 0) == BridgeProjectorBlockEntity.TickAction.RETRACT,
                "A booted grid without power should retract");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void bridgeKeepsTilesWhenGridChanges(GameTestHelper helper) {
        BlockPos pPower = new BlockPos(5, 2, 1);
        BlockPos pProj = new BlockPos(5, 2, 2);
        helper.setBlock(pPower, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState()
                .setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        int[] lowest = {Integer.MAX_VALUE};
        int[] start = {0};

        helper.runAfterDelay(40, () -> {
            BridgeProjectorBlockEntity be = helper.getBlockEntity(pProj);
            start[0] = be.getProjectedCount();
            helper.assertTrue(start[0] > 0, "The bridge should be out before the grid changes");
            // Adding devices makes the ME grid boot again.
            helper.setBlock(new BlockPos(4, 2, 1), AEBlocks.ENERGY_CELL.block().defaultBlockState());
            helper.setBlock(new BlockPos(6, 2, 1), AEBlocks.ENERGY_CELL.block().defaultBlockState());
        });
        for (int t = 41; t <= 90; t++) {
            helper.runAfterDelay(t, () -> {
                BridgeProjectorBlockEntity be = helper.getBlockEntity(pProj);
                lowest[0] = Math.min(lowest[0], be.getProjectedCount());
            });
        }
        helper.runAfterDelay(95, () -> {
            helper.assertTrue(lowest[0] >= start[0],
                    "The bridge dropped from " + start[0] + " to " + lowest[0] + " tiles while the grid rebooted");
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 2, 3));
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void holoCoreShowcaseAndPedestalConfig(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        BlockPos pPed = new BlockPos(4, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pPed, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());

        HoloCoreBlockEntity core = helper.getBlockEntity(pCore);
        HoloPedestalBlockEntity ped = helper.getBlockEntity(pPed);
        core.setShowcaseStackDirect(new ItemStack(Items.NETHER_STAR));
        ped.setDisplayItemDirect(new ItemStack(Items.DIAMOND));

        if (!core.getShowcaseStack().is(Items.NETHER_STAR)) {
            helper.fail("Expected HoloCore showcase stack to hold Nether Star");
            return;
        }
        if (!ped.getDisplayItem().is(Items.DIAMOND)) {
            helper.fail("Expected HoloPedestal to display Diamond");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void holoPedestalBucketClicks(GameTestHelper helper) {
        BlockPos pPlain = new BlockPos(2, 2, 2);
        BlockPos pSneak = new BlockPos(4, 2, 2);
        BlockPos pOther = new BlockPos(6, 2, 2);
        helper.setBlock(pPlain, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        helper.setBlock(pSneak, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        helper.setBlock(pOther, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));

        // Plain right-click with a water bucket shows the fluid and keeps the bucket full.
        helper.useBlock(pPlain, player);
        HoloPedestalBlockEntity plain = helper.getBlockEntity(pPlain);
        helper.assertTrue(plain.getDisplayFluid() == net.minecraft.world.level.material.Fluids.WATER,
                "Plain bucket click should show the water fluid");
        helper.assertTrue(plain.getDisplayItem().isEmpty(), "Plain bucket click should not show an item");
        helper.assertTrue(player.getMainHandItem().is(Items.WATER_BUCKET), "Plain bucket click should not pour the bucket");

        // A plain click is left to the block, not taken by the sneak handler.
        BlockPos absOther = helper.absolutePos(pOther);
        var plainEvent = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                player, net.minecraft.world.InteractionHand.MAIN_HAND, absOther,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(absOther), Direction.UP, absOther, false));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(plainEvent);
        helper.assertTrue(!plainEvent.isCanceled(), "Plain bucket click should reach the block normally");

        // Sneak right-click: vanilla skips the block, so the pedestal handler shows the bucket item itself.
        player.setShiftKeyDown(true);
        BlockPos absSneak = helper.absolutePos(pSneak);
        var sneakEvent = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                player, net.minecraft.world.InteractionHand.MAIN_HAND, absSneak,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(absSneak), Direction.UP, absSneak, false));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(sneakEvent);
        HoloPedestalBlockEntity sneak = helper.getBlockEntity(pSneak);
        helper.assertTrue(sneakEvent.isCanceled(), "Sneak bucket click should be handled by the pedestal");
        helper.assertTrue(sneak.getDisplayItem().is(Items.WATER_BUCKET), "Sneak bucket click should show the bucket item");
        helper.assertTrue(sneak.getDisplayFluid() == net.minecraft.world.level.material.Fluids.EMPTY,
                "Sneak bucket click should not show a fluid");
        helper.assertTrue(player.getMainHandItem().is(Items.WATER_BUCKET), "Sneak bucket click should not pour the bucket");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void datapackThemesAndCraftOverridesLoaded(GameTestHelper helper) {
        HardlightTheme fluix = AHDataReload.getTheme(AppliedHardlightMod.id("fluix"));
        HardlightTheme certus = AHDataReload.getTheme(AppliedHardlightMod.id("certus"));
        if (fluix.glowColor() == certus.glowColor()) {
            helper.fail("Expected distinct Fluix and Certus hardlight themes");
            return;
        }
        CraftOverride star = AHDataReload.getCraftOverride(Items.NETHER_STAR);
        if (star.scale() <= 1.0f) {
            helper.fail("Expected datapack craft override for minecraft:nether_star with scale > 1.0");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void dataSyncPayloadCarriesThemesAndOverrides(GameTestHelper helper) {
        AHNetwork.DataSync sent = AHNetwork.DataSync.fromServer();
        ByteBuf buf = Unpooled.buffer();
        AHNetwork.DataSync.STREAM_CODEC.encode(buf, sent);
        AHNetwork.DataSync got = AHNetwork.DataSync.STREAM_CODEC.decode(buf);
        buf.release();
        if (!got.equals(sent)) {
            helper.fail("Data sync payload changed in transit: " + sent + " -> " + got);
            return;
        }
        if (got.themes().stream().noneMatch(t -> t.id().equals(AppliedHardlightMod.id("certus")))) {
            helper.fail("Data sync payload is missing the certus theme");
            return;
        }
        if (got.overrides().stream().noneMatch(o -> o.itemId().getPath().equals("nether_star") && o.scale() > 1.0f)) {
            helper.fail("Data sync payload is missing the nether_star craft override");
            return;
        }
        // Applying the same data, as a remote client does, must leave lookups unchanged.
        AHDataReload.applySynced(got.themes(), got.overrides());
        if (AHDataReload.getCraftOverride(Items.NETHER_STAR).scale() <= 1.0f
                || !AHDataReload.allThemes().equals(sent.themes())) {
            helper.fail("Applying the synced data changed theme or override lookups");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void allRecipesLoaded(GameTestHelper helper) {
        String[] expected = {
                "optic_linker", "prism_dye_card", "hardlight_emitter", "fluix_mirror",
                "holo_core", "holo_pedestal", "bridge_projector", "grid_holotable", "flux_conduit_lens"
        };
        var rm = helper.getLevel().getRecipeManager();
        for (String name : expected) {
            if (rm.byKey(AppliedHardlightMod.id(name)).isEmpty()) {
                helper.fail("Missing or broken recipe: appliedhardlight:" + name);
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void holoCoreCancelsOnlyShownJob(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        HoloCoreBlockEntity core = helper.getBlockEntity(pCore);

        StubCpu other = new StubCpu(Items.DIAMOND);
        StubCpu shown = new StubCpu(Items.NETHER_STAR);
        helper.assertFalse(core.cancelShownJob(), "Nothing is shown, so nothing may be cancelled");

        core.showJob(other, new ItemStack(Items.NETHER_STAR), 0.5f);
        helper.assertFalse(core.cancelShownJob(), "A CPU running a different output must not be cancelled");
        helper.assertFalse(other.cancelled, "Mismatched CPU was cancelled");

        core.showJob(shown, new ItemStack(Items.NETHER_STAR), 0.5f);
        helper.assertTrue(core.cancelShownJob(), "Shown job should be cancelled");
        helper.assertTrue(shown.cancelled, "Shown CPU was not cancelled");
        helper.assertFalse(other.cancelled, "Another busy CPU was cancelled");
        helper.assertTrue(core.getActiveOutput().isEmpty(), "Display should clear after cancelling");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void holoCoreAccelerationCardsAndBoost(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        HoloCoreBlockEntity core = helper.getBlockEntity(pCore);
        helper.assertTrue(core.getUpgrades().size() == HoloCoreBlockEntity.ACCELERATION_SLOTS, "The core should have 4 card slots");
        ItemStack rest = core.getUpgrades().addItems(AEItems.SPEED_CARD.stack(5));
        helper.assertTrue(rest.getCount() == 1, "The core should take exactly 4 Acceleration Cards, left " + rest.getCount());
        helper.assertTrue(core.getAccelerationCards() == 4, "Installed card count should be 4");
        helper.assertTrue(core.getUpgrades().addItems(AEItems.CAPACITY_CARD.stack()).getCount() == 1,
                "The core should refuse Capacity Cards");
        double mult = dev.oculifelis.appliedhardlight.config.AHConfig.CRADLE_SPEED_MULTIPLIER.get();
        helper.assertTrue(Math.abs(mult - 1.25) < 1e-9, "Default Holo-Core boost should be 1.25x, got " + mult);
        for (int c = 0; c <= 4; c++) {
            double expected = HoloCoreBlockEntity.ASSEMBLER_SPEED[c] * 1.25;
            helper.assertTrue(Math.abs(HoloCoreBlockEntity.craftSpeed(c) - expected) < 1e-9,
                    "Speed with " + c + " cards should be " + expected + ", got " + HoloCoreBlockEntity.craftSpeed(c));
        }
        helper.assertTrue(appeng.api.implementations.blockentities.ICraftingMachine.of(helper.getLevel(), helper.absolutePos(pCore), Direction.NORTH) != null,
                "The core should expose a crafting machine to Pattern Providers");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void bridgeRefillsCellsThatWereBlocked(GameTestHelper helper) {
        BlockPos pPower = new BlockPos(5, 2, 1);
        BlockPos pProj = new BlockPos(5, 2, 2);
        BlockPos pBlocked = new BlockPos(4, 2, 4);
        helper.setBlock(pPower, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pBlocked, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState()
                .setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));

        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = helper.getBlockEntity(pProj);
            helper.assertTrue(be.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(),
                    "The Capacity Card should fit");
        });

        helper.runAfterDelay(35, () -> {
            helper.assertBlockPresent(net.minecraft.world.level.block.Blocks.STONE, pBlocked);
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(6, 2, 4));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(4, 2, 5));
            helper.setBlock(pBlocked, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        });

        helper.runAfterDelay(70, () -> {
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), pBlocked);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void holoCoreReturnsOutputOnlyToPushFace(GameTestHelper helper) {
        BlockPos pCell = new BlockPos(1, 2, 2);
        BlockPos pCore = new BlockPos(2, 2, 2);
        BlockPos pSide = new BlockPos(3, 2, 2);
        BlockPos pBack = new BlockPos(2, 2, 3);
        helper.setBlock(pCell, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pSide, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());

        helper.runAfterDelay(20, () -> {
            HoloCoreBlockEntity core = ((HoloCoreBlockEntity) helper.getBlockEntity(pCore));
            core.getUpgrades().addItems(AEItems.SPEED_CARD.stack(4));
            appeng.api.crafting.IPatternDetails details = HardlightTestCompat.oakPlanksPattern(helper.getLevel());
            helper.assertTrue(details != null, "Oak planks pattern should decode");
            appeng.api.stacks.KeyCounter[] table = new appeng.api.stacks.KeyCounter[details.getInputs().length];
            for (int i = 0; i < table.length; i++) {
                table[i] = new appeng.api.stacks.KeyCounter();
                var input = details.getInputs()[i];
                table[i].add(input.getPossibleInputs()[0].what(), input.getMultiplier());
            }
            // The pattern came from the south face, where nothing can take the result yet.
            helper.assertTrue(core.pushPattern(details, table, Direction.SOUTH), "The core should take the pushed pattern");
        });

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(countPlanks((net.minecraft.world.level.block.entity.ChestBlockEntity) helper.getBlockEntity(pSide)) == 0, "The side chest should get nothing");
            helper.assertTrue(((HoloCoreBlockEntity) helper.getBlockEntity(pCore)).isCrafting(), "The core should hold the result for the push face");
            helper.setBlock(pBack, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        });

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(countPlanks((net.minecraft.world.level.block.entity.ChestBlockEntity) helper.getBlockEntity(pBack)) == 4, "The push face chest should get the 4 planks");
            helper.assertFalse(((HoloCoreBlockEntity) helper.getBlockEntity(pCore)).isCrafting(), "The core should be idle once the result is delivered");
            helper.succeed();
        });
    }

    private static int countPlanks(net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
        int planks = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (chest.getItem(i).is(Items.OAK_PLANKS)) planks += chest.getItem(i).getCount();
        }
        return planks;
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void holoCoreCraftsPushedPattern(GameTestHelper helper) {
        BlockPos pCell = new BlockPos(1, 2, 2);
        BlockPos pCore = new BlockPos(2, 2, 2);
        BlockPos pChest = new BlockPos(3, 2, 2);
        helper.setBlock(pCell, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pChest, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());

        helper.runAfterDelay(20, () -> {
            HoloCoreBlockEntity core = helper.getBlockEntity(pCore);
            core.getUpgrades().addItems(AEItems.SPEED_CARD.stack(4));
            appeng.api.crafting.IPatternDetails details = HardlightTestCompat.oakPlanksPattern(helper.getLevel());
            helper.assertTrue(details != null, "Oak planks pattern should decode");
            helper.assertTrue(core.acceptsPlans(), "An online idle core should accept a pattern");
            appeng.api.stacks.KeyCounter[] table = new appeng.api.stacks.KeyCounter[details.getInputs().length];
            for (int i = 0; i < table.length; i++) {
                table[i] = new appeng.api.stacks.KeyCounter();
                var input = details.getInputs()[i];
                table[i].add(input.getPossibleInputs()[0].what(), input.getMultiplier());
            }
            helper.assertTrue(core.pushPattern(details, table, Direction.EAST), "The core should take the pushed pattern");
            helper.assertFalse(core.acceptsPlans(), "A busy core should refuse a second pattern");
        });

        helper.runAfterDelay(40, () -> {
            HoloCoreBlockEntity core = helper.getBlockEntity(pCore);
            var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) helper.getBlockEntity(pChest);
            int planks = 0;
            for (int i = 0; i < chest.getContainerSize(); i++) {
                if (chest.getItem(i).is(Items.OAK_PLANKS)) planks += chest.getItem(i).getCount();
            }
            helper.assertTrue(planks == 4, "Expected 4 oak planks pushed into the chest, got " + planks);
            helper.assertFalse(core.isCrafting(), "The core should be idle after the craft");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void opticLinkerSyncsThemesAndLinksBeams(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(1, 2, 1);
        BlockPos pProj = new BlockPos(3, 2, 1);
        BlockPos pEmit = new BlockPos(1, 2, 4);
        BlockPos pMirror = new BlockPos(5, 2, 4);
        BlockPos pStone = new BlockPos(6, 2, 6);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState());
        helper.setBlock(pEmit, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.setBlock(pMirror, AHBlocks.FLUIX_MIRROR.get().defaultBlockState());
        helper.setBlock(pStone, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var level = helper.getLevel();
        var theme = AppliedHardlightMod.id("linker_test_theme");
        HoloCoreBlockEntity core = helper.getBlockEntity(pCore);
        BridgeProjectorBlockEntity proj = helper.getBlockEntity(pProj);
        HardlightEmitterBlockEntity emit = helper.getBlockEntity(pEmit);
        FluixMirrorBlockEntity mirror = helper.getBlockEntity(pMirror);
        core.setThemeId(theme);

        var r1 = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.applyLink(level, helper.absolutePos(pCore), helper.absolutePos(pProj));
        helper.assertTrue(r1 == dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkResult.THEME_SYNCED, "Core to Projector should sync the theme, got " + r1);
        helper.assertTrue(theme.equals(proj.getThemeId()), "Projector should take the core theme");

        var r2 = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.applyLink(level, helper.absolutePos(pProj), helper.absolutePos(pMirror));
        helper.assertTrue(r2 == dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkResult.THEME_SYNCED, "Projector to Mirror should sync the theme, got " + r2);
        helper.assertTrue(theme.equals(mirror.getThemeId()), "Mirror should take the projector theme");

        var r3 = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.applyLink(level, helper.absolutePos(pEmit), helper.absolutePos(pMirror));
        helper.assertTrue(r3 == dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkResult.LINKED, "Emitter to Mirror should link a beam, got " + r3);
        helper.assertTrue(helper.absolutePos(pMirror).equals(emit.getNextHopPos()), "Emitter next hop should be the mirror");

        var r4 = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.applyLink(level, helper.absolutePos(pEmit), helper.absolutePos(pCore));
        helper.assertTrue(r4 == dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkResult.THEME_SYNCED, "Emitter to Core should sync the theme, got " + r4);
        helper.assertTrue(HardlightTheme.DEFAULT_ID.equals(core.getThemeId()), "Core should take the emitter theme");

        var r5 = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.applyLink(level, helper.absolutePos(pCore), helper.absolutePos(pStone));
        helper.assertTrue(r5 == dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkResult.NO_TARGET, "Core to stone should do nothing, got " + r5);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void opticLinkerPreviewMatchesClickRules(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(1, 2, 1);
        BlockPos pEmit = new BlockPos(1, 2, 4);
        BlockPos pWall = new BlockPos(3, 2, 4);
        BlockPos pMirror = new BlockPos(5, 2, 4);
        BlockPos pStone = new BlockPos(6, 2, 6);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pEmit, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.setBlock(pMirror, AHBlocks.FLUIX_MIRROR.get().defaultBlockState());
        helper.setBlock(pStone, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var level = helper.getLevel();
        BlockPos emit = helper.absolutePos(pEmit);
        BlockPos mirror = helper.absolutePos(pMirror);
        BlockPos wall = helper.absolutePos(pWall);
        BlockPos core = helper.absolutePos(pCore);
        BlockPos stone = helper.absolutePos(pStone);
        int range = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.maxBeamRange();
        BlockPos far = emit.above(range + 2);
        // A mirror out of range, so the range rule is what refuses it.
        level.setBlock(far, AHBlocks.FLUIX_MIRROR.get().defaultBlockState(), 3);

        helper.assertTrue(Math.abs(dev.oculifelis.appliedhardlight.item.OpticLinkerItem.linkDistance(emit, mirror) - 4.0) < 1.0e-6, "Emitter to Mirror distance should read 4");

        BlockPos[][] pairs = {
                {emit, mirror}, {emit, far}, {emit, core}, {core, stone}, {emit, emit}, {stone, core}, {emit, stone}
        };
        dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck[] expected = {
                dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck.BEAM_CLEAR,
                dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck.TOO_FAR,
                dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck.THEME,
                dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck.NO_TARGET,
                dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck.SAME_BLOCK,
                dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck.NO_SOURCE,
                dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck.NO_TARGET
        };
        for (int i = 0; i < pairs.length; i++) {
            var check = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.checkLink(level, pairs[i][0], pairs[i][1]);
            helper.assertTrue(check == expected[i], "Preview check " + i + " should be " + expected[i] + ", got " + check);
            var result = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.applyLink(level, pairs[i][0], pairs[i][1]);
            boolean clickAccepted = result == dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkResult.LINKED
                    || result == dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkResult.THEME_SYNCED;
            helper.assertTrue(check.accepted == clickAccepted, "Preview " + check + " and click " + result + " should agree");
        }
        level.removeBlock(far, false);

        helper.setBlock(pWall, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var blocked = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.checkLink(level, emit, mirror);
        helper.assertTrue(blocked == dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck.BEAM_BLOCKED, "A wall between should read blocked, got " + blocked);
        helper.assertTrue(wall.equals(HardlightEmitterBlockEntity.firstBlocker(level, emit, mirror)), "The blocker should be the wall");
        helper.assertTrue(!HardlightEmitterBlockEntity.hasClearLineOfSight(level, emit, mirror), "Beam line of sight should agree with the preview");
        var linked = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.applyLink(level, emit, mirror);
        helper.assertTrue(linked == dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkResult.LINKED, "A blocked link is still stored, got " + linked);

        helper.setBlock(pWall, net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState());
        var glass = dev.oculifelis.appliedhardlight.item.OpticLinkerItem.checkLink(level, emit, mirror);
        boolean glassPasses = level.getBlockState(wall).is(dev.oculifelis.appliedhardlight.registry.AHTags.BEAM_PASSABLE);
        helper.assertTrue(glass == (glassPasses ? dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck.BEAM_CLEAR
                : dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck.BEAM_BLOCKED), "Glass should follow the beam_passable tag, got " + glass);
        helper.succeed();
    }

    static final class StubCpu implements ICraftingCPU {
        private final appeng.api.stacks.AEKey output;
        boolean cancelled;

        StubCpu(net.minecraft.world.item.Item output) { this.output = AEItemKey.of(output); }
        StubCpu(appeng.api.stacks.AEKey output) { this.output = output; }

        @Override public boolean isBusy() { return !cancelled; }
        @Override public CraftingJobStatus getJobStatus() {
            return cancelled ? null : new CraftingJobStatus(new GenericStack(output, 1), 4, 2, 0);
        }
        @Override public void cancelJob() { cancelled = true; }
        @Override public long getAvailableStorage() { return 1024; }
        @Override public int getCoProcessors() { return 0; }
        @Override public Component getName() { return Component.literal("stub"); }
        @Override public CpuSelectionMode getSelectionMode() { return CpuSelectionMode.ANY; }
    }
}

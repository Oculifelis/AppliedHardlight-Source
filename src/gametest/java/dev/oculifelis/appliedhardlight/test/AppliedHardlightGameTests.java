package dev.oculifelis.appliedhardlight.test;

import appeng.api.config.CpuSelectionMode;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.CraftingJobStatus;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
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
import dev.oculifelis.appliedhardlight.item.OpticLinkerItem;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import dev.oculifelis.appliedhardlight.network.AHNetwork;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import dev.oculifelis.appliedhardlight.registry.AHItems;
import net.minecraft.network.FriendlyByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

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
            HardlightEmitterBlockEntity a = (HardlightEmitterBlockEntity) helper.getBlockEntity(pEmitA);
            FluixMirrorBlockEntity m = (FluixMirrorBlockEntity) helper.getBlockEntity(pMirror);
            m.setNextTargetPos(helper.absolutePos(pEmitB));
            a.setNextHopPos(helper.absolutePos(pMirror));
        });

        helper.runAfterDelay(55, () -> {
            HardlightEmitterBlockEntity a = (HardlightEmitterBlockEntity) helper.getBlockEntity(pEmitA);
            GridHolotableBlockEntity table = (GridHolotableBlockEntity) helper.getBlockEntity(pTable);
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
            helper.assertTrue(AEItems.CAPACITY_CARD.isSameAs(a.getUpgrades().extractItem(0, 1, false)),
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

    /** The Holotable keeps its list of nearby nodes until a node joins or leaves the grid, then lists the change. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void holotableSnapshotFollowsGridChanges(GameTestHelper helper) {
        BlockPos pCell = new BlockPos(2, 2, 2);
        BlockPos pTable = new BlockPos(3, 2, 2);
        BlockPos pIface = new BlockPos(4, 2, 2);
        helper.setBlock(pCell, appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pTable, AHBlocks.GRID_HOLOTABLE.get().defaultBlockState());
        int[] before = new int[2];
        long[] gen = new long[1];
        helper.runAfterDelay(20, () -> {
            GridHolotableBlockEntity table = (GridHolotableBlockEntity) helper.getBlockEntity(pTable);
            appeng.api.networking.IGrid grid = table.getMainNode().getGrid();
            helper.assertTrue(grid != null && table.getMainNode().isOnline(), "The Holotable should be online on the energy cell");
            var topology = dev.oculifelis.appliedhardlight.grid.HardlightTopology.of(grid);
            helper.assertTrue(topology != null, "Every grid should carry the Hardlight topology service");
            table.rescanGrid();
            before[0] = table.getPackedNodes().length / 4;
            gen[0] = topology.generation();
            table.rescanGrid();
            helper.assertTrue(table.getPackedNodes().length / 4 == before[0] && topology.generation() == gen[0],
                    "A second scan with no grid change should list the same nodes");
            helper.setBlock(pIface, appeng.core.definitions.AEBlocks.INTERFACE.block().defaultBlockState());
        });
        helper.runAfterDelay(40, () -> {
            GridHolotableBlockEntity table = (GridHolotableBlockEntity) helper.getBlockEntity(pTable);
            var topology = dev.oculifelis.appliedhardlight.grid.HardlightTopology.of(table.getMainNode().getGrid());
            helper.assertTrue(topology != null && topology.generation() != gen[0], "A node joining should change the topology count");
            table.rescanGrid();
            helper.assertTrue(table.getPackedNodes().length / 4 == before[0] + 1,
                    "The new interface should show on the Holotable; before " + before[0] + ", now " + table.getPackedNodes().length / 4);
            helper.setBlock(pIface, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        });
        helper.runAfterDelay(60, () -> {
            GridHolotableBlockEntity table = (GridHolotableBlockEntity) helper.getBlockEntity(pTable);
            table.rescanGrid();
            helper.assertTrue(table.getPackedNodes().length / 4 == before[0], "The removed interface should leave the Holotable");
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
        helper.setBlock(new BlockPos(5, 2, 11), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());

        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = (BridgeProjectorBlockEntity) helper.getBlockEntity(pProj);
            helper.assertTrue(be.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(),
                    "The first Capacity Card should fit");
            helper.assertTrue(be.getUpgrades().insertItem(1, AEItems.CAPACITY_CARD.stack(), false).isEmpty(),
                    "The second Capacity Card should fit");
        });

        helper.runAfterDelay(35, () -> {
            BridgeProjectorBlockEntity be = (BridgeProjectorBlockEntity) helper.getBlockEntity(pProj);
            if (be.getProjectedCount() < 15) {
                helper.fail("Expected 5-wide Hardlight Bridge to extend at least 15 tiles; got " + be.getProjectedCount());
                return;
            }
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 2, 3));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(4, 2, 3));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(6, 2, 3));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(3, 2, 3));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(7, 2, 3));
            // The bridge stops at the stone, so a powered projector shows amber here.
            BridgeProjectorBlockEntity.Status shown = helper.getBlockState(pProj).getValue(BridgeProjectorBlock.STATUS);
            helper.assertTrue(shown == BridgeProjectorBlockEntity.Status.OBSTRUCTED,
                    "The powered projector blocked by the stone should show amber, not " + shown);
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
            helper.assertTrue(AEItems.CAPACITY_CARD.isSameAs(be.getUpgrades().extractItem(1, 1, false)),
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

    private static net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock clickBlock(
            GameTestHelper helper, net.minecraft.world.entity.player.Player player, BlockPos rel) {
        return clickBlock(helper, player, rel, Direction.UP);
    }

    private static net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock clickBlock(
            GameTestHelper helper, net.minecraft.world.entity.player.Player player, BlockPos rel, Direction face) {
        BlockPos abs = helper.absolutePos(rel);
        var event = new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                player, net.minecraft.world.InteractionHand.MAIN_HAND, abs,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs), face, abs, false));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    @GameTest(template = "empty", timeoutTicks = 140)
    public static void bridgeWrenchRotatesAndDismantles(GameTestHelper helper) {
        BlockPos pPower = new BlockPos(5, 2, 1);
        BlockPos pProj = new BlockPos(5, 2, 2);
        helper.setBlock(pPower, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState()
                .setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        net.minecraft.world.entity.player.Player player = HardlightTestCompat.mockPlayer(helper);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, AEItems.CERTUS_QUARTZ_WRENCH.stack());
        ResourceLocation orange = AppliedHardlightMod.id("orange");

        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = (BridgeProjectorBlockEntity) helper.getBlockEntity(pProj);
            helper.assertTrue(be.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(),
                    "The Capacity Card should fit");
            be.setThemeId(orange);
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
            BridgeProjectorBlockEntity be = (BridgeProjectorBlockEntity) helper.getBlockEntity(pProj);
            helper.assertTrue(AEItems.CAPACITY_CARD.isSameAs(be.getUpgrades().getStackInSlot(0)),
                    "The Capacity Card should stay in the projector after turning");
            helper.assertTrue(orange.equals(be.getThemeId()), "The theme should stay after turning");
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
            BridgeProjectorBlockEntity spun = (BridgeProjectorBlockEntity) helper.getBlockEntity(pProj);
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
        net.minecraft.world.entity.player.Player player = HardlightTestCompat.mockPlayer(helper);
        ItemStack item = new ItemStack(AHBlocks.BRIDGE_PROJECTOR.get());
        BlockPos abs = helper.absolutePos(new BlockPos(5, 4, 5));
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs), Direction.DOWN, abs, false);
        player.setYRot(0);
        player.setYHeadRot(0); // Placement reads the head, and a new player's head starts at a random angle.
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
            BridgeProjectorBlockEntity down = (BridgeProjectorBlockEntity) helper.getBlockEntity(pDown);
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
            BridgeProjectorBlockEntity be = (BridgeProjectorBlockEntity) helper.getBlockEntity(pProj);
            start[0] = be.getProjectedCount();
            helper.assertTrue(start[0] > 0, "The bridge should be out before the grid changes");
            // Adding devices makes the ME grid boot again.
            helper.setBlock(new BlockPos(4, 2, 1), AEBlocks.ENERGY_CELL.block().defaultBlockState());
            helper.setBlock(new BlockPos(6, 2, 1), AEBlocks.ENERGY_CELL.block().defaultBlockState());
        });
        for (int t = 41; t <= 90; t++) {
            helper.runAfterDelay(t, () -> {
                BridgeProjectorBlockEntity be = (BridgeProjectorBlockEntity) helper.getBlockEntity(pProj);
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

        HoloCoreBlockEntity core = (HoloCoreBlockEntity) helper.getBlockEntity(pCore);
        HoloPedestalBlockEntity ped = (HoloPedestalBlockEntity) helper.getBlockEntity(pPed);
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
        net.minecraft.world.entity.player.Player player = HardlightTestCompat.mockPlayer(helper);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));

        // Plain right-click with a water bucket shows the fluid and keeps the bucket full.
        helper.useBlock(pPlain, player);
        HoloPedestalBlockEntity plain = (HoloPedestalBlockEntity) helper.getBlockEntity(pPlain);
        helper.assertTrue(plain.getDisplayFluid() == net.minecraft.world.level.material.Fluids.WATER,
                "Plain bucket click should show the water fluid");
        helper.assertTrue(plain.getDisplayItem().isEmpty(), "Plain bucket click should not show an item");
        helper.assertTrue(player.getMainHandItem().is(Items.WATER_BUCKET), "Plain bucket click should not pour the bucket");

        // A plain click is left to the block, not taken by the sneak handler.
        BlockPos absOther = helper.absolutePos(pOther);
        var plainEvent = new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                player, net.minecraft.world.InteractionHand.MAIN_HAND, absOther,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(absOther), Direction.UP, absOther, false));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(plainEvent);
        helper.assertTrue(!plainEvent.isCanceled(), "Plain bucket click should reach the block normally");

        // The window's slot works like an AE2 config slot: a left-click shows the bucket item itself, the emptying
        // action shows its fluid, and an empty-handed click clears it.
        net.minecraft.server.level.ServerPlayer sp = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(helper.getLevel());
        HoloPedestalBlockEntity sneak = (HoloPedestalBlockEntity) helper.getBlockEntity(pSneak);
        var menu = new dev.oculifelis.appliedhardlight.menu.HoloPedestalMenu(
                dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu.HOLO_PEDESTAL.get(), 1, sp.getInventory(), sneak);
        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        menu.doAction(sp, appeng.helpers.InventoryAction.PICKUP_OR_SET_DOWN, 0, 0);
        helper.assertTrue(sneak.getDisplayItem().is(Items.WATER_BUCKET), "A left-click on the slot should show the bucket item");
        menu.doAction(sp, appeng.helpers.InventoryAction.EMPTY_ITEM, 0, 0);
        helper.assertTrue(sneak.getDisplayFluid() == net.minecraft.world.level.material.Fluids.WATER, "The emptying action should show the water");
        helper.assertTrue(menu.getCarried().is(Items.WATER_BUCKET), "The window should never pour the bucket");
        menu.setCarried(ItemStack.EMPTY);
        menu.doAction(sp, appeng.helpers.InventoryAction.PICKUP_OR_SET_DOWN, 0, 0);
        helper.assertTrue(sneak.getConfiguredKey() == null, "An empty-handed click should clear the slot");
        // A sneak bucket click is no longer taken by a hidden handler.
        player.setShiftKeyDown(true);
        BlockPos absSneak = helper.absolutePos(pSneak);
        var sneakEvent = new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                player, net.minecraft.world.InteractionHand.MAIN_HAND, absSneak,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(absSneak), Direction.UP, absSneak, false));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(sneakEvent);
        helper.assertTrue(!sneakEvent.isCanceled(), "A sneak bucket click should be left to vanilla");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void savedThemeColors(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos source = new BlockPos(2, 2, 2);
        BlockPos target = new BlockPos(5, 2, 2);
        helper.setBlock(source, AHBlocks.FLUIX_MIRROR.get().defaultBlockState());
        helper.setBlock(target, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState());
        FluixMirrorBlockEntity mirror = (FluixMirrorBlockEntity) helper.getBlockEntity(source);
        BridgeProjectorBlockEntity projector = (BridgeProjectorBlockEntity) helper.getBlockEntity(target);
        var saved = projector.saveWithoutMetadata();
        var origin = GlobalPos.of(level.dimension(), mirror.getBlockPos());

        for (var pair : java.util.Map.of("certus", "light_blue", "emerald", "green", "amber", "orange",
                "crimson", "red", "pearl", "white").entrySet()) {
            ResourceLocation old = AppliedHardlightMod.id(pair.getKey());
            ResourceLocation expected = AppliedHardlightMod.id(pair.getValue());
            helper.assertTrue(!AHDataReload.getAllThemeIds().contains(old), "Unexpected built-in theme " + old);

            saved.putString("ThemeId", old.toString());
            var copy = new BridgeProjectorBlockEntity(projector.getBlockPos(), projector.getBlockState());
            copy.load(saved);
            helper.assertTrue(expected.equals(copy.getThemeId()), "Projector did not migrate " + old);
            var tag = mirror.saveWithoutMetadata();
            tag.putString("ThemeId", old.toString());
            tag.putString("LitThemeId", old.toString());
            mirror.load(tag);
            helper.assertTrue(expected.equals(mirror.getThemeId())
                    && expected.toString().equals(mirror.saveWithoutMetadata().getString("LitThemeId")),
                    "Mirror or beam did not migrate " + old);

            // The linker saves the binding and takes its color from the source block.
            var linker = new ItemStack(AHItems.OPTIC_LINKER.get());
            AHDataComponents.BOUND_ORIGIN.set(linker, origin);
            AHDataComponents.THEME_ID.set(linker, old);
            var loadedLinker = reload(linker);
            var bound = AHDataComponents.BOUND_ORIGIN.get(loadedLinker);
            helper.assertTrue(expected.toString().equals(loadedLinker.getTag().getString("appliedhardlight:theme_id")),
                    "Linker tag lost " + old);
            helper.assertTrue(origin.equals(bound) && OpticLinkerItem.applyLink(level, bound.pos(), projector.getBlockPos())
                    == OpticLinkerItem.LinkResult.THEME_SYNCED && expected.equals(projector.getThemeId()), "Linker lost " + old);

            var prism = new ItemStack(AHItems.PRISM_DYE_CARD.get());
            PrismDyeCardItem.setThemeId(prism, old);
            var painted = new ItemStack(AHItems.PRISM_DYE_CARD.get());
            PrismDyeCardItem.setThemeId(painted, expected);
            var expectedKey = AEItemKey.of(painted);
            var oldKey = AEItemKey.of(prism);
            helper.assertTrue(expectedKey.equals(AEItemKey.of(reload(prism))), "Prism tag did not migrate " + old);
            var coded = ItemStack.CODEC.parse(NbtOps.INSTANCE, prism.save(new CompoundTag())).result().orElseThrow();
            helper.assertTrue(expectedKey.equals(AEItemKey.of(coded)), "Stack codec did not migrate " + old);
            helper.assertTrue(expectedKey.equals(AEItemKey.fromTag(oldKey.toTag()))
                    && expectedKey.equals(AEKey.fromTagGeneric(oldKey.toTagGeneric())), "Item key did not migrate " + old);
            var wrapped = reload(GenericStack.wrapInItemStack(oldKey, 4));
            helper.assertTrue(AEItemKey.of(GenericStack.wrapInItemStack(expectedKey, 4)).matches(wrapped),
                    "Wrapped card lost its theme or amount " + old);

            var memory = AEItems.MEMORY_CARD.stack();
            var data = new CompoundTag();
            AHDataComponents.EXPORTED_THEME.set(data, old);
            var card = AEItems.MEMORY_CARD.asItem();
            card.setMemoryCardContents(memory, projector.getBlockState().getBlock().getDescriptionId(), data);
            var settings = card.getData(reload(memory));
            helper.assertTrue(expected.toString().equals(settings.getString("appliedhardlight:exported_theme")),
                    "Memory Card did not migrate " + old);
            projector.setThemeId(HardlightTheme.DEFAULT_ID);
            projector.importSettings(data, null);
            helper.assertTrue(expected.equals(projector.getThemeId()), "Pasted settings lost " + old);

            var encoded = processingPattern(oldKey, AEItemKey.of(memory));
            AHDataComponents.EXPORTED_THEME.set(data, expected);
            card.setMemoryCardContents(memory, projector.getBlockState().getBlock().getDescriptionId(), data);
            var updated = AEItemKey.of(processingPattern(expectedKey, AEItemKey.of(memory)));
            var savedPattern = AEItemKey.of(encoded).toTag();
            helper.assertTrue(updated.equals(AEItemKey.of(reload(encoded)))
                    && updated.equals(AEItemKey.fromTag(savedPattern)), "Encoded input or output lost " + old);
            helper.assertTrue(savedPattern.equals(AEItemKey.of(encoded).toTag()), "Changed the source pattern tag");

            var custom = new ResourceLocation("example", pair.getKey());
            PrismDyeCardItem.setThemeId(prism, custom);
            helper.assertTrue(custom.equals(PrismDyeCardItem.getThemeId(reload(prism))), "Changed a pack color " + custom);
        }
        helper.succeed();
    }

    private static ItemStack reload(ItemStack stack) {
        return ItemStack.of(stack.save(new CompoundTag()));
    }

    private static ItemStack processingPattern(AEItemKey in, AEItemKey out) {
        return PatternDetailsHelper.encodeProcessingPattern(
                new GenericStack[]{new GenericStack(in, 2)}, new GenericStack[]{new GenericStack(out, 1)});
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void savedThemeCellCounts(GameTestHelper helper) {
        var prism = new ItemStack(AHItems.PRISM_DYE_CARD.get());
        PrismDyeCardItem.setThemeId(prism, AppliedHardlightMod.id("orange"));
        var orange = AEItemKey.of(prism);
        PrismDyeCardItem.setThemeId(prism, AppliedHardlightMod.id("amber"));
        var keys = new ListTag();
        keys.add(orange.toTagGeneric());
        keys.add(AEItemKey.of(prism).toTagGeneric());
        keys.add(AEItemKey.of(Items.STONE).toTagGeneric());
        var cell = AEItems.ITEM_CELL_1K.stack();
        var tag = cell.getOrCreateTag();
        tag.put("keys", keys);
        tag.putLongArray("amts", new long[]{2, 3, 7});
        tag.putLong("ic", 12);
        var inventory = appeng.me.cells.BasicCellInventory.createInventory(reload(cell), null);
        var stored = inventory.getAvailableStacks();
        helper.assertTrue(stored.get(orange) == 5 && stored.get(AEItemKey.of(Items.STONE)) == 7,
                "The cell should keep both stacks of cards and the stone");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void datapackThemesAndCraftOverridesLoaded(GameTestHelper helper) {
        HardlightTheme fluix = AHDataReload.getTheme(AppliedHardlightMod.id("fluix"));
        HardlightTheme lightBlue = AHDataReload.getTheme(AppliedHardlightMod.id("light_blue"));
        if (fluix.glowColor() == lightBlue.glowColor()) {
            helper.fail("Expected distinct Fluix and light blue hardlight themes");
            return;
        }
        for (appeng.api.util.AEColor color : appeng.api.util.AEColor.values()) {
            var id = AppliedHardlightMod.id(color.registryPrefix);
            helper.assertTrue(AHDataReload.getAllThemeIds().contains(id), "The color table should hold " + id);
        }
        HardlightTheme red = AHDataReload.getTheme(AppliedHardlightMod.id("red"));
        helper.assertTrue(red.darkColor() != red.glowColor(), "The color table should give red a dark shade of its own");
        CraftOverride star = AHDataReload.getCraftOverride(Items.NETHER_STAR);
        helper.assertTrue(AppliedHardlightMod.id("orange").equals(star.themeId()), "The nether star should use orange");
        if (star.scale() <= 1.0f) {
            helper.fail("Expected datapack craft override for minecraft:nether_star with scale > 1.0");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void dataSyncPayloadCarriesThemesAndOverrides(GameTestHelper helper) {
        AHNetwork.DataSync sent = AHNetwork.DataSync.fromServer();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        sent.write(buf);
        AHNetwork.DataSync got = AHNetwork.DataSync.read(buf);
        buf.release();
        if (!got.equals(sent)) {
            helper.fail("Data sync payload changed in transit: " + sent + " -> " + got);
            return;
        }
        if (got.themes().stream().noneMatch(t -> t.id().equals(AppliedHardlightMod.id("light_blue")))) {
            helper.fail("Data sync payload is missing the light blue theme");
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

    /** The Holo-Core window: the showcase slot sets the idle print and the cancel button cancels the shown job. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void holoCoreWindowShowcaseAndCancel(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        HoloCoreBlockEntity core = (HoloCoreBlockEntity) helper.getBlockEntity(pCore);
        net.minecraft.server.level.ServerPlayer sp = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(helper.getLevel());
        var menu = new dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu(
                dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu.HOLO_CORE.get(), 1, sp.getInventory(), core);
        int fake = -1;
        for (int i = 0; i < menu.slots.size(); i++) if (menu.slots.get(i) instanceof appeng.menu.slot.FakeSlot) fake = i;
        helper.assertTrue(fake >= 0, "The window should have a showcase slot");
        menu.setCarried(new ItemStack(Items.NETHER_STAR, 5));
        menu.doAction(sp, appeng.helpers.InventoryAction.PICKUP_OR_SET_DOWN, fake, 0);
        helper.assertTrue(core.getShowcaseStack().is(Items.NETHER_STAR), "The showcase slot should set the idle print");
        helper.assertTrue(menu.getCarried().getCount() == 5, "The showcase slot should not use up the item");
        menu.setCarried(ItemStack.EMPTY);
        menu.doAction(sp, appeng.helpers.InventoryAction.PICKUP_OR_SET_DOWN, fake, 0);
        helper.assertTrue(core.getShowcaseStack().isEmpty(), "An empty-handed click should clear the showcase");
        StubCpu shown = new StubCpu(Items.DIAMOND);
        core.showJob(shown, new ItemStack(Items.DIAMOND), 0.5f);
        menu.broadcastChanges();
        helper.assertTrue(menu.showingJob, "The cancel button should show while a job is shown");
        helper.assertTrue(menu.clickMenuButton(sp, dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu.BUTTON_CANCEL_JOB), "Cancel button");
        helper.assertTrue(shown.cancelled, "The cancel button should cancel the shown job");
        helper.succeed();
    }

    /** Wrench on the other machines, as AE2's wrench: turn where a facing can turn, sneak to pick up with the cards. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void wrenchTurnsAndPicksUpEveryMachine(GameTestHelper helper) {
        var FACING = net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
        var HFACING = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
        BlockPos pEmitter = new BlockPos(2, 2, 2);
        BlockPos pGrid = new BlockPos(4, 2, 2);
        BlockPos pCore = new BlockPos(6, 2, 2);
        BlockPos pTable = new BlockPos(8, 2, 2);
        helper.setBlock(pEmitter, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState().setValue(FACING, Direction.NORTH));
        helper.setBlock(pGrid, AHBlocks.HOLO_GRID_PROJECTOR.get().defaultBlockState().setValue(HFACING, Direction.NORTH));
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pTable, AHBlocks.GRID_HOLOTABLE.get().defaultBlockState());
        net.minecraft.world.entity.player.Player player = HardlightTestCompat.mockPlayer(helper);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, AEItems.CERTUS_QUARTZ_WRENCH.stack());
        helper.runAfterDelay(3, () -> {
            var turned = clickBlock(helper, player, pEmitter, Direction.UP);
            helper.assertTrue(turned.isCanceled() && helper.getBlockState(pEmitter).getValue(FACING) == Direction.EAST,
                    "A top-face wrench click should turn the emitter clockwise from north, got " + helper.getBlockState(pEmitter).getValue(FACING));
            clickBlock(helper, player, pGrid, Direction.UP);
            helper.assertTrue(helper.getBlockState(pGrid).getValue(HFACING) == Direction.EAST,
                    "A top-face wrench click should turn the grid projector the same way, got " + helper.getBlockState(pGrid).getValue(HFACING));
            var side = clickBlock(helper, player, pGrid, Direction.SOUTH);
            helper.assertTrue(side.isCanceled() && helper.getBlockState(pGrid).getValue(HFACING) == Direction.EAST,
                    "A side-face click must not tip the grid projector over");
            var table = clickBlock(helper, player, pTable, Direction.UP);
            helper.assertTrue(!table.isCanceled(), "A plain wrench click on a block with no facing should open its window");
            HoloCoreBlockEntity core = (HoloCoreBlockEntity) helper.getBlockEntity(pCore);
            helper.assertTrue(core.getUpgrades().insertItem(0, AEItems.SPEED_CARD.stack(), false).isEmpty(), "An Acceleration Card should fit");
            HardlightEmitterBlockEntity emitter = (HardlightEmitterBlockEntity) helper.getBlockEntity(pEmitter);
            helper.assertTrue(emitter.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(), "A Capacity Card should fit");
            player.setShiftKeyDown(true);
            for (BlockPos p : new BlockPos[] {pEmitter, pGrid, pCore, pTable}) {
                helper.assertTrue(clickBlock(helper, player, p, Direction.UP).isCanceled(), "A sneak wrench click should be taken at " + p);
                helper.assertTrue(helper.getBlockState(p).isAir(), "The machine should be picked up at " + p);
            }
            for (var block : java.util.List.of(AHBlocks.HARDLIGHT_EMITTER.get(), AHBlocks.HOLO_GRID_PROJECTOR.get(), AHBlocks.HOLO_CORE.get(), AHBlocks.GRID_HOLOTABLE.get())) {
                helper.assertTrue(player.getInventory().countItem(block.asItem()) == 1, "The " + block + " should go to the inventory");
            }
            helper.assertTrue(player.getInventory().countItem(AEItems.SPEED_CARD.asItem()) == 1
                    && player.getInventory().countItem(AEItems.CAPACITY_CARD.asItem()) == 1, "The cards should come back with the machines");
            helper.succeed();
        });
    }

    /** AE2's Color Applicator paints every color, a snowball brings Fluix back, and a click goes the way it does on AE2's own blocks. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void colorApplicatorPaintsHardlightBlocks(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        BlockPos pMirror = new BlockPos(4, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pMirror, AHBlocks.FLUIX_MIRROR.get().defaultBlockState());
        net.minecraft.world.entity.player.Player player = HardlightTestCompat.mockPlayer(helper);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, AEItems.COLOR_APPLICATOR.stack());
        for (BlockPos p : new BlockPos[] {pCore, pMirror}) {
            var painted = (appeng.api.implementations.blockentities.IColorableBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(p));
            for (appeng.api.util.AEColor color : appeng.api.util.AEColor.values()) {
                helper.assertTrue(painted.recolourBlock(Direction.UP, color, player), "The block at " + p + " should take " + color);
                helper.assertTrue(painted.getColor() == color, "The block at " + p + " should be " + color + ", got " + painted.getColor());
            }
            // Fluix comes last in AE2's colors and is what a snowball asks for.
            painted.recolourBlock(Direction.UP, appeng.api.util.AEColor.TRANSPARENT, player);
            var theme = painted instanceof dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity mirror
                    ? mirror.getThemeId() : ((HoloCoreBlockEntity) painted).getThemeId();
            helper.assertTrue(HardlightTheme.DEFAULT_ID.equals(theme), "A cleaned block should be Fluix, got " + theme);
        }
        HoloCoreBlockEntity core = (HoloCoreBlockEntity) helper.getBlockEntity(pCore);
        for (var extra : AHDataReload.getAllThemeIds()) {
            core.setThemeId(extra);
            helper.assertTrue(core.getColor() != null, "Every theme should answer with an AE2 color: " + extra);
        }
        core.setThemeId(HardlightTheme.DEFAULT_ID);
        dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity mirror = (dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity) helper.getBlockEntity(pMirror);
        var clicker = net.minecraftforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "applicator_test"));
        clicker.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var red = appeng.api.util.AEColor.RED;
        var clean = appeng.api.util.AEColor.TRANSPARENT;
        applicatorClick(helper, clicker, pCore, red, false);
        helper.assertTrue(core.getColor() == clean, "A plain click belongs to the window and should not paint");
        applicatorClick(helper, clicker, pCore, red, true);
        helper.assertTrue(core.getColor() == red, "A sneaking click should paint a block with a window");
        applicatorClick(helper, clicker, pCore, clean, true);
        helper.assertTrue(HardlightTheme.DEFAULT_ID.equals(core.getThemeId()), "A snowball should clean a block with a window");
        applicatorClick(helper, clicker, pMirror, red, false);
        helper.assertTrue(mirror.getColor() == red, "A plain click should paint a block without a window");
        applicatorClick(helper, clicker, pMirror, clean, false);
        helper.assertTrue(HardlightTheme.DEFAULT_ID.equals(mirror.getThemeId()), "A snowball should clean a block without a window");
        if (dev.oculifelis.appliedhardlight.config.AHFeatures.HARDLIGHT_BRIDGES.on()) {
            BlockPos pProjector = new BlockPos(2, 2, 5);
            BlockPos pTile = new BlockPos(4, 2, 5);
            helper.setBlock(pProjector, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState());
            helper.setBlock(pTile, AHBlocks.HARDLIGHT_TILE.get().defaultBlockState());
            BridgeProjectorBlockEntity projector = (BridgeProjectorBlockEntity) helper.getBlockEntity(pProjector);
            var claims = dev.oculifelis.appliedhardlight.data.BridgeClaims.get(helper.getLevel());
            BlockPos owner = helper.absolutePos(pProjector);
            BlockPos cell = helper.absolutePos(pTile);
            claims.claim(owner, cell);
            try {
                applicatorClick(helper, clicker, pTile, red, false);
                helper.assertTrue(projector.getColor() == red, "A plain click on a bridge should paint the whole bridge");
                applicatorClick(helper, clicker, pTile, clean, false);
                helper.assertTrue(HardlightTheme.DEFAULT_ID.equals(projector.getThemeId()), "A snowball should clean the whole bridge");
            } finally {
                claims.release(helper.getLevel(), owner, cell);
            }
        }
        helper.succeed();
    }

    /** With the Prism Theme Card group off, nothing takes paint and the applicator keeps its dye and power. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void colorApplicatorKeepsDyeWhenThemesAreOff(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        BlockPos pMirror = new BlockPos(4, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pMirror, AHBlocks.FLUIX_MIRROR.get().defaultBlockState());
        var clicker = net.minecraftforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "applicator_off"));
        clicker.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var red = appeng.api.util.AEColor.RED;
        ItemStack full = appeng.items.tools.powered.ColorApplicatorItem.createFullColorApplicator();
        ((appeng.items.tools.powered.ColorApplicatorItem) full.getItem()).setActiveColor(full, red);
        var group = dev.oculifelis.appliedhardlight.config.AHConfig.PRISM_DYE_CARD;
        boolean was = group.get();
        try {
            group.set(false);
            for (BlockPos p : new BlockPos[] {pCore, pMirror}) {
                var block = (appeng.api.implementations.blockentities.IColorableBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(p));
                applicatorClick(helper, clicker, p, red, true);
                helper.assertTrue(block.getColor() == appeng.api.util.AEColor.TRANSPARENT, "The block at " + p + " should not take paint");
                helper.assertTrue(sameDyeAndPower(full, clicker.getMainHandItem(), red), "A click that paints nothing should cost no dye or power, at " + p);
            }
            group.set(true);
            for (BlockPos p : new BlockPos[] {pCore, pMirror}) {
                applicatorClick(helper, clicker, p, red, true);
                helper.assertTrue(!sameDyeAndPower(full, clicker.getMainHandItem(), red), "A click that paints should cost dye and power, at " + p);
                applicatorClick(helper, clicker, p, red, true);
                helper.assertTrue(sameDyeAndPower(full, clicker.getMainHandItem(), red), "The color a block already has should cost nothing, at " + p);
            }
        } finally {
            group.set(was);
        }
        helper.succeed();
    }

    /** Same dye and power in both applicators. The chosen color may differ: a sneak-click that paints nothing picks AE2's next color. */
    private static boolean sameDyeAndPower(ItemStack a, ItemStack b, appeng.api.util.AEColor color) {
        ItemStack held = b.copy();
        ((appeng.items.tools.powered.ColorApplicatorItem) held.getItem()).setActiveColor(held, color);
        return ItemStack.matches(a, held);
    }

    /** A real right-click on the block with a full Color Applicator set to the given color. */
    private static void applicatorClick(GameTestHelper helper, net.minecraft.server.level.ServerPlayer player, BlockPos at,
                                        appeng.api.util.AEColor color, boolean sneak) {
        ItemStack applicator = appeng.items.tools.powered.ColorApplicatorItem.createFullColorApplicator();
        ((appeng.items.tools.powered.ColorApplicatorItem) applicator.getItem()).setActiveColor(applicator, color);
        BlockPos abs = helper.absolutePos(at);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var center = net.minecraft.world.phys.Vec3.atCenterOf(abs);
        player.setPos(center.x, center.y + 1, center.z);
        player.setItemInHand(hand, applicator);
        player.setShiftKeyDown(sneak);
        player.gameMode.useItemOn(player, helper.getLevel(), applicator, hand,
                new net.minecraft.world.phys.BlockHitResult(center, Direction.UP, abs, false));
        player.setShiftKeyDown(false);
    }

    /** The card's window picks a color by its button. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void prismThemeCardWindowPicksColor(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer sp = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(helper.getLevel());
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        ItemStack before = sp.getItemInHand(hand);
        ItemStack card = new ItemStack(dev.oculifelis.appliedhardlight.registry.AHItems.PRISM_DYE_CARD.get());
        sp.setItemInHand(hand, card);
        try {
            var item = (dev.oculifelis.appliedhardlight.item.PrismDyeCardItem) card.getItem();
            var menu = new dev.oculifelis.appliedhardlight.menu.PrismThemeCardMenu(
                    dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu.PRISM_THEME_CARD.get(), 1, sp.getInventory(),
                    item.getMenuHost(sp, sp.getInventory().selected, card, null));
            var red = AppliedHardlightMod.id("red");
            int button = AHDataReload.getAllThemeIds().indexOf(red);
            helper.assertTrue(menu.clickMenuButton(sp, button), "The red button should be taken");
            helper.assertTrue(red.equals(dev.oculifelis.appliedhardlight.item.PrismDyeCardItem.getThemeId(sp.getItemInHand(hand))), "The card should be red");
            menu.broadcastChanges();
            helper.assertTrue(red.toString().equals(menu.theme), "The window should show red as picked");
            helper.assertTrue(!menu.clickMenuButton(sp, -1) && !menu.clickMenuButton(sp, AHDataReload.getAllThemeIds().size()),
                    "A button past the colors should do nothing");
        } finally {
            sp.setItemInHand(hand, before);
        }
        helper.succeed();
    }

    /** The Prism Theme Card's wheel steps both ways and a sneak use on a plain block steps, as with the Color Applicator. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void prismDyeCardCyclesLikeColorApplicator(GameTestHelper helper) {
        net.minecraft.world.entity.player.Player player = HardlightTestCompat.mockPlayer(helper);
        ItemStack card = new ItemStack(dev.oculifelis.appliedhardlight.registry.AHItems.PRISM_DYE_CARD.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, card);
        var item = (dev.oculifelis.appliedhardlight.item.PrismDyeCardItem) card.getItem();
        var start = dev.oculifelis.appliedhardlight.item.PrismDyeCardItem.getThemeId(card);
        item.onWheel(card, true);
        helper.assertTrue(!dev.oculifelis.appliedhardlight.item.PrismDyeCardItem.getThemeId(card).equals(start), "Wheel up should step the theme");
        item.onWheel(card, false);
        helper.assertTrue(dev.oculifelis.appliedhardlight.item.PrismDyeCardItem.getThemeId(card).equals(start), "Wheel down should step back");
        helper.assertTrue(card.getHoverName().getString().contains(" - "), "The item name should show the theme");
        BlockPos pStone = new BlockPos(2, 2, 2);
        helper.setBlock(pStone, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        player.setShiftKeyDown(true);
        BlockPos abs = helper.absolutePos(pStone);
        var ctx = new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs), Direction.UP, abs, false));
        item.useOn(ctx);
        helper.assertTrue(!dev.oculifelis.appliedhardlight.item.PrismDyeCardItem.getThemeId(card).equals(start),
                "A sneak use on a block that takes no theme should step the theme");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void holoCoreCancelsOnlyShownJob(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        HoloCoreBlockEntity core = (HoloCoreBlockEntity) helper.getBlockEntity(pCore);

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
        HoloCoreBlockEntity core = (HoloCoreBlockEntity) helper.getBlockEntity(pCore);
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
        helper.assertTrue(appeng.api.implementations.blockentities.ICraftingMachine.of(helper.getBlockEntity(pCore), Direction.NORTH) != null,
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
            BridgeProjectorBlockEntity be = (BridgeProjectorBlockEntity) helper.getBlockEntity(pProj);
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
            HoloCoreBlockEntity core = (HoloCoreBlockEntity) helper.getBlockEntity(pCore);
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
            HoloCoreBlockEntity core = (HoloCoreBlockEntity) helper.getBlockEntity(pCore);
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
        HoloCoreBlockEntity core = (HoloCoreBlockEntity) helper.getBlockEntity(pCore);
        BridgeProjectorBlockEntity proj = (BridgeProjectorBlockEntity) helper.getBlockEntity(pProj);
        HardlightEmitterBlockEntity emit = (HardlightEmitterBlockEntity) helper.getBlockEntity(pEmit);
        FluixMirrorBlockEntity mirror = (FluixMirrorBlockEntity) helper.getBlockEntity(pMirror);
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

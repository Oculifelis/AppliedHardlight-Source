package dev.oculifelis.appliedhardlight.test;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.HardlightBarrierBlock;
import dev.oculifelis.appliedhardlight.block.HardlightFieldBlock;
import dev.oculifelis.appliedhardlight.block.HardlightRampBlock;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightBarrierBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloStock;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Ramps, barriers, Holo Signs and the Holo Grid Projector (hardlight-builds round). */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class BuildTests {

    // ------------------------------------------------------------------ ramps

    private static BridgeProjectorBlockEntity rampProjector(GameTestHelper helper, BlockPos pProj, BridgeProjectorBlockEntity.Pitch pitch) {
        helper.setBlock(pProj.north(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        BridgeProjectorBlockEntity be = helper.getBlockEntity(pProj);
        be.setPitch(pitch);
        return be;
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void rampUpClimbsHalfABlockPerRow(GameTestHelper helper) {
        BlockPos pProj = new BlockPos(5, 2, 1);
        rampProjector(helper, pProj, BridgeProjectorBlockEntity.Pitch.UP);
        // A block on row 7 stops the ramp at six rows, inside the test area.
        helper.setBlock(new BlockPos(5, 5, 8), Blocks.STONE.defaultBlockState());
        helper.runAfterDelay(40, () -> {
            for (int d = 1; d <= 6; d++) {
                BlockPos cell = BridgeProjectorBlockEntity.cellCenter(pProj, Direction.SOUTH, BridgeProjectorBlockEntity.Pitch.UP, d);
                BlockState st = helper.getBlockState(cell);
                helper.assertTrue(st.is(AHBlocks.HARDLIGHT_RAMP.get()), "Row " + d + " should hold a ramp cell at " + cell + ", got " + st);
                helper.assertTrue(st.getValue(HardlightRampBlock.FACING) == Direction.SOUTH, "Row " + d + " should climb south");
                helper.assertTrue(st.getValue(HardlightRampBlock.HALF) == (d % 2 == 1 ? HardlightRampBlock.Half.LOWER : HardlightRampBlock.Half.UPPER),
                        "Row " + d + " has the wrong half");
                helper.assertTrue(cell.getY() == 2 + (d - 1) / 2, "Row " + d + " should sit " + (d - 1) / 2 + " blocks up");
            }
            helper.assertTrue(((BridgeProjectorBlockEntity) helper.getBlockEntity(pProj)).getStatus() == BridgeProjectorBlockEntity.Status.OBSTRUCTED,
                    "The block on row 7 should stop the ramp");
            // A still pig pushed up the ramp: every step is small enough to walk, no jump.
            Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(5.5, 2.15, 2.4));
            pig.setNoGravity(false);
            double startY = pig.getY();
            for (int i = 0; i < 70; i++) pig.move(MoverType.SELF, new Vec3(0, -0.12, 0.12));
            helper.assertTrue(pig.getY() > startY + 2.6, "A pig walked up the ramp should end near its top; rose " + (pig.getY() - startY));
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void rampDownAndBackToFlat(GameTestHelper helper) {
        BlockPos pProj = new BlockPos(5, 6, 1);
        BridgeProjectorBlockEntity be = rampProjector(helper, pProj, BridgeProjectorBlockEntity.Pitch.DOWN);
        helper.setBlock(new BlockPos(5, 3, 8), Blocks.STONE.defaultBlockState());
        helper.runAfterDelay(40, () -> {
            for (int d = 1; d <= 6; d++) {
                BlockPos cell = BridgeProjectorBlockEntity.cellCenter(pProj, Direction.SOUTH, BridgeProjectorBlockEntity.Pitch.DOWN, d);
                BlockState st = helper.getBlockState(cell);
                helper.assertTrue(st.is(AHBlocks.HARDLIGHT_RAMP.get()) && st.getValue(HardlightRampBlock.FACING) == Direction.NORTH,
                        "Down row " + d + " should be a ramp cell climbing back north, got " + st);
                helper.assertTrue(st.getValue(HardlightRampBlock.HALF) == (d % 2 == 1 ? HardlightRampBlock.Half.UPPER : HardlightRampBlock.Half.LOWER),
                        "Down row " + d + " has the wrong half");
            }
            // The first down cell's ribbon meets the projector's top edge.
            BlockPos first = BridgeProjectorBlockEntity.cellCenter(pProj, Direction.SOUTH, BridgeProjectorBlockEntity.Pitch.DOWN, 1);
            double top = helper.getBlockState(first).getCollisionShape(helper.getLevel(), helper.absolutePos(first)).max(Direction.Axis.Y);
            helper.assertTrue(Math.abs(top - 1.0) < 1e-6, "The first down cell should reach the projector top, got " + top);
            be.setPitch(BridgeProjectorBlockEntity.Pitch.FLAT);
        });
        helper.runAfterDelay(80, () -> {
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 6, 3));
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_RAMP.get(), new BlockPos(5, 5, 4));
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void rampStepsStayWalkable(GameTestHelper helper) {
        // Each step rises one pixel; the top of a lower half meets the bottom step of the upper half.
        for (HardlightRampBlock.Half h : HardlightRampBlock.Half.values()) {
            for (int i = 1; i < HardlightRampBlock.STEPS; i++) {
                helper.assertTrue(HardlightRampBlock.stepTop(h, i) - HardlightRampBlock.stepTop(h, i - 1) == 1, "Steps must rise one pixel");
            }
        }
        helper.assertTrue(HardlightRampBlock.stepTop(HardlightRampBlock.Half.UPPER, 0) - HardlightRampBlock.stepTop(HardlightRampBlock.Half.LOWER, 7) == 1,
                "The lower half should hand over to the upper half one pixel up");
        helper.assertTrue(HardlightRampBlock.stepTop(HardlightRampBlock.Half.UPPER, 7) == 16, "An upper half should end at the block top");
        helper.succeed();
    }

    // ------------------------------------------------------------------ barrier

    @GameTest(template = "empty", timeoutTicks = 140)
    public static void barrierWallStopsMobsAndArrowsNotOwners(GameTestHelper helper) {
        BlockPos pCell = new BlockPos(5, 4, 1);
        BlockPos pBarrier = new BlockPos(5, 4, 2);
        helper.setBlock(pCell, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pBarrier, AHBlocks.HARDLIGHT_BARRIER.get().defaultBlockState().setValue(HardlightBarrierBlock.FACING, Direction.SOUTH));
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.runAfterDelay(5, () -> {
            HardlightBarrierBlockEntity be = helper.getBlockEntity(pBarrier);
            helper.assertTrue(be.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(), "A Capacity Card should fit");
            be.allowPlayer(owner.getUUID());
        });
        helper.runAfterDelay(45, () -> {
            HardlightBarrierBlockEntity be = helper.getBlockEntity(pBarrier);
            helper.assertTrue(be.getCellCount() == 25, "One card should give a 5x5 wall, got " + be.getCellCount());
            BlockPos center = pBarrier.south();
            for (int a = -2; a <= 2; a++) {
                for (int b = -2; b <= 2; b++) {
                    BlockPos p = center.east(a).above(b);
                    BlockState st = helper.getBlockState(p);
                    helper.assertTrue(st.is(AHBlocks.HARDLIGHT_FIELD.get()) && st.getValue(HardlightFieldBlock.AXIS) == Direction.Axis.Z,
                            "Expected a wall pane at " + p + ", got " + st);
                }
            }
            BlockPos abs = helper.absolutePos(center);
            BlockState st = helper.getLevel().getBlockState(abs);
            Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, center.south(2));
            Arrow arrow = helper.spawn(EntityType.ARROW, center.south(2));
            helper.assertFalse(st.getCollisionShape(helper.getLevel(), abs, CollisionContext.of(zombie)).isEmpty(), "A zombie must be stopped");
            helper.assertFalse(st.getCollisionShape(helper.getLevel(), abs, CollisionContext.of(arrow)).isEmpty(), "An arrow must be stopped");
            helper.assertFalse(st.getCollisionShape(helper.getLevel(), abs, CollisionContext.of(stranger)).isEmpty(), "A stranger must be stopped");
            helper.assertTrue(st.getCollisionShape(helper.getLevel(), abs, CollisionContext.of(owner)).isEmpty(), "A network owner should walk through");
            helper.assertFalse(st.getCollisionShape(helper.getLevel(), abs, CollisionContext.empty()).isEmpty(), "Path finding sees a wall");
            helper.setBlock(pBarrier.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        helper.runAfterDelay(60, () -> {
            HardlightBarrierBlockEntity be = helper.getBlockEntity(pBarrier);
            helper.assertTrue(be.getCellCount() == 0, "A redstone signal should open the barrier");
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_FIELD.get(), pBarrier.south());
            helper.setBlock(pBarrier.west(), Blocks.AIR.defaultBlockState());
        });
        helper.runAfterDelay(100, () -> {
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_FIELD.get(), pBarrier.south());
            helper.destroyBlock(pBarrier);
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_FIELD.get(), pBarrier.south());
            helper.succeed();
        });
    }

    /** A 5x5x3 stone room with a 2-high doorway in the north wall and a window hole in the east wall. */
    private static void buildRoom(GameTestHelper helper, boolean roof) {
        for (int x = 1; x <= 7; x++) {
            for (int z = 1; z <= 7; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE.defaultBlockState());
                if (roof) helper.setBlock(new BlockPos(x, 5, z), Blocks.STONE.defaultBlockState());
                for (int y = 2; y <= 4; y++) {
                    if (x == 1 || x == 7 || z == 1 || z == 7) helper.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
                }
            }
        }
        helper.setBlock(new BlockPos(4, 2, 1), Blocks.AIR.defaultBlockState());
        helper.setBlock(new BlockPos(4, 3, 1), Blocks.AIR.defaultBlockState());
        helper.setBlock(new BlockPos(7, 3, 4), Blocks.AIR.defaultBlockState());
        // A lamp hanging from the roof is no door lintel.
        helper.setBlock(new BlockPos(2, 4, 4), Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void roomSealFillsDoorAndWindow(GameTestHelper helper) {
        buildRoom(helper, true);
        BlockPos pBarrier = new BlockPos(3, 2, 3);
        helper.setBlock(new BlockPos(3, 2, 4), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pBarrier, AHBlocks.HARDLIGHT_BARRIER.get().defaultBlockState());
        helper.runAfterDelay(5, () -> ((HardlightBarrierBlockEntity) helper.getBlockEntity(pBarrier)).setMode(HardlightBarrierBlockEntity.Mode.ROOM));
        helper.runAfterDelay(60, () -> {
            HardlightBarrierBlockEntity be = helper.getBlockEntity(pBarrier);
            helper.assertTrue(be.getSeal() == HardlightBarrierBlockEntity.Seal.SEALED, "The room should count as closed, got " + be.getSeal());
            helper.assertTrue(be.getCellCount() == 3, "Expected 3 panes (two doorway, one window), got " + be.getCellCount() + " " + be.getCells());
            for (BlockPos p : List.of(new BlockPos(4, 2, 1), new BlockPos(4, 3, 1))) {
                BlockState st = helper.getBlockState(p);
                helper.assertTrue(st.is(AHBlocks.HARDLIGHT_FIELD.get()) && st.getValue(HardlightFieldBlock.AXIS) == Direction.Axis.Z,
                        "The doorway at " + p + " should get a pane across it, got " + st);
            }
            BlockState window = helper.getBlockState(new BlockPos(7, 3, 4));
            helper.assertTrue(window.is(AHBlocks.HARDLIGHT_FIELD.get()) && window.getValue(HardlightFieldBlock.AXIS) == Direction.Axis.X,
                    "The window should get a pane across it, got " + window);
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(4, 2, 2));
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void roomSealRefusesOpenGround(GameTestHelper helper) {
        BlockPos pBarrier = new BlockPos(5, 2, 5);
        for (int x = 0; x < 12; x++) for (int z = 0; z < 12; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE.defaultBlockState());
        helper.setBlock(pBarrier.north(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pBarrier, AHBlocks.HARDLIGHT_BARRIER.get().defaultBlockState());
        // A small range keeps the search inside this test's own space.
        HardlightBarrierBlockEntity.RoomScan scan = HardlightBarrierBlockEntity.scanRoom(helper.getLevel(), helper.absolutePos(pBarrier), 6, 256);
        helper.assertTrue(scan.seal() == HardlightBarrierBlockEntity.Seal.OPEN, "Open ground is not a room, got " + scan.seal() + " " + scan.openings());
        // The barrier and its energy cell standing alone are no door frame.
        buildRoom(helper, true);
        helper.setBlock(new BlockPos(4, 2, 1), Blocks.STONE.defaultBlockState());
        helper.setBlock(new BlockPos(4, 3, 1), Blocks.STONE.defaultBlockState());
        helper.setBlock(new BlockPos(7, 3, 4), Blocks.STONE.defaultBlockState());
        scan = HardlightBarrierBlockEntity.scanRoom(helper.getLevel(), helper.absolutePos(new BlockPos(3, 2, 3)), 6, 256);
        helper.assertTrue(scan.seal() == HardlightBarrierBlockEntity.Seal.SEALED && scan.openings().isEmpty(),
                "A closed room has nothing to fill, got " + scan.seal() + " " + scan.openings());
        helper.succeed();
    }

    // ------------------------------------------------------------------ signs

    private static void stockNetwork(GameTestHelper helper, BlockPos pChest) {
        MEChestBlockEntity chest = helper.getBlockEntity(pChest);
        chest.setCell(AEItems.ITEM_CELL_1K.stack());
    }

    private static IGrid grid(GameTestHelper helper, BlockPos p) {
        return ((dev.oculifelis.appliedhardlight.block.entity.AbstractHardlightGridBE) helper.getBlockEntity(p)).getMainNode().getGrid();
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void holoSignsJoinAndShowStock(GameTestHelper helper) {
        BlockPos pEnergy = new BlockPos(7, 2, 2);
        BlockPos pChest = new BlockPos(6, 2, 2);
        helper.setBlock(pEnergy, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pChest, AEBlocks.ME_CHEST.block().defaultBlockState());
        // Six empty signs facing north: seen from the front, x 5 is the left edge.
        for (int x = 3; x <= 5; x++) {
            for (int y = 2; y <= 3; y++) {
                helper.setBlock(new BlockPos(x, y, 2), AHBlocks.HOLO_SIGN.get().defaultBlockState().setValue(HoloSignBlock.FACING, Direction.NORTH));
            }
        }
        BlockPos pGrid = new BlockPos(6, 3, 2);
        helper.setBlock(pGrid, AHBlocks.HOLO_GRID_PROJECTOR.get().defaultBlockState());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.runAfterDelay(10, () -> stockNetwork(helper, pChest));
        helper.runAfterDelay(40, () -> {
            IGrid grid = grid(helper, new BlockPos(5, 2, 2));
            helper.assertTrue(grid != null, "The signs should join the chest's network");
            grid.getStorageService().getInventory().insert(AEItemKey.of(Items.DIAMOND), 100, Actionable.MODULATE, IActionSource.empty());
            grid.getStorageService().getInventory().insert(AEItemKey.of(Items.IRON_INGOT), 50, Actionable.MODULATE, IActionSource.empty());
        });
        helper.runAfterDelay(80, () -> {
            HoloSignBlockEntity origin = helper.getBlockEntity(new BlockPos(5, 2, 2));
            helper.assertTrue(origin.getScreenWidth() == 3 && origin.getScreenHeight() == 2,
                    "Six signs should make one 3x2 screen, got " + origin.getScreenWidth() + "x" + origin.getScreenHeight());
            HoloSignBlockEntity other = helper.getBlockEntity(new BlockPos(4, 3, 2));
            helper.assertTrue(other.getScreenWidth() == 0, "Only the bottom-left sign holds the screen");
            List<HoloStock.Line> lines = origin.getLines();
            helper.assertTrue(lines.size() >= 2 && lines.get(0).key().equals(AEItemKey.of(Items.DIAMOND)) && lines.get(0).amount() == 100
                    && lines.get(1).key().equals(AEItemKey.of(Items.IRON_INGOT)), "The screen should list diamonds then iron, got " + lines);
            HoloGridProjectorBlockEntity gp = helper.getBlockEntity(pGrid);
            helper.assertTrue(gp.getLines().size() >= 2 && gp.getLines().get(0).amount() == 100, "An empty filter shows the top items, got " + gp.getLines());
            gp.toggle(AEItemKey.of(Items.IRON_INGOT));
            gp.toggle(AEItemKey.of(Items.GOLD_INGOT));
            // A single-item sign takes the top-right corner out of the screen.
            HoloSignBlockEntity single = helper.getBlockEntity(new BlockPos(3, 3, 2));
            helper.assertTrue(single.handleRightClick(player, new net.minecraft.world.item.ItemStack(Items.IRON_INGOT), false), "Setting the sign should work");
        });
        helper.runAfterDelay(120, () -> {
            HoloGridProjectorBlockEntity gp = helper.getBlockEntity(pGrid);
            helper.assertTrue(gp.getLines().size() == 2 && gp.getLines().get(0).key().equals(AEItemKey.of(Items.IRON_INGOT))
                    && gp.getLines().get(0).amount() == 50 && gp.getLines().get(1).amount() == 0, "The filter should show iron then gold, got " + gp.getLines());
            HoloSignBlockEntity origin = helper.getBlockEntity(new BlockPos(5, 2, 2));
            helper.assertTrue(origin.getScreenWidth() == 3 && origin.getScreenHeight() == 1, "The screen should shrink to 3x1, got "
                    + origin.getScreenWidth() + "x" + origin.getScreenHeight());
            HoloSignBlockEntity single = helper.getBlockEntity(new BlockPos(3, 3, 2));
            helper.assertTrue(single.getAmount() == 50, "The iron sign should count 50, got " + single.getAmount());
            single.handleLeftClick(player);
            helper.assertTrue(player.getInventory().countItem(Items.IRON_INGOT) == 1, "A left-click should take one iron out");
            grid(helper, pChest.west()).getStorageService().getInventory().insert(AEItemKey.of(Items.IRON_INGOT), 20, Actionable.MODULATE, IActionSource.empty());
        });
        helper.runAfterDelay(250, () -> {
            HoloSignBlockEntity single = helper.getBlockEntity(new BlockPos(3, 3, 2));
            helper.assertTrue(single.getAmount() == 69, "The iron sign should count 69, got " + single.getAmount());
            helper.assertTrue(single.getTrend() == 1, "Stock went up, so the arrow should point up; got " + single.getTrend());
            helper.succeed();
        });
    }
}

package dev.oculifelis.appliedhardlight.test;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import dev.oculifelis.appliedhardlight.block.HardlightBarrierBlock;
import dev.oculifelis.appliedhardlight.block.HardlightFieldBlock;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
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
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Barriers, Holo Signs and the Holo Grid Projector (hardlight-builds round). */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class BuildTests {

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

    /** Seen from the front of a north-facing sign, x 5 is the left column. */
    private static void sign(GameTestHelper helper, int x, int y, int z) {
        helper.setBlock(new BlockPos(x, y, z), AHBlocks.HOLO_SIGN.get().defaultBlockState().setValue(HoloSignBlock.FACING, Direction.NORTH));
    }

    private static void corners(GameTestHelper helper, BlockPos p, boolean ul, boolean ur, boolean dl, boolean dr) {
        BlockState st = helper.getBlockState(p);
        helper.assertTrue(st.getValue(HoloSignBlock.CORNER_UL) == ul && st.getValue(HoloSignBlock.CORNER_UR) == ur
                && st.getValue(HoloSignBlock.CORNER_DL) == dl && st.getValue(HoloSignBlock.CORNER_DR) == dr,
                "Inside corner pieces at " + p + " should be ul " + ul + " ur " + ur + " dl " + dl + " dr " + dr + ", got " + st);
    }

    private static void layout(GameTestHelper helper, BlockPos p, int w, int h, int offset, int total) {
        HoloSignBlockEntity be = helper.getBlockEntity(p);
        helper.assertTrue(be.getScreenWidth() == w && be.getScreenHeight() == h && (w == 0 || (be.getScreenOffset() == offset && be.getScreenTotal() == total)),
                "Panel " + p + " should draw " + w + "x" + h + " from " + offset + " of " + total + ", got " + be.getScreenWidth() + "x"
                        + be.getScreenHeight() + " from " + be.getScreenOffset() + " of " + be.getScreenTotal());
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void holoSignInsideCornersAndShapes(GameTestHelper helper) {
        // An L: three panels along the bottom, one above the left end.
        sign(helper, 5, 2, 2); sign(helper, 4, 2, 2); sign(helper, 3, 2, 2); sign(helper, 5, 3, 2);
        // A Γ: three panels along the top, one below the left end.
        sign(helper, 5, 3, 5); sign(helper, 4, 3, 5); sign(helper, 3, 3, 5); sign(helper, 5, 2, 5);
        helper.runAfterDelay(25, () -> {
            // The bezel gap sits where the L turns: the panel with joined neighbours up and right but none up-right.
            corners(helper, new BlockPos(5, 2, 2), false, true, false, false);
            corners(helper, new BlockPos(4, 2, 2), false, false, false, false);
            corners(helper, new BlockPos(5, 3, 2), false, false, false, false);
            corners(helper, new BlockPos(3, 2, 2), false, false, false, false);
            corners(helper, new BlockPos(5, 3, 5), false, false, false, true);
            corners(helper, new BlockPos(5, 2, 5), false, false, false, false);
            // Every panel of an L or Γ draws part of the screen, the list running on from one part to the next.
            layout(helper, new BlockPos(5, 2, 2), 3, 1, 0, 4);
            layout(helper, new BlockPos(5, 3, 2), 1, 1, 3, 4);
            layout(helper, new BlockPos(4, 2, 2), 0, 0, 0, 0);
            layout(helper, new BlockPos(5, 2, 5), 1, 2, 0, 4);
            layout(helper, new BlockPos(4, 3, 5), 2, 1, 2, 4);
            layout(helper, new BlockPos(3, 3, 5), 0, 0, 0, 0);
            // The page bar runs down the screen's right edge, not through the middle of an L or a Γ.
            helper.assertTrue(((HoloSignBlockEntity) helper.getBlockEntity(new BlockPos(5, 2, 2))).hasPageBar() && !((HoloSignBlockEntity) helper.getBlockEntity(new BlockPos(5, 3, 2))).hasPageBar(), "The L's bottom row should carry the page bar");
            helper.assertTrue(((HoloSignBlockEntity) helper.getBlockEntity(new BlockPos(4, 3, 5))).hasPageBar() && !((HoloSignBlockEntity) helper.getBlockEntity(new BlockPos(5, 2, 5))).hasPageBar(), "The Γ's top row should carry the page bar");
            // Filling the L's corner closes it and moves the inside corner one panel right.
            sign(helper, 4, 3, 2);
        });
        helper.runAfterDelay(60, () -> {
            corners(helper, new BlockPos(5, 2, 2), false, false, false, false);
            corners(helper, new BlockPos(4, 2, 2), false, true, false, false);
            layout(helper, new BlockPos(5, 2, 2), 3, 1, 0, 5);
            layout(helper, new BlockPos(5, 3, 2), 2, 1, 3, 5);
            // Taking it out again brings the first corner piece back.
            helper.setBlock(new BlockPos(4, 3, 2), Blocks.AIR.defaultBlockState());
            corners(helper, new BlockPos(5, 2, 2), false, true, false, false);
            corners(helper, new BlockPos(4, 2, 2), false, false, false, false);
            helper.succeed();
        });
    }
}

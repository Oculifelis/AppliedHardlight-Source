package dev.oculifelis.appliedhardlight.test;

import appeng.api.config.Actionable;
import appeng.api.config.RedstoneMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.HardlightBarrierBlock;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.RoomSeal;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloStock;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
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

/** Projector barrier and room seal modes, Holo Signs and the Holo Grid Projector. */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class BuildTests {

    // ------------------------------------------------------------------ projector barrier and room seal

    private static BridgeProjectorBlockEntity projector(GameTestHelper helper, BlockPos p) {
        return helper.getBlockEntity(p);
    }

    /** Moves an entity by {@code delta} the way it walks (with block collisions) and returns where it ended up. */
    private static Vec3 push(GameTestHelper helper, Entity e, Vec3 from, Vec3 delta) {
        Vec3 abs = helper.absoluteVec(from);
        e.setPos(abs.x, abs.y, abs.z);
        e.setDeltaMovement(Vec3.ZERO);
        e.move(MoverType.SELF, delta);
        return helper.relativeVec(e.position());
    }

    /**
     * Checks a field pane at {@code cell}: mobs, strangers and arrows are stopped by moving into it, the owner
     * moves through. {@code from} is a point in front of the pane and {@code delta} crosses it along its normal.
     */
    private static void assertGate(GameTestHelper helper, BlockPos cell, Player owner, Player stranger,
                                   Vec3 from, Vec3 delta, Direction.Axis normal, String what) {
        double plane = normal.choose(cell.getX(), cell.getY(), cell.getZ()) + 0.5;
        double startSide = Math.signum(normal.choose(from.x, from.y, from.z) - plane);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, BlockPos.containing(from));
        for (Entity e : List.of(zombie, stranger, owner)) {
            Vec3 end = push(helper, e, from, delta);
            double side = Math.signum(normal.choose(end.x, end.y, end.z) - plane);
            boolean through = side != startSide;
            if (e == owner) {
                helper.assertTrue(through, what + ": the network owner should pass through, ended at " + end);
            } else {
                helper.assertFalse(through, what + ": " + e.getName().getString() + " should be stopped, ended at " + end);
            }
        }
        zombie.discard();
        BlockPos abs = helper.absolutePos(cell);
        BlockState st = helper.getLevel().getBlockState(abs);
        helper.assertFalse(st.getCollisionShape(helper.getLevel(), abs, CollisionContext.empty()).isEmpty(),
                what + ": path finding should see a wall");
    }

    /** Fires an arrow at the pane and checks it does not get past. */
    private static Arrow fireAt(GameTestHelper helper, Vec3 from, Vec3 velocity) {
        Arrow arrow = helper.spawn(EntityType.ARROW, BlockPos.containing(from));
        Vec3 abs = helper.absoluteVec(from);
        arrow.setPos(abs.x, abs.y, abs.z);
        arrow.setDeltaMovement(velocity);
        return arrow;
    }

    private static void assertArrowStopped(GameTestHelper helper, Arrow arrow, BlockPos cell, Direction.Axis normal,
                                           double startSide, String what) {
        Vec3 at = helper.relativeVec(arrow.position());
        double plane = normal.choose(cell.getX(), cell.getY(), cell.getZ()) + 0.5;
        helper.assertTrue(Math.signum(normal.choose(at.x, at.y, at.z) - plane) == startSide,
                what + ": the arrow should be stopped, it is at " + at);
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void placedBlockCutsBarrierAndBridge(GameTestHelper helper) {
        // A block put into standing light must leave the same cells as light that grew with the block already there.
        // Each wall is 3 wide along X and 3 high under a stone cap: barriers at z 2, bridges at z 8.
        BlockPos[] late = {new BlockPos(3, 2, 2), new BlockPos(3, 2, 8)};
        BlockPos[] fresh = {new BlockPos(8, 2, 2), new BlockPos(8, 2, 8)};
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int i = 0; i < 2; i++) {
            for (BlockPos p : List.of(late[i], fresh[i])) {
                helper.setBlock(p.below(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
                helper.setBlock(p, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.UP));
                helper.setBlock(p.above(4), stone);
            }
            helper.setBlock(fresh[i].offset(1, 1, 0), stone);
            helper.setBlock(fresh[i].above(2), stone);
        }
        helper.runAfterDelay(5, () -> {
            for (int i = 0; i < 2; i++) {
                for (BlockPos p : List.of(late[i], fresh[i])) {
                    BridgeProjectorBlockEntity be = projector(helper, p);
                    helper.assertTrue(be.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(), "A Capacity Card should fit");
                    if (i == 0) be.setMode(BridgeProjectorBlockEntity.Mode.BARRIER);
                }
            }
        });
        helper.runAfterDelay(50, () -> {
            for (BlockPos p : late) {
                BridgeProjectorBlockEntity be = projector(helper, p);
                helper.assertTrue(be.getProjectedCount() == 9, be.getMode() + ": expected 9 cells, got " + be.getProjectedCells());
                helper.setBlock(p.offset(1, 1, 0), stone);
            }
        });
        helper.runAfterDelay(80, () -> {
            for (BlockPos p : late) {
                BridgeProjectorBlockEntity be = projector(helper, p);
                helper.assertTrue(be.getProjectedCount() == 8, be.getMode() + ": a block at the side should take only its own cell, left "
                        + be.getProjectedCells());
                helper.setBlock(p.above(2), stone);
            }
        });
        helper.runAfterDelay(110, () -> {
            for (int i = 0; i < 2; i++) {
                BridgeProjectorBlockEntity cut = projector(helper, late[i]), grown = projector(helper, fresh[i]);
                String what = cut.getMode() + " cut by a block";
                helper.assertTrue(cut.getProjectedCount() == 2 && grown.getProjectedCount() == 2, what + ": expected 2 cells, got "
                        + cut.getProjectedCells() + ", and " + grown.getProjectedCells() + " with the block there first");
                helper.assertTrue(cut.getStatus() == grown.getStatus(), what + ": status " + cut.getStatus() + ", not " + grown.getStatus());
                for (int x = -1; x <= 1; x++) {
                    for (int y = 1; y <= 4; y++) {
                        BlockState have = helper.getBlockState(late[i].offset(x, y, 0)), want = helper.getBlockState(fresh[i].offset(x, y, 0));
                        helper.assertTrue(have == want, what + ": found " + have + " at " + x + "," + y + ", not " + want);
                    }
                }
                helper.setBlock(late[i].offset(1, 1, 0), Blocks.AIR.defaultBlockState());
                helper.setBlock(late[i].above(2), Blocks.AIR.defaultBlockState());
            }
        });
        helper.runAfterDelay(150, () -> {
            for (BlockPos p : late) {
                BridgeProjectorBlockEntity be = projector(helper, p);
                helper.assertTrue(be.getProjectedCount() == 9, be.getMode() + ": the light should grow back once the blocks are gone, got "
                        + be.getProjectedCells());
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void projectorBarrierStandingWall(GameTestHelper helper) {
        // Facing up, one Capacity Card: a wall 3 wide along X and 3 high (a stone cap stops it), panes facing Z.
        BlockPos pProj = new BlockPos(5, 2, 5);
        helper.setBlock(pProj.below(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.UP));
        helper.setBlock(pProj.above(4), Blocks.STONE.defaultBlockState());
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            helper.assertTrue(be.getMode() == BridgeProjectorBlockEntity.Mode.BRIDGE, "A new projector starts in bridge mode");
            helper.assertTrue(be.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(), "A Capacity Card should fit");
            be.setMode(BridgeProjectorBlockEntity.Mode.BARRIER);
            be.allowPlayer(owner.getUUID());
        });
        helper.runAfterDelay(50, () -> {
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            helper.assertTrue(be.getProjectedCount() == 9, "Expected a 3x3 standing barrier, got " + be.getProjectedCells());
            for (int x = 4; x <= 6; x++) {
                for (int y = 3; y <= 5; y++) {
                    BlockState st = helper.getBlockState(new BlockPos(x, y, 5));
                    helper.assertTrue(st.is(AHBlocks.HARDLIGHT_BARRIER.get()) && st.getValue(HardlightBarrierBlock.AXIS) == Direction.Axis.Z,
                            "Expected a standing pane at " + x + "," + y + ", got " + st);
                }
            }
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 3, 5));
            assertGate(helper, new BlockPos(5, 3, 5), owner, stranger, new Vec3(5.5, 3.0, 7.0), new Vec3(0, 0, -3),
                    Direction.Axis.Z, "Standing barrier");
            fireAt(helper, new Vec3(5.5, 4.5, 8.5), new Vec3(0, 0.05, -1.6));
        });
        helper.runAfterDelay(70, () -> {
            List<Arrow> arrows = helper.getLevel().getEntitiesOfClass(Arrow.class, new net.minecraft.world.phys.AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16));
            helper.assertTrue(!arrows.isEmpty(), "The test arrow should still exist");
            for (Arrow a : arrows) assertArrowStopped(helper, a, new BlockPos(5, 4, 5), Direction.Axis.Z, 1, "Standing barrier");
            helper.setBlock(pProj.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        helper.runAfterDelay(90, () -> {
            // As on AE2 machines, redstone means nothing until a Redstone Card is installed.
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            helper.assertTrue(be.getProjectedCount() == 9, "Without a Redstone Card a signal should change nothing, got " + be.getProjectedCount());
            helper.assertTrue(be.getUpgrades().insertItem(1, AEItems.REDSTONE_CARD.stack(), false).isEmpty(), "A Redstone Card should fit");
        });
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(projector(helper, pProj).getProjectedCount() == 0, "With a Redstone Card a signal should take the barrier down");
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_BARRIER.get(), new BlockPos(5, 3, 5));
            helper.setBlock(pProj.east(), Blocks.AIR.defaultBlockState());
        });
        helper.runAfterDelay(160, () -> {
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_BARRIER.get(), new BlockPos(5, 3, 5));
            helper.destroyBlock(pProj);
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_BARRIER.get(), new BlockPos(5, 3, 5));
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void projectorBarrierFlatField(GameTestHelper helper) {
        // Facing south: a flat field 1 wide and 3 long (a stone block stops it), panes facing up.
        BlockPos pProj = new BlockPos(5, 3, 2);
        helper.setBlock(pProj.north(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        helper.setBlock(new BlockPos(5, 3, 6), Blocks.STONE.defaultBlockState());
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            be.setMode(BridgeProjectorBlockEntity.Mode.BARRIER);
            be.allowPlayer(owner.getUUID());
        });
        helper.runAfterDelay(40, () -> {
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            helper.assertTrue(be.getProjectedCount() == 3, "Expected a 1x3 flat field, got " + be.getProjectedCells());
            for (int z = 3; z <= 5; z++) {
                BlockState st = helper.getBlockState(new BlockPos(5, 3, z));
                helper.assertTrue(st.is(AHBlocks.HARDLIGHT_BARRIER.get()) && st.getValue(HardlightBarrierBlock.AXIS) == Direction.Axis.Y,
                        "Expected a flat pane at z " + z + ", got " + st);
            }
            assertGate(helper, new BlockPos(5, 3, 4), owner, stranger, new Vec3(5.5, 4.5, 4.5), new Vec3(0, -3, 0),
                    Direction.Axis.Y, "Flat barrier");
            fireAt(helper, new Vec3(5.5, 6.5, 4.5), new Vec3(0, -1.6, 0));
        });
        helper.runAfterDelay(60, () -> {
            List<Arrow> arrows = helper.getLevel().getEntitiesOfClass(Arrow.class, new net.minecraft.world.phys.AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16));
            helper.assertTrue(!arrows.isEmpty(), "The test arrow should still exist");
            for (Arrow a : arrows) assertArrowStopped(helper, a, new BlockPos(5, 3, 4), Direction.Axis.Y, 1, "Flat barrier");
            helper.succeed();
        });
    }

    /** Bridge mode is unchanged, and the chosen mode is kept in the projector's saved data. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void projectorModeDefaultsAndSaves(GameTestHelper helper) {
        BlockPos pProj = new BlockPos(5, 3, 2);
        helper.setBlock(pProj.north(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        helper.setBlock(new BlockPos(5, 3, 5), Blocks.STONE.defaultBlockState());
        helper.runAfterDelay(30, () -> {
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            helper.assertTrue(be.getMode() == BridgeProjectorBlockEntity.Mode.BRIDGE, "Bridge is the default mode");
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 3, 3));
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 3, 4));
            be.setMode(BridgeProjectorBlockEntity.Mode.ROOM_SEAL);
            be.setMode(BridgeProjectorBlockEntity.Mode.BARRIER);
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 3, 3));
            var registries = helper.getLevel().registryAccess();
            var tag = be.saveWithoutMetadata(registries);
            String saved = tag.getString(BridgeProjectorBlockEntity.PROJECTOR_MODE.getName());
            helper.assertTrue("BARRIER".equals(saved), "The mode should be saved, got " + saved);
            BridgeProjectorBlockEntity copy = new BridgeProjectorBlockEntity(be.getBlockPos(), be.getBlockState());
            copy.loadWithComponents(tag, registries);
            helper.assertTrue(copy.getMode() == BridgeProjectorBlockEntity.Mode.BARRIER, "A saved mode should load back");
        });
        helper.runAfterDelay(60, () -> {
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_BARRIER.get(), new BlockPos(5, 3, 3));
            projector(helper, pProj).setMode(BridgeProjectorBlockEntity.Mode.BRIDGE);
            helper.assertBlockNotPresent(AHBlocks.HARDLIGHT_BARRIER.get(), new BlockPos(5, 3, 3));
            helper.succeed();
        });
    }

    /** Projectors saved before the window buttons keep their mode and redstone mode. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void projectorOldSaveKeepsSettings(GameTestHelper helper) {
        BlockPos pProj = new BlockPos(5, 3, 2);
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        helper.runAfterDelay(2, () -> {
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            var registries = helper.getLevel().registryAccess();
            var old = new net.minecraft.nbt.CompoundTag();
            old.putString("id", "appliedhardlight:bridge_projector");
            old.putBoolean("InvertRedstone", true);
            old.putString("Mode", "room_seal");
            BridgeProjectorBlockEntity copy = new BridgeProjectorBlockEntity(be.getBlockPos(), be.getBlockState());
            copy.loadWithComponents(old, registries);
            helper.assertTrue(copy.getMode() == BridgeProjectorBlockEntity.Mode.ROOM_SEAL, "An old room seal projector should stay one, got " + copy.getMode());
            helper.assertTrue(copy.getRedstoneMode() == RedstoneMode.HIGH_SIGNAL, "An old security gate projector should stay active with signal, got " + copy.getRedstoneMode());
            helper.assertTrue(copy.hasRedstoneCard(), "An old projector should get a Redstone Card so redstone keeps working");
            var plain = new net.minecraft.nbt.CompoundTag();
            plain.putString("id", "appliedhardlight:bridge_projector");
            BridgeProjectorBlockEntity fresh = new BridgeProjectorBlockEntity(be.getBlockPos(), be.getBlockState());
            fresh.loadWithComponents(plain, registries);
            helper.assertTrue(fresh.getMode() == BridgeProjectorBlockEntity.Mode.BRIDGE && fresh.getRedstoneMode() == RedstoneMode.LOW_SIGNAL
                    && fresh.hasRedstoneCard(), "An old plain projector should stay a bridge that a signal switches off");
            var saved = be.saveWithFullMetadata(registries);
            BridgeProjectorBlockEntity reloaded = new BridgeProjectorBlockEntity(be.getBlockPos(), be.getBlockState());
            reloaded.loadWithComponents(saved, registries);
            helper.assertTrue(!reloaded.hasRedstoneCard(), "A projector placed in 1.1.0 should not be given a Redstone Card on load");
            helper.assertTrue(BridgeProjectorBlockEntity.redstoneAllows(RedstoneMode.IGNORE, true)
                    && BridgeProjectorBlockEntity.redstoneAllows(RedstoneMode.IGNORE, false)
                    && !BridgeProjectorBlockEntity.redstoneAllows(RedstoneMode.LOW_SIGNAL, true)
                    && BridgeProjectorBlockEntity.redstoneAllows(RedstoneMode.HIGH_SIGNAL, true), "Redstone modes");
            helper.succeed();
        });
    }

    /** The window buttons step through the modes; a Memory Card copies mode, redstone mode, cards and theme. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void projectorMemoryCardCopiesSettings(GameTestHelper helper) {
        BlockPos pA = new BlockPos(2, 2, 2);
        BlockPos pB = new BlockPos(7, 2, 2);
        helper.setBlock(pA.north(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pB.north(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pA, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        helper.setBlock(pB, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var orange = dev.oculifelis.appliedhardlight.AppliedHardlightMod.id("orange");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(dev.oculifelis.appliedhardlight.menu.BridgeProjectorMenu.stepMode(BridgeProjectorBlockEntity.Mode.BRIDGE, false) == BridgeProjectorBlockEntity.Mode.BARRIER
                    && dev.oculifelis.appliedhardlight.menu.BridgeProjectorMenu.stepMode(BridgeProjectorBlockEntity.Mode.BRIDGE, true) == BridgeProjectorBlockEntity.Mode.ROOM_SEAL,
                    "The mode button should step bridge -> barrier and back to room seal");
            helper.assertTrue(dev.oculifelis.appliedhardlight.menu.BridgeProjectorMenu.stepRedstone(RedstoneMode.IGNORE, false) == RedstoneMode.LOW_SIGNAL,
                    "The redstone button should wrap around");
            BridgeProjectorBlockEntity a = projector(helper, pA);
            helper.assertTrue(a.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty()
                    && a.getUpgrades().insertItem(1, AEItems.CAPACITY_CARD.stack(), false).isEmpty(), "Two Capacity Cards should fit");
            a.setMode(BridgeProjectorBlockEntity.Mode.BARRIER);
            helper.assertTrue(a.getUpgrades().insertItem(2, AEItems.REDSTONE_CARD.stack(), false).isEmpty(), "A Redstone Card should fit");
            a.setRedstoneMode(RedstoneMode.IGNORE);
            a.setThemeId(orange);
            var card = AEItems.MEMORY_CARD.stack();
            player.setShiftKeyDown(true);
            dev.oculifelis.appliedhardlight.block.MemoryCards.use(helper.getLevel(), helper.absolutePos(pA), player, card);
            helper.assertTrue(card.has(appeng.api.ids.AEComponents.EXPORTED_SETTINGS_SOURCE), "A sneak click should save the projector to the card");
            player.setShiftKeyDown(false);
            player.getInventory().add(AEItems.CAPACITY_CARD.stack(2));
            player.getInventory().add(AEItems.REDSTONE_CARD.stack());
            dev.oculifelis.appliedhardlight.block.MemoryCards.use(helper.getLevel(), helper.absolutePos(pB), player, card);
            BridgeProjectorBlockEntity b = projector(helper, pB);
            helper.assertTrue(b.getMode() == BridgeProjectorBlockEntity.Mode.BARRIER, "The card should paste the mode, got " + b.getMode());
            helper.assertTrue(b.getRedstoneMode() == RedstoneMode.IGNORE, "The card should paste the redstone mode, got " + b.getRedstoneMode());
            helper.assertTrue(orange.equals(b.getThemeId()), "The card should paste the theme");
            helper.assertTrue(b.getUpgrades().getInstalledUpgrades(AEItems.CAPACITY_CARD) == 2, "The card should fit two Capacity Cards from the inventory");
            helper.assertTrue(player.getInventory().countItem(AEItems.CAPACITY_CARD.asItem()) == 0, "The cards should come from the inventory");
            helper.assertTrue(b.hasRedstoneCard(), "The card should fit the Redstone Card from the inventory");
            // With a Redstone Card set to ignore, it keeps running under a redstone signal.
            helper.setBlock(pB.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(projector(helper, pB).getProjectedCount() > 0, "A projector set to ignore redstone should keep its field under a signal");
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_BARRIER.get(), new BlockPos(7, 2, 3));
            helper.succeed();
        });
    }

    /** A 5x5x3 stone room with a 2-high doorway in the north wall and a window hole in the east wall. */
    static void buildRoom(GameTestHelper helper, boolean roof) {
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
    public static void paintedRoomSealSendsItsPanes(GameTestHelper helper) {
        buildRoom(helper, true);
        BlockPos pProj = new BlockPos(3, 2, 3);
        helper.setBlock(new BlockPos(3, 2, 4), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.UP));
        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            be.setMode(BridgeProjectorBlockEntity.Mode.ROOM_SEAL);
            be.setThemeId(dev.oculifelis.appliedhardlight.AppliedHardlightMod.id("red"));
        });
        helper.runAfterDelay(60, () -> {
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            helper.assertTrue(be.getStatus() == BridgeProjectorBlockEntity.Status.ACTIVE, "A closed room should be active, got " + be.getStatus());
            helper.assertTrue(be.fieldCells().size() == 3, "The renderer needs all 3 panes, got " + be.fieldCells());
            for (BlockPos p : be.fieldCells()) {
                BlockState st = helper.getLevel().getBlockState(p);
                helper.assertTrue(st.is(AHBlocks.HARDLIGHT_BARRIER.get()) && st.getValue(dev.oculifelis.appliedhardlight.block.HardlightTileBlock.PAINTED),
                        "The pane at " + p + " should be painted, got " + st);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void roomSealFillsDoorAndWindow(GameTestHelper helper) {
        buildRoom(helper, true);
        BlockPos pProj = new BlockPos(3, 2, 3);
        helper.setBlock(new BlockPos(3, 2, 4), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.UP));
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            be.setMode(BridgeProjectorBlockEntity.Mode.ROOM_SEAL);
            be.allowPlayer(owner.getUUID());
        });
        helper.runAfterDelay(60, () -> {
            BridgeProjectorBlockEntity be = projector(helper, pProj);
            helper.assertTrue(be.getSeal() == RoomSeal.Seal.SEALED, "The room should count as closed, got " + be.getSeal());
            helper.assertTrue(be.getProjectedCount() == 3, "Expected 3 panes (two doorway, one window), got " + be.getProjectedCells());
            for (BlockPos p : List.of(new BlockPos(4, 2, 1), new BlockPos(4, 3, 1))) {
                BlockState st = helper.getBlockState(p);
                helper.assertTrue(st.is(AHBlocks.HARDLIGHT_BARRIER.get()) && st.getValue(HardlightBarrierBlock.AXIS) == Direction.Axis.Z,
                        "The doorway at " + p + " should get a pane across it, got " + st);
            }
            BlockState window = helper.getBlockState(new BlockPos(7, 3, 4));
            helper.assertTrue(window.is(AHBlocks.HARDLIGHT_BARRIER.get()) && window.getValue(HardlightBarrierBlock.AXIS) == Direction.Axis.X,
                    "The window should get a pane across it, got " + window);
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(4, 2, 2));
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(3, 3, 3));
            // Walking out through the doorway: mobs and strangers stay in, the owner leaves.
            assertGate(helper, new BlockPos(4, 2, 1), owner, stranger, new Vec3(4.5, 2.0, 2.5), new Vec3(0, 0, -2.5),
                    Direction.Axis.Z, "Room seal doorway");
            fireAt(helper, new Vec3(4.5, 3.5, 3.5), new Vec3(0, 0.05, -1.5));
        });
        helper.runAfterDelay(80, () -> {
            List<Arrow> arrows = helper.getLevel().getEntitiesOfClass(Arrow.class, new net.minecraft.world.phys.AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16));
            helper.assertTrue(!arrows.isEmpty(), "The test arrow should still exist");
            for (Arrow a : arrows) assertArrowStopped(helper, a, new BlockPos(4, 3, 1), Direction.Axis.Z, 1, "Room seal doorway");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void roomSealRefusesOpenGround(GameTestHelper helper) {
        BlockPos pProj = new BlockPos(5, 2, 5);
        for (int x = 0; x < 12; x++) for (int z = 0; z < 12; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE.defaultBlockState());
        // A small range keeps the search inside this test's own space.
        RoomSeal.Scan scan = RoomSeal.scan(helper.getLevel(), helper.absolutePos(pProj), 6, 256);
        helper.assertTrue(scan.seal() == RoomSeal.Seal.OPEN, "Open ground is not a room, got " + scan.seal() + " " + scan.openings());
        buildRoom(helper, true);
        helper.setBlock(new BlockPos(4, 2, 1), Blocks.STONE.defaultBlockState());
        helper.setBlock(new BlockPos(4, 3, 1), Blocks.STONE.defaultBlockState());
        helper.setBlock(new BlockPos(7, 3, 4), Blocks.STONE.defaultBlockState());
        scan = RoomSeal.scan(helper.getLevel(), helper.absolutePos(new BlockPos(3, 2, 3)), 6, 256);
        helper.assertTrue(scan.seal() == RoomSeal.Seal.SEALED && scan.openings().isEmpty(),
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
            helper.assertTrue(single.onUseItemOn(new net.minecraft.world.item.ItemStack(Items.IRON_INGOT), player), "Setting the sign should work");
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
            player.setShiftKeyDown(true);
            single.onClicked(player);
            player.setShiftKeyDown(false);
            helper.assertTrue(player.getInventory().countItem(Items.IRON_INGOT) == 1, "A sneak-left-click should take one iron out");
            grid(helper, pChest.west()).getStorageService().getInventory().insert(AEItemKey.of(Items.IRON_INGOT), 20, Actionable.MODULATE, IActionSource.empty());
        });
        helper.runAfterDelay(250, () -> {
            HoloSignBlockEntity single = helper.getBlockEntity(new BlockPos(3, 3, 2));
            helper.assertTrue(single.getAmount() == 69, "The iron sign should count 69, got " + single.getAmount());
            helper.assertTrue(single.getTrend() == 1, "Stock went up, so the arrow should point up; got " + single.getTrend());
            // As AE2's Conversion Monitor, a plain left-click takes a whole stack.
            single.onClicked(player);
            helper.assertTrue(player.getInventory().countItem(Items.IRON_INGOT) == 65, "A left-click should take a stack of iron out, have "
                    + player.getInventory().countItem(Items.IRON_INGOT));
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

    // ------------------------------------------------------------------ channels (as AE2: monitors use one, assemblers none)

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void channelUseMatchesAe2(GameTestHelper helper) {
        channelUse(helper);
    }

    static void channelUse(GameTestHelper helper) {
        BlockPos[] pos = {new BlockPos(1, 2, 1), new BlockPos(3, 2, 1), new BlockPos(5, 2, 1), new BlockPos(7, 2, 1), new BlockPos(9, 2, 1)};
        helper.setBlock(pos[0], AHBlocks.HOLO_SIGN.get().defaultBlockState().setValue(HoloSignBlock.FACING, Direction.NORTH));
        helper.setBlock(pos[1], AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pos[2], AHBlocks.GRID_HOLOTABLE.get().defaultBlockState());
        helper.setBlock(pos[3], AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        helper.setBlock(pos[4], AHBlocks.HOLO_GRID_PROJECTOR.get().defaultBlockState());
        boolean[] want = {true, false, false, true, false};
        String[] names = {"Holo Sign", "Holo-Core", "Grid Holotable", "Holo-Pedestal", "Holo Grid Projector"};
        helper.runAfterDelay(10, () -> {
            for (int i = 0; i < pos.length; i++) {
                appeng.api.networking.IGridNode node = ((dev.oculifelis.appliedhardlight.block.entity.AbstractHardlightGridBE) helper.getBlockEntity(pos[i])).getMainNode().getNode();
                helper.assertTrue(node != null, names[i] + " should have a grid node");
                helper.assertTrue(node.hasFlag(appeng.api.networking.GridFlags.REQUIRE_CHANNEL) == want[i],
                        names[i] + (want[i] ? " should use a channel" : " should not use a channel"));
            }
            helper.succeed();
        });
    }
}

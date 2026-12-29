package dev.oculifelis.appliedhardlight.test;

import appeng.api.config.Actionable;
import appeng.api.ids.AETags;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.menu.slot.FakeSlot;
import com.mojang.authlib.GameProfile;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.block.MemoryCards;
import dev.oculifelis.appliedhardlight.block.entity.AbstractHardlightGridBE;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.RoomSeal;
import dev.oculifelis.appliedhardlight.item.OpticLinkerItem;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu;
import dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu;
import dev.oculifelis.appliedhardlight.menu.HoloGridProjectorMenu;
import dev.oculifelis.appliedhardlight.menu.HoloPedestalMenu;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import dev.oculifelis.appliedhardlight.registry.AHItems;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Build rights, moved projectors, shared windows, canceled crafts and the other rules AE2 players expect. */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class FixTests {

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        BlockPos at = helper.absolutePos(new BlockPos(3, 2, 4));
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        return p;
    }

    private static <T> T be(GameTestHelper helper, BlockPos at, Class<T> type) {
        return type.cast(helper.getLevel().getBlockEntity(helper.absolutePos(at)));
    }

    private static UseOnContext clickOn(GameTestHelper helper, ServerPlayer player, BlockPos at, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(at);
        return new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    // ---- build rights

    /**
     * A claim around the third row says no to the projector's owner. The walkway stops in front of it, whether the claim
     * was there first or a saved walkway already runs through it, and a side cell in a claim is left out alone.
     */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void bridgeStopsAtAClaim(GameTestHelper helper) {
        BlockPos pProj = new BlockPos(5, 3, 1);
        helper.setBlock(pProj.north(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(new BlockPos(5, 3, 7), Blocks.STONE.defaultBlockState());
        BlockPos middle = helper.absolutePos(new BlockPos(5, 3, 4)), side = helper.absolutePos(new BlockPos(6, 3, 3));
        UUID owner = UUID.randomUUID();
        ServerPlayer placer = FakePlayerFactory.get(helper.getLevel(), new GameProfile(owner, "bridge_owner"));
        AtomicInteger asked = new AtomicInteger();
        boolean[] closed = {true};
        Consumer<BlockEvent.EntityPlaceEvent> claim = e -> {
            if (!e.getPos().equals(middle) && !e.getPos().equals(side)) return;
            if (e.getEntity() == null || !owner.equals(e.getEntity().getUUID())) return;
            asked.incrementAndGet();
            if (closed[0]) e.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, false, BlockEvent.EntityPlaceEvent.class, claim);
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        be(helper, pProj, BridgeProjectorBlockEntity.class).setPlacedBy(placer);
        be(helper, pProj, BridgeProjectorBlockEntity.class).getUpgrades().addItems(AEItems.CAPACITY_CARD.stack());
        // Each step waits for its result: a loaded machine starts the network later. The limit stays below the 600 ticks
        // after which a refused cell is asked for again, so a wrong refusal still fails.
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(asked.get() == 2 && be(helper, pProj, BridgeProjectorBlockEntity.class).getProjectedCount() == 5,
                        "Two rows of three less the claimed side cell, got " + be(helper, pProj, BridgeProjectorBlockEntity.class).getProjectedCells() + ", asked " + asked.get()))
                .thenExecuteAfter(25, () -> {
                    BridgeProjectorBlockEntity be = be(helper, pProj, BridgeProjectorBlockEntity.class);
                    helper.assertTrue(asked.get() == 2, "Each claimed cell should be asked for once, in the owner's name, got " + asked.get());
                    helper.assertTrue(helper.getLevel().getBlockState(middle).isAir() && helper.getLevel().getBlockState(side).isAir(),
                            "No cell should stand in the claim");
                    helper.assertTrue(be.getProjectedCount() == 5, "Two rows of three less the claimed side cell, got " + be.getProjectedCells());
                    helper.assertTrue(be.getStatus() == BridgeProjectorBlockEntity.Status.OBSTRUCTED, "A claim ahead should read as blocked, got " + be.getStatus());
                    // Without the claim a fresh projector runs on to the stone.
                    closed[0] = false;
                    reload(helper, pProj);
                })
                .thenWaitUntil(() -> helper.assertTrue(be(helper, pProj, BridgeProjectorBlockEntity.class).getProjectedCount() == 15,
                        "Five rows of three without a claim, got " + be(helper, pProj, BridgeProjectorBlockEntity.class).getProjectedCount()))
                .thenExecute(() -> {
                    // The claim comes back, and the walkway is loaded from a save that runs through it.
                    closed[0] = true;
                    reload(helper, pProj);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(helper.getLevel().getBlockState(middle).isAir() && helper.getLevel().getBlockState(side).isAir(),
                            "A walkway loaded into a claim should give the claimed cells back");
                    helper.assertBlockPresent(Blocks.AIR, new BlockPos(5, 3, 5));
                    helper.assertTrue(be(helper, pProj, BridgeProjectorBlockEntity.class).getProjectedCount() == 5,
                            "Only the rows before the claim should stay, got " + be(helper, pProj, BridgeProjectorBlockEntity.class).getProjectedCells());
                })
                .thenExecute(() -> NeoForge.EVENT_BUS.unregister(claim))
                .thenSucceed();
    }

    /** Swaps a block entity for a fresh one read from its own save, as a chunk reload does. */
    private static void reload(GameTestHelper helper, BlockPos at) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(at);
        CompoundTag tag = level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess());
        BlockState state = level.getBlockState(pos);
        level.removeBlockEntity(pos);
        level.setBlockEntity(net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos, state, tag, level.registryAccess()));
    }

    /** Spatial storage takes a projector without breaking it: its cells go, and the moved projector claims none of them. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void movedProjectorLeavesNothingBehind(GameTestHelper helper) {
        BlockPos pProj = new BlockPos(5, 3, 2), pMoved = new BlockPos(2, 6, 2);
        helper.setBlock(pProj.north(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(new BlockPos(5, 3, 6), Blocks.STONE.defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        helper.assertTrue(AHBlocks.HARDLIGHT_TILE.get().defaultBlockState().is(AETags.SPATIAL_BLACKLIST)
                && AHBlocks.HARDLIGHT_BARRIER.get().defaultBlockState().is(AETags.SPATIAL_BLACKLIST), "Spatial storage should leave projected cells");
        helper.runAfterDelay(40, () -> {
            helper.assertBlockPresent(AHBlocks.HARDLIGHT_TILE.get(), new BlockPos(5, 3, 5));
            ServerLevel level = helper.getLevel();
            BlockPos from = helper.absolutePos(pProj), to = helper.absolutePos(pMoved);
            BlockState state = level.getBlockState(from);
            CompoundTag tag = level.getBlockEntity(from).saveWithFullMetadata(level.registryAccess());
            // The order of AE2's spatial move: the block entity goes first, so the block's own clean-up finds nothing.
            level.removeBlockEntity(from);
            level.setBlock(from, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(to, state, Block.UPDATE_ALL);
            level.removeBlockEntity(to);
            var moved = (BridgeProjectorBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(to, state, tag, level.registryAccess());
            helper.assertTrue(moved.getProjectedCount() == 0, "A moved projector should not list cells of its old place, got " + moved.getProjectedCells());
            level.setBlockEntity(moved);
        });
        helper.runAfterDelay(80, () -> {
            for (int z = 3; z <= 5; z++) {
                helper.assertBlockPresent(Blocks.AIR, new BlockPos(5, 3, z));
            }
            helper.succeed();
        });
    }

    /** An open door in the doorway is an opening the field cannot take, so the room is not shown as sealed. */
    @GameTest(template = "empty", timeoutTicks = 260)
    public static void roomSealReportsAnOpenDoor(GameTestHelper helper) {
        BuildTests.buildRoom(helper, true);
        BlockPos pProj = new BlockPos(3, 2, 3);
        helper.setBlock(new BlockPos(3, 2, 4), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH).setValue(DoorBlock.OPEN, true);
        ServerLevel level = helper.getLevel();
        BlockPos low = helper.absolutePos(new BlockPos(4, 2, 1));
        level.setBlock(low, door, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(low.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.UP));
        helper.runAfterDelay(5, () -> be(helper, pProj, BridgeProjectorBlockEntity.class).setMode(BridgeProjectorBlockEntity.Mode.ROOM_SEAL));
        helper.runAfterDelay(60, () -> {
            BridgeProjectorBlockEntity be = be(helper, pProj, BridgeProjectorBlockEntity.class);
            helper.assertTrue(be.getSeal() == RoomSeal.Seal.SEALED && be.getProjectedCount() == 1 && be.getUnfilledOpenings() == 2,
                    "The window should be filled and both door halves counted as open, got " + be.getSeal() + " " + be.getProjectedCells() + " " + be.getUnfilledOpenings());
            helper.assertTrue(be.getStatus() == BridgeProjectorBlockEntity.Status.OBSTRUCTED, "An open doorway should not read as active");
            level.setBlock(low, door.setValue(DoorBlock.OPEN, false), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            level.setBlock(low.above(), door.setValue(DoorBlock.OPEN, false).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        });
        helper.runAfterDelay(200, () -> {
            BridgeProjectorBlockEntity be = be(helper, pProj, BridgeProjectorBlockEntity.class);
            helper.assertTrue(be.getStatus() == BridgeProjectorBlockEntity.Status.ACTIVE && be.getUnfilledOpenings() == 0, "With the door shut the room is sealed");
            helper.succeed();
        });
    }

    /** Whoever places a machine owns it on the network, for every machine with a network node. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void placerOwnsEveryMachine(GameTestHelper helper) {
        ServerPlayer placer = player(helper, "machine_owner");
        List<Block> machines = List.of(AHBlocks.HARDLIGHT_EMITTER.get(), AHBlocks.FLUX_CONDUIT_LENS.get(), AHBlocks.HOLO_CORE.get(),
                AHBlocks.HOLO_PEDESTAL.get(), AHBlocks.GRID_HOLOTABLE.get(), AHBlocks.HOLO_SIGN.get(), AHBlocks.HOLO_GRID_PROJECTOR.get(),
                AHBlocks.BRIDGE_PROJECTOR.get());
        for (int i = 0; i < machines.size(); i++) {
            BlockPos at = new BlockPos(1 + (i % 4) * 2, 2, 2 + (i / 4) * 3);
            helper.setBlock(at, machines.get(i).defaultBlockState());
            BlockPos pos = helper.absolutePos(at);
            machines.get(i).setPlacedBy(helper.getLevel(), pos, helper.getBlockState(at), placer, new ItemStack(machines.get(i)));
        }
        helper.runAfterDelay(10, () -> {
            for (int i = 0; i < machines.size(); i++) {
                AbstractHardlightGridBE be = be(helper, new BlockPos(1 + (i % 4) * 2, 2, 2 + (i / 4) * 3), AbstractHardlightGridBE.class);
                helper.assertTrue(be.getMainNode().getNode() != null
                        && placer.getUUID().equals(be.getMainNode().getNode().getOwningPlayerProfileId()), machines.get(i) + " should belong to its placer");
            }
            helper.succeed();
        });
    }

    // ---- holotable

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void holotableColorsFollowTheLoad(GameTestHelper helper) {
        int[][] cases = {{0, 8, 0}, {5, 8, 0}, {6, 8, 1}, {7, 8, 1}, {8, 8, 2}, {32, 32, 2}, {24, 32, 1}, {1, 0, 0}, {5, Integer.MAX_VALUE, 0}};
        for (int[] c : cases) {
            int got = GridHolotableBlockEntity.loadTier(c[0], c[1]);
            helper.assertTrue(got == c[2], c[0] + " of " + c[1] + " channels should be tier " + c[2] + ", got " + got);
        }
        helper.assertTrue(GridHolotableBlockEntity.linkCapacity(0, 8) == 8 && GridHolotableBlockEntity.linkCapacity(32, 0) == 32
                && GridHolotableBlockEntity.linkCapacity(8, 32) == 8, "An end without channels should not limit a link");
        helper.succeed();
    }

    /** A network of more nodes than the map holds shows the nearest ones and says there are more. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void holotableShowsTheNearestNodes(GameTestHelper helper) {
        BlockPos pTable = new BlockPos(1, 2, 1);
        for (int x = 1; x <= 7; x++) {
            for (int y = 2; y <= 7; y++) {
                for (int z = 1; z <= 7; z++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (!p.equals(pTable)) helper.setBlock(p, AEBlocks.ENERGY_CELL.block().defaultBlockState());
                }
            }
        }
        helper.setBlock(new BlockPos(7, 7, 7), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pTable, AHBlocks.GRID_HOLOTABLE.get().defaultBlockState());
        helper.runAfterDelay(80, () -> {
            GridHolotableBlockEntity be = be(helper, pTable, GridHolotableBlockEntity.class);
            be.rescanGrid();
            helper.assertTrue(be.getNodeCount() == GridHolotableBlockEntity.MAX_NODES && be.hasMoreNodes(),
                    "The map should be full and say so, got " + be.getNodeCount());
            int[] nodes = be.getPackedNodes();
            double farthest = 0;
            for (int i = 0; i < nodes.length; i += 4) {
                farthest = Math.max(farthest, nodes[i] * nodes[i] + nodes[i + 1] * nodes[i + 1] + nodes[i + 2] * nodes[i + 2]);
            }
            int nearer = 0;
            for (int x = 0; x < 7; x++) for (int y = 0; y < 6; y++) for (int z = 0; z < 7; z++) if (x * x + y * y + z * z < farthest) nearer++;
            helper.assertTrue(nearer <= GridHolotableBlockEntity.MAX_NODES, "No nearer node should be left out for a far one");
            helper.succeed();
        });
    }

    // ---- windows

    private static int configSlot(AbstractContainerMenu menu, int which) {
        for (int i = 0; i < menu.slots.size(); i++) if (menu.slots.get(i) instanceof FakeSlot && which-- == 0) return i;
        throw new IllegalStateException("No config slot");
    }

    /** Two players in the same window work on the same slots, and a Memory Card carries the Grid Projector's slots. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void openWindowsShareTheirSlots(GameTestHelper helper) {
        BlockPos pGrid = new BlockPos(2, 2, 2), pOther = new BlockPos(4, 2, 2), pPedestal = new BlockPos(6, 2, 2), pCore = new BlockPos(8, 2, 2);
        helper.setBlock(pGrid, AHBlocks.HOLO_GRID_PROJECTOR.get().defaultBlockState());
        helper.setBlock(pOther, AHBlocks.HOLO_GRID_PROJECTOR.get().defaultBlockState());
        helper.setBlock(pPedestal, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        ServerPlayer a = player(helper, "window_a"), b = player(helper, "window_b");
        HoloGridProjectorBlockEntity grid = be(helper, pGrid, HoloGridProjectorBlockEntity.class);
        var gridA = new HoloGridProjectorMenu(HardlightUpgradeMenu.HOLO_GRID_PROJECTOR.get(), 1, a.getInventory(), grid);
        var gridB = new HoloGridProjectorMenu(HardlightUpgradeMenu.HOLO_GRID_PROJECTOR.get(), 1, b.getInventory(), grid);
        gridA.getSlot(configSlot(gridA, 0)).set(new ItemStack(Items.DIAMOND));
        gridB.getSlot(configSlot(gridB, 3)).set(new ItemStack(Items.EMERALD));
        AEKey diamond = AEItemKey.of(Items.DIAMOND), emerald = AEItemKey.of(Items.EMERALD);
        helper.assertTrue(grid.getFilter().equals(List.of(diamond, emerald)), "Both players' picks should stay, got " + grid.getFilter());
        helper.assertTrue(gridB.getSlot(configSlot(gridB, 0)).hasItem(), "One window should show what the other set");
        ServerLevel level = helper.getLevel();
        var copy = new HoloGridProjectorBlockEntity(grid.getBlockPos(), grid.getBlockState());
        copy.loadWithComponents(grid.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        helper.assertTrue(diamond.equals(copy.getConfig().getKey(0)) && copy.getConfig().getKey(1) == null && emerald.equals(copy.getConfig().getKey(3)),
                "Each stack should come back in its own slot");
        ItemStack card = AEItems.MEMORY_CARD.stack();
        a.setShiftKeyDown(true);
        MemoryCards.use(level, helper.absolutePos(pGrid), a, card);
        a.setShiftKeyDown(false);
        MemoryCards.use(level, helper.absolutePos(pOther), a, card);
        helper.assertTrue(be(helper, pOther, HoloGridProjectorBlockEntity.class).getFilter().equals(List.of(diamond, emerald)),
                "A Memory Card should copy the slots");

        HoloPedestalBlockEntity pedestal = be(helper, pPedestal, HoloPedestalBlockEntity.class);
        var pedA = new HoloPedestalMenu(HardlightUpgradeMenu.HOLO_PEDESTAL.get(), 1, a.getInventory(), pedestal);
        var pedB = new HoloPedestalMenu(HardlightUpgradeMenu.HOLO_PEDESTAL.get(), 1, b.getInventory(), pedestal);
        pedA.getSlot(configSlot(pedA, 0)).set(new ItemStack(Items.DIAMOND));
        pedB.broadcastChanges();
        helper.assertTrue(pedB.getSlot(configSlot(pedB, 0)).hasItem(), "The second pedestal window should follow the first");
        pedestal.setDisplayItemDirect(ItemStack.EMPTY);
        pedA.broadcastChanges();
        helper.assertTrue(!pedA.getSlot(configSlot(pedA, 0)).hasItem() && pedestal.getConfiguredKey() == null, "A cleared pedestal should clear the slot");

        HoloCoreBlockEntity core = be(helper, pCore, HoloCoreBlockEntity.class);
        var coreA = new HoloCoreUpgradeMenu(HardlightUpgradeMenu.HOLO_CORE.get(), 1, a.getInventory(), core);
        var coreB = new HoloCoreUpgradeMenu(HardlightUpgradeMenu.HOLO_CORE.get(), 1, b.getInventory(), core);
        coreA.getSlot(configSlot(coreA, 0)).set(new ItemStack(Items.DIAMOND));
        coreB.broadcastChanges();
        helper.assertTrue(coreB.getSlot(configSlot(coreB, 0)).hasItem() && core.getShowcaseStack().is(Items.DIAMOND), "The second core window should follow the first");
        helper.succeed();
    }

    // ---- crafting display

    private static String jobState(HoloCoreBlockEntity core) {
        StringBuilder out = new StringBuilder("core online " + core.getMainNode().isOnline() + ", shows " + core.getActiveOutput() + ", CPUs");
        for (ICraftingCPU cpu : core.getMainNode().getGrid().getCraftingService().getCpus()) {
            var status = cpu.getJobStatus();
            out.append(cpu.isBusy() ? " busy with " + (status == null ? "nothing" : status.crafting()) : " idle");
        }
        return out.toString();
    }

    /** A canceled job leaves the hologram without a finished item. A job that ends well leaves its item. */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void canceledCraftIsNotShownAsFinished(GameTestHelper helper) {
        BlockPos pChest = new BlockPos(3, 2, 2), pCpu = new BlockPos(4, 2, 2), pProvider = new BlockPos(5, 2, 2), pCore = new BlockPos(2, 2, 2);
        helper.setBlock(new BlockPos(1, 2, 2), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pChest, AEBlocks.ME_CHEST.block().defaultBlockState());
        helper.setBlock(pProvider, AEBlocks.PATTERN_PROVIDER.block().defaultBlockState());
        helper.setBlock(pCpu, AEBlocks.CRAFTING_STORAGE_1K.block().defaultBlockState());
        // Takes the ingredients, so the job waits for its diamond.
        helper.setBlock(new BlockPos(6, 2, 2), Blocks.BARREL.defaultBlockState());
        AEItemKey cobble = AEItemKey.of(Items.COBBLESTONE), diamond = AEItemKey.of(Items.DIAMOND);
        List<Future<ICraftingPlan>> plans = new ArrayList<>();
        java.util.Map<Integer, Runnable> steps = new java.util.HashMap<>();
        Runnable plan = () -> {
            IGrid grid = be(helper, pCore, HoloCoreBlockEntity.class).getMainNode().getGrid();
            IActionSource source = IActionSource.ofMachine(be(helper, pCore, HoloCoreBlockEntity.class));
            plans.add(grid.getCraftingService().beginCraftingCalculation(helper.getLevel(), () -> source, diamond, 1, CalculationStrategy.REPORT_MISSING_ITEMS));
        };
        Runnable submit = () -> {
            HoloCoreBlockEntity core = be(helper, pCore, HoloCoreBlockEntity.class);
            try {
                var result = core.getMainNode().getGrid().getCraftingService().submitJob(plans.get(plans.size() - 1).get(), null, null, false, IActionSource.ofMachine(core));
                helper.assertTrue(result.successful(), "The job should start, got " + result.errorCode());
            } catch (InterruptedException | java.util.concurrent.ExecutionException e) {
                throw new IllegalStateException(e);
            }
        };
        steps.put(20, () -> {
            be(helper, pChest, MEChestBlockEntity.class).setCell(AEItems.ITEM_CELL_1K.stack());
            be(helper, pProvider, PatternProviderBlockEntity.class).getLogic().getPatternInv().addItems(HardlightTestCompat.processingPattern(Items.COBBLESTONE, Items.DIAMOND));
        });
        steps.put(60, () -> {
            be(helper, pCore, HoloCoreBlockEntity.class).getMainNode().getGrid().getStorageService().getInventory()
                    .insert(cobble, 10, Actionable.MODULATE, IActionSource.empty());
        });
        steps.put(80, plan);
        steps.put(100, submit);
        steps.put(120, () -> {
            HoloCoreBlockEntity core = be(helper, pCore, HoloCoreBlockEntity.class);
            helper.assertTrue(core.getActiveOutput().is(Items.DIAMOND), "The core should show the job, " + jobState(core));
            // Canceled at a terminal, not in the core's own window.
            for (ICraftingCPU cpu : core.getMainNode().getGrid().getCraftingService().getCpus()) cpu.cancelJob();
        });
        steps.put(140, () -> {
            HoloCoreBlockEntity core = be(helper, pCore, HoloCoreBlockEntity.class);
            helper.assertTrue(core.getActiveOutput().isEmpty() && core.getStasisStack().isEmpty(), "A canceled job should not count as finished, got " + core.getStasisStack());
            plan.run();
        });
        steps.put(160, submit);
        steps.put(190, () -> {
            HoloCoreBlockEntity core = be(helper, pCore, HoloCoreBlockEntity.class);
            helper.assertTrue(core.getActiveOutput().is(Items.DIAMOND), "The core should show the second job, " + jobState(core));
            core.getMainNode().getGrid().getStorageService().getInventory().insert(diamond, 1, Actionable.MODULATE, IActionSource.ofMachine(core));
        });
        steps.put(210, () -> {
            HoloCoreBlockEntity core = be(helper, pCore, HoloCoreBlockEntity.class);
            helper.assertTrue(core.getStasisStack().is(Items.DIAMOND) && core.isHoldingFinished(), "A finished job should leave its item in the hologram");
            helper.succeed();
        });
        // The steps wait while AE2 works out a plan. It needs server ticks for that, so blocking on it can hang the server.
        // A test server runs hundreds of ticks before a busy PC starts AE2's thread, so each waiting tick gives it up to 50 ms.
        int[] tick = {0};
        helper.onEachTick(() -> {
            if (!plans.isEmpty() && !plans.get(plans.size() - 1).isDone()) {
                try {
                    plans.get(plans.size() - 1).get(50, java.util.concurrent.TimeUnit.MILLISECONDS);
                } catch (java.util.concurrent.TimeoutException | java.util.concurrent.ExecutionException e) {
                    // Still planning, or failed. A failure is reported by the submit step.
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                return;
            }
            Runnable step = steps.get(++tick[0]);
            if (step != null) step.run();
        });
    }

    /** A finished craft gives the hologram back to the set display item after ten seconds, and stays in its slot. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void displayItemReturnsAfterAFinish(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        HoloCoreBlockEntity core = be(helper, pCore, HoloCoreBlockEntity.class);
        ServerLevel level = helper.getLevel();
        core.setShowcase(new ItemStack(Items.NETHER_STAR));
        for (int age : new int[]{0, HoloCoreBlockEntity.FINISHED_SHOW_TICKS + 1}) {
            CompoundTag tag = core.saveWithoutMetadata(level.registryAccess());
            tag.put("StasisStack", new ItemStack(Items.DIAMOND).save(level.registryAccess()));
            tag.putLong("FinishedTick", level.getGameTime() - age);
            core.loadWithComponents(tag, level.registryAccess());
            helper.assertTrue(core.getShownStack().is(age == 0 ? Items.DIAMOND : Items.NETHER_STAR), age + " ticks after a finish the core shows " + core.getShownStack());
            helper.assertTrue(core.getStasisStack().is(Items.DIAMOND), "The finished item should stay in its slot");
        }
        core.setShowcase(ItemStack.EMPTY);
        helper.assertTrue(core.getShownStack().is(Items.DIAMOND), "With no display item the finished one stays up");
        helper.succeed();
    }

    // ---- pedestal

    /** A creative left-click takes the shown item and leaves the pedestal. Without power it shows nothing and breaks as any block. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void creativeClickSparesAPedestal(GameTestHelper helper) {
        BlockPos pPower = new BlockPos(1, 2, 2), pChest = new BlockPos(2, 2, 2), pPedestal = new BlockPos(3, 2, 2);
        helper.setBlock(pPower, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pChest, AEBlocks.ME_CHEST.block().defaultBlockState());
        helper.setBlock(pPedestal, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        ServerPlayer player = player(helper, "pedestal_test");
        helper.runAfterDelay(5, () -> be(helper, pChest, MEChestBlockEntity.class).setCell(AEItems.ITEM_CELL_1K.stack()));
        helper.runAfterDelay(50, () -> {
            HoloPedestalBlockEntity be = be(helper, pPedestal, HoloPedestalBlockEntity.class);
            be.getMainNode().getGrid().getStorageService().getInventory().insert(AEItemKey.of(Items.DIAMOND), 5, Actionable.MODULATE, IActionSource.empty());
            player.setGameMode(GameType.CREATIVE);
            helper.assertFalse(leftClick(helper, player, pPedestal).isCanceled(), "An empty pedestal should break in creative");
            be.setDisplayItemDirect(new ItemStack(Items.DIAMOND));
        });
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(be(helper, pPedestal, HoloPedestalBlockEntity.class).isShowing(), "A powered pedestal should show its item");
            helper.assertTrue(leftClick(helper, player, pPedestal).isCanceled(), "A creative click on a shown item should not break the pedestal");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 5, "The click should take the items");
            player.setGameMode(GameType.SURVIVAL);
            helper.assertFalse(leftClick(helper, player, pPedestal).isCanceled(), "In survival the pedestal still mines");
            player.setGameMode(GameType.CREATIVE);
            helper.setBlock(pPower, Blocks.AIR.defaultBlockState());
        });
        helper.runAfterDelay(150, () -> {
            helper.assertFalse(be(helper, pPedestal, HoloPedestalBlockEntity.class).isShowing(), "A pedestal without power should show nothing");
            helper.assertFalse(leftClick(helper, player, pPedestal).isCanceled(), "A dark pedestal should break in creative");
            helper.succeed();
        });
    }

    /** A creative left-click takes nothing where the player may not build, as on AE2's monitors. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void pedestalKeepsItemsWherePlayersMayNotBuild(GameTestHelper helper) {
        BlockPos pPower = new BlockPos(1, 2, 2), pChest = new BlockPos(2, 2, 2), pPedestal = new BlockPos(3, 2, 2);
        helper.setBlock(pPower, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pChest, AEBlocks.ME_CHEST.block().defaultBlockState());
        helper.setBlock(pPedestal, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        ServerPlayer player = player(helper, "pedestal_guest");
        helper.runAfterDelay(5, () -> be(helper, pChest, MEChestBlockEntity.class).setCell(AEItems.ITEM_CELL_1K.stack()));
        helper.runAfterDelay(50, () -> {
            HoloPedestalBlockEntity be = be(helper, pPedestal, HoloPedestalBlockEntity.class);
            be.getMainNode().getGrid().getStorageService().getInventory().insert(AEItemKey.of(Items.DIAMOND), 5, Actionable.MODULATE, IActionSource.empty());
            player.setGameMode(GameType.CREATIVE);
            be.setDisplayItemDirect(new ItemStack(Items.DIAMOND));
        });
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(be(helper, pPedestal, HoloPedestalBlockEntity.class).isShowing(), "A powered pedestal should show its item");
            // Outside the world border no player may touch a block. The border is back before the tick ends.
            var border = helper.getLevel().getWorldBorder();
            BlockPos at = helper.absolutePos(pPedestal);
            double x = border.getCenterX(), z = border.getCenterZ(), size = border.getSize();
            try {
                border.setCenter(at.getX() + 1000, at.getZ() + 1000);
                border.setSize(10);
                helper.assertFalse(helper.getLevel().mayInteract(player, at), "The pedestal should be out of bounds here");
                helper.assertTrue(leftClick(helper, player, pPedestal).isCanceled(), "The click should still spare the pedestal");
            } finally {
                border.setCenter(x, z);
                border.setSize(size);
            }
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0, "A player who may not build here should get nothing");
            leftClick(helper, player, pPedestal);
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 5, "With building rights the click takes the items");
            helper.succeed();
        });
    }

    private static PlayerInteractEvent.LeftClickBlock leftClick(GameTestHelper helper, ServerPlayer player, BlockPos at) {
        var event = new PlayerInteractEvent.LeftClickBlock(player, helper.absolutePos(at), Direction.NORTH, PlayerInteractEvent.LeftClickBlock.Action.START);
        NeoForge.EVENT_BUS.post(event);
        return event;
    }

    // ---- items

    /** A linker bound to a block in an unloaded chunk says so and stays bound. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void linkerKeepsAnUnloadedSource(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        ServerLevel level = helper.getLevel();
        BlockPos far = new BlockPos(28_000_000, 70, 28_000_000);
        helper.assertTrue(OpticLinkerItem.checkLink(level, far, helper.absolutePos(pCore)) == OpticLinkerItem.LinkCheck.SOURCE_UNLOADED,
                "A source in an unloaded chunk is not gone");
        ItemStack linker = new ItemStack(AHItems.OPTIC_LINKER.get());
        linker.set(AHDataComponents.BOUND_ORIGIN, GlobalPos.of(level.dimension(), far));
        linker.getItem().useOn(clickOn(helper, player(helper, "linker_test"), pCore, linker));
        helper.assertTrue(linker.has(AHDataComponents.BOUND_ORIGIN), "The linker should stay bound");
        helper.succeed();
    }

    /** A theme card fails on a plain block, so the game does not go on to use it in the air. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void themeCardFailsOnPlainBlocks(GameTestHelper helper) {
        BlockPos pStone = new BlockPos(2, 2, 2);
        helper.setBlock(pStone, Blocks.STONE.defaultBlockState());
        ItemStack card = new ItemStack(AHItems.PRISM_DYE_CARD.get());
        var ctx = clickOn(helper, player(helper, "card_test"), pStone, card);
        var before = PrismDyeCardItem.getThemeId(card);
        helper.assertTrue(card.getItem().onItemUseFirst(card, ctx) == InteractionResult.PASS, "The block's own window should still get the click");
        helper.assertTrue(card.getItem().useOn(ctx) == InteractionResult.FAIL, "A plain block should fail the click, as with a Color Applicator");
        helper.assertTrue(before.equals(PrismDyeCardItem.getThemeId(card)), "The theme should not step");
        helper.succeed();
    }

    /** A spectator's click changes nothing: no Memory Card copy or paste and no window from an upgrade card. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void spectatorsOnlyLook(GameTestHelper helper) {
        BlockPos pProj = new BlockPos(2, 2, 2);
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState());
        ServerPlayer player = player(helper, "spectator_test");
        player.setGameMode(GameType.SPECTATOR);
        for (ItemStack held : List.of(AEItems.MEMORY_CARD.stack(), AEItems.CAPACITY_CARD.stack())) {
            ItemStack before = held.copy();
            for (boolean sneak : new boolean[]{true, false}) {
                player.setShiftKeyDown(sneak);
                player.setItemInHand(InteractionHand.MAIN_HAND, held);
                BlockPos pos = helper.absolutePos(pProj);
                var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
                NeoForge.EVENT_BUS.post(event);
                helper.assertTrue(!event.isCanceled() && ItemStack.matches(before, held) && player.containerMenu == player.inventoryMenu,
                        "A spectator's click with " + before + " should do nothing");
            }
        }
        player.setShiftKeyDown(false);
        player.setGameMode(GameType.SURVIVAL);
        helper.succeed();
    }

    /** Every recipe of the mod shows up in the recipe book once a key ingredient is found. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void everyRecipeUnlocks(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        int found = 0;
        for (var recipe : server.getRecipeManager().getRecipes()) {
            if (!recipe.id().getNamespace().equals(AppliedHardlightMod.MOD_ID)) continue;
            var advancement = server.getAdvancements().get(AppliedHardlightMod.id("recipes/" + recipe.id().getPath()));
            helper.assertTrue(advancement != null && advancement.value().rewards().recipes().contains(recipe.id()), recipe.id() + " should have an unlock");
            found++;
        }
        helper.assertTrue(found == 11, "Expected 11 recipes, got " + found);
        helper.succeed();
    }

    // ---- power and holograms

    /** The beam goes dark when the network loses power and lights again when power returns; the link itself stays. */
    @GameTest(template = "empty", timeoutTicks = 260)
    public static void beamGoesDarkWithoutPower(GameTestHelper helper) {
        BlockPos pCell = new BlockPos(1, 2, 1);
        BlockPos pA = new BlockPos(1, 2, 2);
        BlockPos pB = new BlockPos(1, 2, 6);
        helper.setBlock(pCell, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pA, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.setBlock(pB, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.runAfterDelay(10, () -> be(helper, pA, HardlightEmitterBlockEntity.class).setNextHopPos(helper.absolutePos(pB)));
        helper.runAfterDelay(90, () -> {
            helper.assertTrue(be(helper, pA, HardlightEmitterBlockEntity.class).isBeamLit(), "A linked beam on a powered network should be lit");
            helper.setBlock(pCell, Blocks.AIR.defaultBlockState());
        });
        helper.runAfterDelay(120, () -> {
            HardlightEmitterBlockEntity a = be(helper, pA, HardlightEmitterBlockEntity.class);
            helper.assertTrue(!a.isBeamLit(), "The beam should be dark without power");
            helper.assertTrue(a.isBeamActive() && a.getResolvedPath().size() == 2, "The link should stay while the power is out");
            helper.assertTrue(!a.getUpdateTag(helper.getLevel().registryAccess()).getBoolean("BeamPowered"), "Players should be told the beam is dark");
            helper.setBlock(pCell, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        });
        helper.runAfterDelay(210, () -> {
            helper.assertTrue(be(helper, pA, HardlightEmitterBlockEntity.class).isBeamLit(), "The beam should light again with the power back");
            helper.succeed();
        });
    }

    private static void assertCells(GameTestHelper helper, List<BlockPos> cells, String when) {
        for (BlockPos cell : cells) {
            helper.assertTrue(helper.getLevel().getBlockState(cell).is(AHBlocks.HARDLIGHT_TILE.get()), "The bridge should stay up " + when + ", but " + cell + " is gone");
        }
    }

    /** Putting a card in or taking one out never drops the walkway under a player, not even for a moment. */
    @GameTest(template = "empty", timeoutTicks = 140)
    public static void bridgeStaysUpWhenCardsChange(GameTestHelper helper) {
        BlockPos pProj = new BlockPos(5, 2, 2);
        helper.setBlock(new BlockPos(5, 2, 1), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pProj, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
        List<BlockPos> middle = new ArrayList<>();
        helper.runAfterDelay(50, () -> {
            BridgeProjectorBlockEntity be = be(helper, pProj, BridgeProjectorBlockEntity.class);
            middle.addAll(be.getProjectedCells());
            helper.assertTrue(middle.size() >= 3, "The walkway should be out before the test, got " + middle.size());
            helper.assertTrue(be.getUpgrades().insertItem(0, AEItems.CAPACITY_CARD.stack(), false).isEmpty(), "A Capacity Card should fit");
            assertCells(helper, middle, "as a Capacity Card goes in");
            helper.assertTrue(be.getUpgrades().insertItem(1, AEItems.REDSTONE_CARD.stack(), false).isEmpty(), "A Redstone Card should fit");
            assertCells(helper, middle, "as a Redstone Card goes in");
        });
        // Every tick after a change is checked too, so a drop that fills itself again still fails.
        for (int t = 51; t <= 110; t++) helper.runAfterDelay(t, () -> assertCells(helper, middle, "after a card change"));
        helper.runAfterDelay(80, () -> {
            BridgeProjectorBlockEntity be = be(helper, pProj, BridgeProjectorBlockEntity.class);
            helper.assertTrue(be.getProjectedCount() >= middle.size() * 3, "One Capacity Card should make the walkway three wide, got " + be.getProjectedCount());
            be.getUpgrades().extractItem(1, 1, false);
            assertCells(helper, middle, "as the Redstone Card comes out");
            be.getUpgrades().extractItem(0, 1, false);
            assertCells(helper, middle, "as the Capacity Card comes out");
        });
        helper.runAfterDelay(112, () -> {
            int left = be(helper, pProj, BridgeProjectorBlockEntity.class).getProjectedCount();
            helper.assertTrue(left == middle.size(), "Only the side rows should go with the card, got " + left + " cells for " + middle.size());
            helper.succeed();
        });
    }

    private static void assertInside(GameTestHelper helper, AABB box, double x, double y, double z, String what) {
        double e = 1.0E-6;
        helper.assertTrue(x >= box.minX - e && x <= box.maxX + e && y >= box.minY - e && y <= box.maxY + e && z >= box.minZ - e && z <= box.maxZ + e,
                what + " at " + x + ", " + y + ", " + z + " is outside the box it is drawn from");
    }

    /** Checks a flat or square shape around a point: half the width to each side, half the height up and down. */
    private static void assertInsideShape(GameTestHelper helper, AABB box, double y, double halfWidth, double halfHeight, String what) {
        for (int side = -1; side <= 1; side += 2) {
            assertInside(helper, box, 0.5 + side * halfWidth, y + side * halfHeight, 0.5 + side * halfWidth, what);
            assertInside(helper, box, 0.5 - side * halfWidth, y + side * halfHeight, 0.5 + side * halfWidth, what);
        }
    }

    /** Every hologram stays inside the box the game uses to decide whether to draw it, so none vanishes at the screen edge. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void hologramsFitTheirDrawBoxes(GameTestHelper helper) {
        BlockPos o = BlockPos.ZERO;
        double scale = HoloBounds.MAP_SCALE * HoloBounds.MAX_MAP_ZOOM;
        assertInsideShape(helper, HoloBounds.holotable(o), HoloBounds.MAP_Y, HoloBounds.MAX_MAP_RADIUS * scale + HoloBounds.mapNodeHalf(scale),
                HoloBounds.MAX_MAP_RADIUS * scale + HoloBounds.mapNodeHalf(scale), "The farthest map node");
        // A header of 300 pixels and a label of 100 pixels leave room for longer languages. Text is 10 pixels tall.
        assertInsideShape(helper, HoloBounds.holotable(o), HoloBounds.MAP_HEADER_Y, 150 * HoloBounds.MAP_HEADER_SCALE, 10 * HoloBounds.MAP_HEADER_SCALE, "The map header");
        double text = HoloBounds.PEDESTAL_LABEL_SCALE * HoloBounds.MAX_PEDESTAL_TEXT;
        assertInsideShape(helper, HoloBounds.pedestal(o), HoloBounds.PEDESTAL_LABEL_Y, 50 * text, HoloBounds.BOB, "The pedestal label");
        assertInsideShape(helper, HoloBounds.lens(o), 0.5, HoloBounds.LENS_PIXEL_REACH, 0, "The lens pulse");
        assertInsideShape(helper, HoloBounds.lens(o), 0.5, 0, HoloBounds.LENS_PIXEL_REACH, "The sideways lens pulse");
        assertInsideShape(helper, HoloBounds.mirror(o), HoloBounds.MIRROR_RING_Y, HoloBounds.MIRROR_RING, HoloBounds.MIRROR_RING + HoloBounds.BOB, "The mirror ring");
        helper.succeed();
    }

    /** The words drawn on holograms come from the language file. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void hologramWordsAreTranslated(GameTestHelper helper) {
        String lang;
        try (var in = AppliedHardlightMod.class.getResourceAsStream("/assets/appliedhardlight/lang/en_us.json")) {
            lang = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        for (String key : List.of("craft", "craft_only", "stock_craftable", "map_header")) {
            helper.assertTrue(lang.contains("\"gui.appliedhardlight.hologram." + key + "\""), "The language file should have the hologram word " + key);
        }
        helper.succeed();
    }
}

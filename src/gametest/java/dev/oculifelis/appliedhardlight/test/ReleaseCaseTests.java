package dev.oculifelis.appliedhardlight.test;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What falls out of a broken machine, patterns with a fluid in them, and very large Holo Sign walls. */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class ReleaseCaseTests {
    private static final BlockPos CELL = new BlockPos(1, 2, 2);
    private static final BlockPos CORE = new BlockPos(2, 2, 2);
    private static final BlockPos CHEST = new BlockPos(3, 2, 2);

    private static HoloCoreBlockEntity core(GameTestHelper helper) {
        return (HoloCoreBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(CORE));
    }

    /** Breaks the block and hands back everything that fell, by item. A wrapped fluid counts as the item it is. */
    private static Map<Item, Integer> breakBlock(GameTestHelper helper, BlockPos at) {
        BlockPos pos = helper.absolutePos(at);
        AABB near = new AABB(pos).inflate(2);
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, near).forEach(ItemEntity::discard);
        helper.getLevel().destroyBlock(pos, true);
        Map<Item, Integer> out = new HashMap<>();
        for (ItemEntity e : helper.getLevel().getEntitiesOfClass(ItemEntity.class, near)) {
            out.merge(e.getItem().getItem(), e.getItem().getCount(), Integer::sum);
            e.discard();
        }
        return out;
    }

    private static Map<Item, Integer> chest(GameTestHelper helper) {
        ChestBlockEntity chest = (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(CHEST));
        Map<Item, Integer> out = new HashMap<>();
        for (int i = 0; i < chest.getContainerSize(); i++) {
            ItemStack s = chest.getItem(i);
            if (!s.isEmpty()) out.merge(s.getItem(), s.getCount(), Integer::sum);
        }
        return out;
    }

    /** Every machine drops itself once and each upgrade card inside it once, and nothing else. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void brokenMachinesDropBlockAndCards(GameTestHelper helper) {
        List<Block> machines = List.of(AHBlocks.HARDLIGHT_EMITTER.get(), AHBlocks.FLUIX_MIRROR.get(), AHBlocks.HOLO_CORE.get(),
                AHBlocks.HOLO_PEDESTAL.get(), AHBlocks.BRIDGE_PROJECTOR.get(), AHBlocks.GRID_HOLOTABLE.get(),
                AHBlocks.FLUX_CONDUIT_LENS.get(), AHBlocks.HOLO_SIGN.get(), AHBlocks.HOLO_GRID_PROJECTOR.get());
        int carded = 0;
        for (Block machine : machines) {
            helper.setBlock(CORE, machine.defaultBlockState());
            Map<Item, Integer> want = new HashMap<>();
            want.put(machine.asItem(), 1);
            if (helper.getLevel().getBlockEntity(helper.absolutePos(CORE)) instanceof IUpgradeableObject host && host.getUpgrades().size() > 0) {
                IUpgradeInventory cards = host.getUpgrades();
                for (ItemStack card : List.of(AEItems.REDSTONE_CARD.stack(), AEItems.CAPACITY_CARD.stack(), AEItems.SPEED_CARD.stack())) {
                    while (cards.addItems(card.copy()).isEmpty()) want.merge(card.getItem(), 1, Integer::sum);
                }
                helper.assertTrue(want.size() > 1, machine + " should take a card");
                carded++;
            }
            Map<Item, Integer> got = breakBlock(helper, CORE);
            helper.assertTrue(got.equals(want), machine + " should drop " + want + ", got " + got);
        }
        helper.assertTrue(carded >= 3, "Emitter, Core and projector take cards, got " + carded);
        helper.succeed();
    }

    private static void push(GameTestHelper helper, IPatternDetails details, boolean fluid) {
        HoloCoreBlockEntity core = core(helper);
        core.getUpgrades().addItems(AEItems.SPEED_CARD.stack(4));
        KeyCounter[] table = new KeyCounter[details.getInputs().length];
        boolean sawFluid = false;
        for (int i = 0; i < table.length; i++) {
            table[i] = new KeyCounter();
            var input = details.getInputs()[i];
            GenericStack first = input.getPossibleInputs()[0];
            sawFluid |= first.what() instanceof AEFluidKey;
            table[i].add(first.what(), first.amount() * input.getMultiplier());
        }
        helper.assertTrue(sawFluid == fluid, "The pattern should " + (fluid ? "ask for water" : "ask for the bucket"));
        helper.assertTrue(core.pushPattern(details, table, Direction.EAST), "The Core should take the pattern");
    }

    private static void placeCore(GameTestHelper helper, boolean chest) {
        helper.setBlock(CELL, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(CORE, AHBlocks.HOLO_CORE.get().defaultBlockState());
        if (chest) helper.setBlock(CHEST, Blocks.CHEST.defaultBlockState());
    }

    private static void crafts(GameTestHelper helper, boolean fluid, Map<Item, Integer> want) {
        placeCore(helper, true);
        helper.runAfterDelay(20, () -> push(helper, HardlightTestCompat.wetSpongePattern(helper.getLevel(), fluid), fluid));
        helper.runAfterDelay(50, () -> {
            helper.assertFalse(core(helper).isCrafting(), "The Core should be done");
            helper.assertTrue(chest(helper).equals(want), "The chest should hold " + want + ", got " + chest(helper));
            helper.succeed();
        });
    }

    /** Water straight from the network leaves no bucket behind, as in a Molecular Assembler. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void coreCraftsWithFluidInsteadOfBucket(GameTestHelper helper) {
        crafts(helper, true, Map.of(Items.WET_SPONGE, 1));
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void coreHandsBackEmptyBucket(GameTestHelper helper) {
        crafts(helper, false, Map.of(Items.WET_SPONGE, 1, Items.BUCKET, 1));
    }

    /** A Core broken or taken with the wrench during a craft with a fluid gives the items back, never AE2's wrapped fluid. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void coreBrokenWithFluidDropsNoWrappedFluid(GameTestHelper helper) {
        placeCore(helper, false);
        helper.runAfterDelay(20, () -> {
            IPatternDetails details = HardlightTestCompat.wetSpongePattern(helper.getLevel(), true);
            push(helper, details, true);
            List<ItemStack> taken = core(helper).takeWrenchContents();
            for (ItemStack s : taken) {
                helper.assertTrue(GenericStack.unwrapItemStack(s) == null, "The wrench should not hand out a wrapped fluid, got " + taken);
            }
            helper.assertTrue(taken.stream().anyMatch(s -> s.is(Items.SPONGE)), "The wrench should hand back the sponge, got " + taken);
        });
        helper.runAfterDelay(25, () -> {
            push(helper, HardlightTestCompat.wetSpongePattern(helper.getLevel(), true), true);
            Map<Item, Integer> want = Map.of(AHBlocks.HOLO_CORE.get().asItem(), 1, AEItems.SPEED_CARD.asItem(), 4, Items.SPONGE, 1);
            Map<Item, Integer> got = breakBlock(helper, CORE);
            helper.assertTrue(got.equals(want), "The broken Core should drop " + want + ", got " + got);
            helper.succeed();
        });
    }

    /** Breaking a Core that holds a finished craft must not use up the result kept in the provider's pattern. */
    @GameTest(template = "empty", timeoutTicks = 140)
    public static void coreBrokenWithResultKeepsPatternUsable(GameTestHelper helper) {
        placeCore(helper, false);
        IPatternDetails details = HardlightTestCompat.wetSpongePattern(helper.getLevel(), false);
        Map<Item, Integer> want = Map.of(AHBlocks.HOLO_CORE.get().asItem(), 1, AEItems.SPEED_CARD.asItem(), 4,
                Items.WET_SPONGE, 1, Items.BUCKET, 1);
        helper.runAfterDelay(20, () -> push(helper, details, false));
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(core(helper).getHeldOutputCount() == 2, "The result and the bucket should wait in the Core");
            Map<Item, Integer> got = breakBlock(helper, CORE);
            helper.assertTrue(got.equals(want), "The broken Core should drop " + want + ", got " + got);
            placeCore(helper, true);
        });
        helper.runAfterDelay(75, () -> push(helper, details, false));
        helper.runAfterDelay(105, () -> {
            Map<Item, Integer> again = Map.of(Items.WET_SPONGE, 1, Items.BUCKET, 1);
            helper.assertTrue(chest(helper).equals(again), "The same pattern should craft again to " + again + ", got " + chest(helper));
            helper.succeed();
        });
    }

    private static final int WALL_WIDTH = 10;
    private static final int WALL_HEIGHT = 30;

    /** 300 joined panels are one screen: its rectangles cover each panel once, and all agree on the size and order. */
    @GameTest(template = "empty", timeoutTicks = 140)
    public static void largeSignWallIsOneScreen(GameTestHelper helper) {
        BlockPos low = new BlockPos(1, 2, 2);
        for (int x = 0; x < WALL_WIDTH; x++) {
            for (int y = 0; y < WALL_HEIGHT; y++) {
                helper.getLevel().setBlockAndUpdate(helper.absolutePos(low.offset(x, y, 0)),
                        AHBlocks.HOLO_SIGN.get().defaultBlockState().setValue(HoloSignBlock.FACING, Direction.NORTH));
            }
        }
        helper.runAfterDelay(60, () -> {
            String fault = wallFault(helper, low, WALL_WIDTH * WALL_HEIGHT);
            // A panel taken out of the middle leaves one screen with a hole.
            helper.getLevel().removeBlock(helper.absolutePos(low.offset(5, 15, 0)), false);
            if (fault != null) {
                clearWall(helper, low);
                helper.fail(fault);
            }
        });
        helper.runAfterDelay(110, () -> {
            String fault = wallFault(helper, low, WALL_WIDTH * WALL_HEIGHT - 1);
            clearWall(helper, low);
            helper.assertTrue(fault == null, "With a hole: " + fault);
            helper.succeed();
        });
    }

    private static void clearWall(GameTestHelper helper, BlockPos low) {
        for (int x = 0; x < WALL_WIDTH; x++) {
            for (int y = 0; y < WALL_HEIGHT; y++) helper.getLevel().removeBlock(helper.absolutePos(low.offset(x, y, 0)), false);
        }
    }

    private static String wallFault(GameTestHelper helper, BlockPos low, int panels) {
        Map<BlockPos, Integer> covered = new HashMap<>();
        Set<Integer> totals = new HashSet<>();
        Set<Integer> order = new HashSet<>();
        int bars = 0;
        Direction right = HoloSignBlock.right(Direction.NORTH);
        for (int x = 0; x < WALL_WIDTH; x++) {
            for (int y = 0; y < WALL_HEIGHT; y++) {
                BlockPos at = helper.absolutePos(low.offset(x, y, 0));
                if (!(helper.getLevel().getBlockEntity(at) instanceof HoloSignBlockEntity sign) || !sign.isScreenOrigin()) continue;
                totals.add(sign.getScreenTotal());
                if (sign.hasPageBar()) bars++;
                for (int v = 0; v < sign.getScreenHeight(); v++) {
                    for (int u = 0; u < sign.getScreenWidth(); u++) {
                        covered.merge(at.relative(right, u).above(v), 1, Integer::sum);
                        order.add(sign.getScreenOffset() + v * sign.getScreenWidth() + u);
                    }
                }
            }
        }
        long twice = covered.values().stream().filter(n -> n > 1).count();
        if (covered.size() == panels && twice == 0 && totals.equals(Set.of(panels)) && order.size() == panels && bars == 1) return null;
        return panels + " panels: " + covered.size() + " drawn, " + twice + " drawn more than once, sizes " + totals + ", "
                + order.size() + " places in order, " + bars + " page bars";
    }
}

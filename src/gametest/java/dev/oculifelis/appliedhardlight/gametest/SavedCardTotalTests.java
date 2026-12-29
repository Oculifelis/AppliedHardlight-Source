package dev.oculifelis.appliedhardlight.gametest;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.ids.AEComponents;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageProvider;
import appeng.blockentity.crafting.CraftingBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.crafting.execution.CraftingCpuLogic;
import appeng.me.cells.BasicCellInventory;
import com.mojang.serialization.Codec;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import dev.oculifelis.appliedhardlight.registry.AHItems;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * Cards in a removed color and cards in the color that replaced it are the same card after an update. Every place that
 * can hold both must give back exactly as many cards as were saved.
 */
public class SavedCardTotalTests {
    private static final Map<String, String> REPLACED = Map.of("certus", "light_blue", "emerald", "green", "amber", "orange",
            "crimson", "red", "pearl", "white");
    /** A few cards, one full stack and a bit, and many stacks. The last pair fills a 1k cell to the last item. */
    private static final long[][] AMOUNTS = {{7, 5}, {16, 1}, {61, 90}, {8000, 64}};
    private static final BlockPos POWER = new BlockPos(2, 2, 2);
    private static final BlockPos MIXED = new BlockPos(3, 2, 2);
    private static final BlockPos APART = new BlockPos(4, 2, 2);
    private static final BlockPos CHEST = new BlockPos(2, 2, 2);
    private static final BlockPos CPU = new BlockPos(2, 2, 2);

    private static ItemStack card(String theme, int count) {
        ItemStack card = new ItemStack(AHItems.PRISM_DYE_CARD.get(), count);
        card.set(AHDataComponents.THEME_ID, AppliedHardlightMod.id(theme));
        return card;
    }

    private static AEItemKey key(String theme) {
        return AEItemKey.of(card(theme, 1));
    }

    private static long cards(KeyCounter counter) {
        long total = 0;
        for (var entry : counter) {
            if (entry.getKey() instanceof AEItemKey item && item.getItem() == AHItems.PRISM_DYE_CARD.get()) total += entry.getLongValue();
        }
        return total;
    }

    private static void same(GameTestHelper helper, long wanted, long got, String what) {
        helper.assertTrue(wanted == got, what + " should hold " + wanted + ", got " + got);
    }

    private static BasicCellInventory open(ItemStack cell) {
        return BasicCellInventory.createInventory(cell, null);
    }

    private static void checkCell(GameTestHelper helper, ItemStack cell, String theme, long wanted, String what) {
        var stored = open(cell).getAvailableStacks();
        same(helper, wanted, stored.get(key(theme)), what + " in " + theme);
        same(helper, wanted, cards(stored), what + " in total");
        same(helper, wanted, open(cell).getStoredItemCount(), what + " by its own count");
        same(helper, 1, open(cell).getStoredItemTypes(), "The number of types of " + what);
    }

    /** Never opened, saved again and again, topped up, saved again, and emptied. */
    public static void savedCardsInCells(GameTestHelper helper) {
        REPLACED.forEach((old, now) -> {
            for (long[] n : AMOUNTS) {
                for (boolean oldFirst : new boolean[]{true, false}) {
                    long total = n[0] + n[1];
                    var a = new GenericStack(key(old), n[0]);
                    var b = new GenericStack(key(now), n[1]);
                    String what = "A cell with " + n[0] + " " + old + " and " + n[1] + " " + now;
                    ItemStack cell = reload(helper, cell(oldFirst ? List.of(a, b) : List.of(b, a)));
                    checkCell(helper, cell, now, total, what);
                    cell = reload(helper, reload(helper, cell));
                    checkCell(helper, cell, now, total, what + " saved again");

                    var opened = open(cell);
                    long added = opened.insert(key(now), 1, Actionable.MODULATE, IActionSource.empty());
                    same(helper, 1, added, "Room for one more card in " + what);
                    opened.persist();
                    cell = reload(helper, cell);
                    checkCell(helper, cell, now, total + 1, what + " and one more");

                    opened = open(cell);
                    long filled = opened.insert(key(now), Long.MAX_VALUE / 4, Actionable.MODULATE, IActionSource.empty());
                    opened.persist();
                    cell = reload(helper, cell);
                    same(helper, 8128, total + 1 + filled, "A filled 1k cell");
                    checkCell(helper, cell, now, 8128, what + ", filled up");
                    opened = open(cell);
                    same(helper, 8128, opened.extract(key(now), Long.MAX_VALUE, Actionable.MODULATE, IActionSource.empty()), "Cards taken out of " + what);
                    same(helper, 0, cards(opened.getAvailableStacks()), "An emptied cell");
                }
            }
        });
        helper.succeed();
    }

    /** One drive has cells with both colors, half of them full. The other has the two colors in different cells. */
    public static void savedCardsInNetwork(GameTestHelper helper) {
        helper.setBlock(POWER, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(MIXED, AEBlocks.DRIVE.block().defaultBlockState());
        helper.setBlock(APART, AEBlocks.DRIVE.block().defaultBlockState());
        var mixed = (DriveBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(MIXED));
        var apart = (DriveBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(APART));
        int slot = 0;
        for (var pair : REPLACED.entrySet()) {
            var old = key(pair.getKey());
            var now = key(pair.getValue());
            mixed.getInternalInventory().setItemDirect(slot, cell(List.of(new GenericStack(old, 7), new GenericStack(now, 5))));
            mixed.getInternalInventory().setItemDirect(slot + 5, cell(List.of(new GenericStack(now, 64), new GenericStack(old, 8000))));
            apart.getInternalInventory().setItemDirect(slot, cell(List.of(new GenericStack(old, 90))));
            apart.getInternalInventory().setItemDirect(slot + 5, cell(List.of(new GenericStack(now, 61))));
            slot++;
        }
        reload(helper, mixed);
        reload(helper, apart);
        long each = 7 + 5 + 8000 + 64 + 90 + 61;
        helper.runAfterDelay(60, () -> {
            checkNetwork(helper, mixed, each, "The network");
            reload(helper, mixed);
            reload(helper, apart);
            IStorageProvider.requestUpdate(mixed.getMainNode());
            IStorageProvider.requestUpdate(apart.getMainNode());
        });
        helper.runAfterDelay(80, () -> {
            checkNetwork(helper, mixed, each, "The network loaded again");
            var storage = mixed.getMainNode().getGrid().getStorageService().getInventory();
            for (String now : REPLACED.values()) {
                same(helper, each, storage.extract(key(now), Long.MAX_VALUE, Actionable.MODULATE, IActionSource.empty()), "Cards taken out in " + now);
            }
            same(helper, 0, cards(storage.getAvailableStacks()), "The emptied network");
            helper.succeed();
        });
    }

    private static void checkNetwork(GameTestHelper helper, DriveBlockEntity drive, long each, String what) {
        var grid = drive.getMainNode().getGrid();
        helper.assertTrue(grid != null && drive.getMainNode().isOnline(), "The drives should be online");
        var stored = grid.getStorageService().getInventory().getAvailableStacks();
        for (String now : REPLACED.values()) same(helper, each, stored.get(key(now)), what + " in " + now);
        same(helper, each * REPLACED.size(), cards(stored), what + " in total");
    }

    /** 35 cards of the removed color and 25 of the new one for each pair, in stacks of 16. */
    private static void fillSlots(Container slots) {
        int slot = 0;
        for (var pair : REPLACED.entrySet()) {
            for (int n : new int[]{16, 16, 3}) slots.setItem(slot++, card(pair.getKey(), n));
            for (int n : new int[]{16, 9}) slots.setItem(slot++, card(pair.getValue(), n));
        }
    }

    private static void checkSlots(GameTestHelper helper, Container slots, String what) {
        Map<AEItemKey, Long> got = new HashMap<>();
        for (int i = 0; i < slots.getContainerSize(); i++) {
            ItemStack stack = slots.getItem(i);
            if (!stack.isEmpty()) got.merge(AEItemKey.of(stack), (long) stack.getCount(), Long::sum);
        }
        for (String now : REPLACED.values()) same(helper, 60, got.getOrDefault(key(now), 0L), what + " in " + now);
        same(helper, 60L * REPLACED.size(), got.values().stream().mapToLong(Long::longValue).sum(), what + " in total");
    }

    public static void savedCardsInChest(GameTestHelper helper) {
        helper.setBlock(CHEST, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(CHEST));
        fillSlots(chest);
        for (String what : List.of("The chest", "The chest loaded again")) {
            reload(helper, chest);
            checkSlots(helper, chest, what);
        }
        helper.succeed();
    }

    public static void savedCardsInPlayerInventory(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        fillSlots(player.getInventory());
        for (String what : List.of("The player", "The player loaded again")) {
            reloadInventory(helper, player.getInventory());
            checkSlots(helper, player.getInventory(), what);
        }
        helper.succeed();
    }

    /** A crafting job saved halfway, waiting for cards in both colors, with one pattern for each color. */
    public static void savedCardsInCraftingJob(GameTestHelper helper) {
        helper.setBlock(CPU, AEBlocks.CRAFTING_STORAGE_1K.block().defaultBlockState());
        helper.runAfterDelay(20, () -> {
            var block = (CraftingBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(CPU));
            helper.assertTrue(block.getCluster() != null, "One crafting storage should be a crafting CPU");
            var logic = block.getCluster().craftingLogic;
            REPLACED.forEach((old, now) -> {
                var job = new CompoundTag();
                job.put("link", link());
                job.put("finalOutput", tag(helper, new GenericStack(key(now), 12)));
                job.putLong("remainingAmount", 12);
                var waiting = new ListTag();
                waiting.add(amount(tag(helper, key(old)), 7));
                waiting.add(amount(tag(helper, key(now)), 5));
                job.put("waitingFor", waiting);
                job.put("timeTracker", new CompoundTag());
                var tasks = new ListTag();
                for (String theme : List.of(old, now)) {
                    var pattern = PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.PAPER), 1)),
                            List.of(new GenericStack(key(theme), 1)));
                    var task = itemTag(helper, AEItemKey.of(pattern));
                    task.putLong("#craftingProgress", theme.equals(old) ? 70 : 3);
                    tasks.add(task);
                }
                job.put("tasks", tasks);
                var saved = new CompoundTag();
                saved.put("inventory", waiting.copy());
                saved.put("job", job);

                for (String what : List.of("A job in ", "A job loaded again in ")) {
                    saved = reloadJob(helper, logic, saved);
                    var loaded = saved.getCompoundOrEmpty("job");
                    checkList(helper, saved.getListOrEmpty("inventory"), "#", 12, what + now + ": cards in the CPU");
                    checkList(helper, loaded.getListOrEmpty("waitingFor"), "#", 12, what + now + ": cards it waits for");
                    checkList(helper, loaded.getListOrEmpty("tasks"), "#craftingProgress", 73, what + now + ": crafts left");
                }
            });
            helper.succeed();
        });
    }

    private static void checkList(GameTestHelper helper, ListTag list, String field, long wanted, String what) {
        same(helper, 1, list.size(), what + ", entries");
        same(helper, wanted, list.getCompoundOrEmpty(0).getLongOr(field, 0), what);
    }

    private static CompoundTag amount(CompoundTag key, long amount) {
        key.putLong("#", amount);
        return key;
    }

    private static CompoundTag link() {
        var link = new CompoundTag();
        link.store("craftId", UUIDUtil.CODEC, UUID.randomUUID());
        link.putBoolean("canceled", false);
        link.putBoolean("done", false);
        link.putBoolean("standalone", true);
        link.putBoolean("req", false);
        return link;
    }

    private static ItemStack cell(List<GenericStack> stored) {
        ItemStack cell = AEItems.ITEM_CELL_1K.stack();
        cell.set(AEComponents.STORAGE_CELL_INV, stored);
        return cell;
    }

    private static <T> Tag encode(GameTestHelper helper, Codec<T> codec, T value) {
        return codec.encodeStart(helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), value).getOrThrow();
    }

    private static CompoundTag tag(GameTestHelper helper, GenericStack stack) {
        return (CompoundTag) encode(helper, GenericStack.CODEC, stack);
    }

    private static CompoundTag tag(GameTestHelper helper, AEItemKey key) {
        return (CompoundTag) encode(helper, AEKey.CODEC, key);
    }

    private static CompoundTag itemTag(GameTestHelper helper, AEItemKey key) {
        return (CompoundTag) encode(helper, AEItemKey.CODEC, key);
    }

    private static ItemStack reload(GameTestHelper helper, ItemStack stack) {
        var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        return ItemStack.CODEC.parse(ops, encode(helper, ItemStack.CODEC, stack)).getOrThrow();
    }

    private static void reload(GameTestHelper helper, BlockEntity block) {
        var registries = helper.getLevel().registryAccess();
        block.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, block.saveWithoutMetadata(registries)));
    }

    private static void reloadInventory(GameTestHelper helper, Inventory inventory) {
        var registries = helper.getLevel().registryAccess();
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        inventory.save(out.list("Inventory", ItemStackWithSlot.CODEC));
        inventory.clearContent();
        inventory.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, out.buildResult())
                .listOrEmpty("Inventory", ItemStackWithSlot.CODEC));
    }

    private static CompoundTag reloadJob(GameTestHelper helper, CraftingCpuLogic logic, CompoundTag saved) {
        var registries = helper.getLevel().registryAccess();
        logic.readFromNBT(TagValueInput.create(ProblemReporter.DISCARDING, registries, saved));
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        logic.writeToNBT(out);
        return out.buildResult();
    }
}

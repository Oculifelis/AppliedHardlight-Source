package dev.oculifelis.appliedhardlight.gametest;

import appeng.core.definitions.AEBlocks;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.HardlightBarrierBlock;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.RoomSeal;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import dev.oculifelis.appliedhardlight.block.entity.HoloStock;
import net.minecraft.world.level.material.Fluids;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import java.util.ArrayList;
import net.neoforged.neoforge.common.ModConfigSpec;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.MEStorage;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.menu.slot.FakeSlot;
import com.mojang.authlib.GameProfile;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu;
import dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu;
import dev.oculifelis.appliedhardlight.menu.HoloGridProjectorMenu;
import dev.oculifelis.appliedhardlight.menu.HoloPedestalMenu;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.minecraft.world.inventory.ContainerInput;
import appeng.menu.AEBaseMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Shared field cells, client updates and the cost of the room search. */
public class AuditTests {

    private static BridgeProjectorBlockEntity projector(GameTestHelper helper, BlockPos p) {
        return helper.getBlockEntity(p, BridgeProjectorBlockEntity.class);
    }

    /** Two barriers of two networks cross in one cell: the first keeps it until it lets go, then the second takes over. */
    public static void crossingBarriersKeepTheFirstOwner(GameTestHelper helper) {
        BlockPos pA = new BlockPos(5, 2, 5);
        BlockPos pB = new BlockPos(2, 4, 5);
        BlockPos cross = new BlockPos(5, 4, 5);
        BlockPos past = new BlockPos(7, 4, 5);
        helper.setBlock(pA.below(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(new BlockPos(5, 6, 5), Blocks.STONE.defaultBlockState());
        helper.setBlock(new BlockPos(9, 4, 5), Blocks.STONE.defaultBlockState());
        helper.setBlock(pA, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.UP));
        Player ownerA = helper.makeMockPlayer(GameType.SURVIVAL);
        Player ownerB = helper.makeMockPlayer(GameType.SURVIVAL);
        projector(helper, pA).setMode(BridgeProjectorBlockEntity.Mode.BARRIER);
        projector(helper, pA).allowPlayer(ownerA.getUUID());
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(helper.getBlockState(cross).is(AHBlocks.HARDLIGHT_BARRIER.get()), "The first barrier should stand before the second starts");
            helper.setBlock(pB.below(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
            helper.setBlock(pB, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.EAST));
            projector(helper, pB).setMode(BridgeProjectorBlockEntity.Mode.BARRIER);
            projector(helper, pB).allowPlayer(ownerB.getUUID());
        });
        BlockPos abs = helper.absolutePos(cross);
        for (int t = 80; t <= 125; t++) {
            helper.runAfterDelay(t, () -> {
                BlockState st = helper.getBlockState(cross);
                helper.assertTrue(st.is(AHBlocks.HARDLIGHT_BARRIER.get()) && st.getValue(HardlightBarrierBlock.AXIS) == Direction.Axis.Z,
                        "The shared cell should keep the first projector's pane, got " + st);
                helper.assertTrue(BridgeProjectorBlockEntity.lets(abs, ownerA), "The first network's owner should pass the shared cell");
                helper.assertFalse(BridgeProjectorBlockEntity.lets(abs, ownerB), "The second network should not decide over the shared cell");
            });
        }
        helper.runAfterDelay(126, () -> {
            BlockState st = helper.getBlockState(past);
            helper.assertTrue(st.is(AHBlocks.HARDLIGHT_BARRIER.get()) && st.getValue(HardlightBarrierBlock.AXIS) == Direction.Axis.Y,
                    "The second barrier should go on past the shared cell, got " + st);
            // Clients learn only the cells each projector decides over.
            BridgeProjectorBlockEntity b = projector(helper, pB);
            CompoundTag tag = b.getUpdateTag(helper.getLevel().registryAccess());
            helper.assertTrue(tag.getLongArray("FieldCells").orElseThrow().length == b.getProjectedCount() - 1,
                    "Clients should get every cell but the shared one, got " + tag.getLongArray("FieldCells").orElseThrow().length + " of " + b.getProjectedCount());
            helper.assertFalse(tag.contains("ProjectedTiles") || tag.contains("RoomAxes"), "Clients should not get the server's cell lists");
            helper.setBlock(pA, Blocks.AIR.defaultBlockState());
        });
        helper.runAfterDelay(160, () -> {
            BlockState st = helper.getBlockState(cross);
            helper.assertTrue(st.is(AHBlocks.HARDLIGHT_BARRIER.get()) && st.getValue(HardlightBarrierBlock.AXIS) == Direction.Axis.Y,
                    "The second projector should take the cell over, got " + st);
            helper.assertTrue(BridgeProjectorBlockEntity.lets(abs, ownerB), "The second network's owner should now pass");
            helper.assertFalse(BridgeProjectorBlockEntity.lets(abs, ownerA), "The removed projector should decide nothing");
            helper.succeed();
        });
    }

    /** AE2 reports every grid reboot; a machine that shows nothing new sends nothing. */
    public static void unchangedMachinesSendNothing(GameTestHelper helper) {
        BlockPos p = new BlockPos(3, 2, 3);
        helper.setBlock(p, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        HoloPedestalBlockEntity be = helper.getBlockEntity(p, HoloPedestalBlockEntity.class);
        helper.assertTrue(be.syncToClient(), "The first update should go out");
        helper.assertFalse(be.syncToClient(), "The same state should not go out again");
        be.setDisplayItemDirect(new ItemStack(Items.IRON_INGOT));
        helper.assertFalse(be.syncToClient(), "Setting the shown item should already have sent it");
        helper.succeed();
    }

    /** A 23 block cube, about the largest room a seal accepts, with one doorway: each block is read once. */
    public static void largeRoomSearchReadsEachBlockOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(BlockPos.ZERO).above(60);
        int size = 25;
        List<ChunkPos> chunks = ChunkPos.rangeClosed(ChunkPos.containing(base.offset(-1, 0, -1)), ChunkPos.containing(base.offset(size, 0, size))).toList();
        // GameTest already forces chunks for nearby structures. Only release the ones this test added.
        List<ChunkPos> added = new ArrayList<>();
        for (ChunkPos c : chunks) {
            if (level.setChunkForced(c.x(), c.z(), true)) added.add(c);
        }
        helper.runAfterDelay(40, () -> {
            try {
                for (BlockPos p : BlockPos.betweenClosed(base, base.offset(size - 1, size - 1, size - 1))) {
                    int x = p.getX() - base.getX(), y = p.getY() - base.getY(), z = p.getZ() - base.getZ();
                    boolean shell = x == 0 || y == 0 || z == 0 || x == size - 1 || y == size - 1 || z == size - 1;
                    boolean door = z == 0 && (x == 12 || x == 13) && (y == 1 || y == 2);
                    level.setBlock(p, (shell && !door ? Blocks.STONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                BlockPos from = base.offset(12, 1, 12);
                for (int i = 0; i < 20; i++) RoomSeal.scan(level, from, 64, 256);
                long start = System.nanoTime();
                RoomSeal.Scan scan = null;
                for (int i = 0; i < 10; i++) scan = RoomSeal.scan(level, from, 64, 256);
                double ms = (System.nanoTime() - start) / 1.0e7;
                AppliedHardlightMod.LOGGER.info("ROOMSCAN {} cells: {} block reads, {} ms", 23 * 23 * 23, scan.reads(), String.format("%.2f", ms));
                helper.assertTrue(scan.seal() == RoomSeal.Seal.SEALED && scan.openings().size() == 4,
                        "The room should be closed with a four cell doorway, got " + scan.seal() + " " + scan.openings());
                helper.assertTrue(scan.reads() <= (size + 2) * (size + 2) * (size + 2), "Each block should be read once, got " + scan.reads());
            } finally {
                for (BlockPos p : BlockPos.betweenClosed(base, base.offset(size - 1, size - 1, size - 1))) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                for (ChunkPos c : added) level.setChunkForced(c.x(), c.z(), false);
            }
            helper.succeed();
        });
    }

    /** Signs, screens, the Grid Projector and the pedestal all draw amounts through this, fluids in buckets. */
    public static void amountsReadAsInAe2(GameTestHelper helper) {
        AEKey water = AEFluidKey.of(Fluids.WATER), iron = AEItemKey.of(Items.IRON_INGOT);
        for (long buckets : new long[]{1, 12, 5000}) {
            String fluid = HoloStock.format(water, buckets * AEFluidKey.AMOUNT_BUCKET);
            helper.assertTrue(fluid.equals(HoloStock.format(iron, buckets)), buckets + " buckets of water should read as " + buckets + ", got " + fluid);
        }
        helper.assertTrue(HoloStock.format(water, 1000).equals("1"), "One bucket should read 1, got " + HoloStock.format(water, 1000));
        helper.assertTrue(HoloStock.format(iron, 1000).equals(iron.formatAmount(1000, AmountFormat.SLOT)), "Items should read as on an AE2 monitor");
        helper.succeed();
    }

    /** The Holo-Core's finished slot only shows a stack: every way of taking it has to pull one from storage. */
    public static void finishedCraftIsNeverCopied(GameTestHelper helper) {
        BlockPos pChest = new BlockPos(2, 2, 2);
        BlockPos pCore = new BlockPos(3, 2, 2);
        helper.setBlock(new BlockPos(1, 2, 2), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pChest, AEBlocks.ME_CHEST.block().defaultBlockState());
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.runAfterDelay(10, () -> (helper.getBlockEntity(pChest, appeng.blockentity.storage.MEChestBlockEntity.class)).setCell(
                appeng.core.definitions.AEItems.ITEM_CELL_1K.stack()));
        helper.runAfterDelay(50, () -> {
            var core = helper.getBlockEntity(pCore, dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity.class);
            var grid = core.getMainNode().getGrid();
            helper.assertTrue(grid != null && core.getMainNode().isActive(), "The core should be on the chest's network");
            var storage = grid.getStorageService().getInventory();
            AEItemKey diamond = AEItemKey.of(Items.DIAMOND);
            var registries = helper.getLevel().registryAccess();
            CompoundTag tag = core.saveWithoutMetadata(registries);
            tag.store("StasisStack", ItemStack.CODEC, registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                    new ItemStack(Items.DIAMOND));
            core.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                    net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
            var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "slot_test"));
            var menu = new dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu(
                    dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu.HOLO_CORE.get(), 1, player.getInventory(), core);
            int slot = -1;
            for (int i = 0; i < menu.slots.size(); i++) {
                if (menu.slots.get(i) instanceof dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu.FinishedSlot) slot = i;
            }
            // A hand already full of diamonds has no room.
            storage.insert(diamond, 1, appeng.api.config.Actionable.MODULATE, appeng.api.networking.security.IActionSource.empty());
            menu.setCarried(new ItemStack(Items.DIAMOND, 64));
            menu.clicked(slot, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
            helper.assertTrue(menu.getCarried().getCount() == 64, "A full stack in hand should not grow, got " + menu.getCarried().getCount());
            menu.setCarried(ItemStack.EMPTY);
            // A number key takes the stored diamond, once.
            menu.clicked(slot, 3, net.minecraft.world.inventory.ContainerInput.SWAP, player);
            helper.assertTrue(player.getInventory().getItem(3).is(Items.DIAMOND), "A number key should take the finished diamond");
            helper.assertTrue(storage.getAvailableStacks().get(diamond) == 0, "The diamond should come out of storage");
            menu.clicked(slot, 4, net.minecraft.world.inventory.ContainerInput.SWAP, player);
            helper.assertTrue(player.getInventory().getItem(4).isEmpty(), "The slot should be empty after the first take");
            // With nothing in storage no key gives anything.
            tag = core.saveWithoutMetadata(registries);
            tag.store("StasisStack", ItemStack.CODEC, registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                    new ItemStack(Items.DIAMOND));
            core.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                    net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
            menu.clicked(slot, 5, net.minecraft.world.inventory.ContainerInput.SWAP, player);
            menu.clicked(slot, net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND, net.minecraft.world.inventory.ContainerInput.SWAP, player);
            helper.assertTrue(player.getInventory().getItem(5).isEmpty() && player.getOffhandItem().isEmpty(),
                    "An empty network should give nothing");
            helper.succeed();
        });
    }

    /**
     * NeoForge's own on/off entries let "false" in quotes through and crash when it is read. Every switch of this mod
     * takes it as a wrong value instead, and the file is corrected to the default.
     */
    public static void quotedSwitchesFallBackToDefault(GameTestHelper helper) {
        ModConfigSpec.Builder plain = new ModConfigSpec.Builder();
        ModConfigSpec.BooleanValue unsafe = plain.define("switch", true);
        CommentedConfig quoted = CommentedConfig.inMemory();
        quoted.set("switch", "false");
        plain.build().correct(quoted);
        boolean crashed = false;
        try {
            boolean read = unsafe.getRaw(quoted, unsafe.getPath(), () -> true);
            AppliedHardlightMod.LOGGER.info("NeoForge read a quoted switch as {}", read);
        } catch (ClassCastException e) {
            crashed = true;
        }
        AppliedHardlightMod.LOGGER.info("QUOTEDSWITCH NeoForge's own entry crashes on a quoted value: {}", crashed);
        int switches = 0;
        for (ModConfigSpec spec : List.of(AHConfig.FEATURES_SPEC, AHConfig.SERVER_SPEC, AHConfig.CLIENT_SPEC)) {
            switches += checkSwitches(helper, spec, spec.getSpec(), new ArrayList<>());
        }
        helper.assertTrue(switches >= AHFeatures.values().length + 3, "Every switch should be checked, got " + switches);
        helper.succeed();
    }

    private static int checkSwitches(GameTestHelper helper, ModConfigSpec spec, UnmodifiableConfig level, List<String> path) {
        int found = 0;
        for (var entry : level.valueMap().entrySet()) {
            List<String> at = new ArrayList<>(path);
            at.add(entry.getKey());
            if (entry.getValue() instanceof UnmodifiableConfig inner) {
                found += checkSwitches(helper, spec, inner, at);
            } else if (entry.getValue() instanceof ModConfigSpec.ValueSpec value && value.getDefault() instanceof Boolean fallback) {
                found++;
                for (String text : new String[]{"true", "false", "FALSE"}) {
                    CommentedConfig file = CommentedConfig.inMemory();
                    file.set(at, text);
                    spec.correct(file);
                    Object now = file.get(at);
                    helper.assertTrue(fallback.equals(now), at + " set to \"" + text + "\" in quotes should become " + fallback + ", got " + now);
                }
                CommentedConfig file = CommentedConfig.inMemory();
                file.set(at, !fallback);
                spec.correct(file);
                helper.assertTrue(Boolean.valueOf(!fallback).equals(file.get(at)), at + " set to " + !fallback + " should stay");
            }
        }
        return found;
    }

    /**
     * Every slot in this mod's windows that only shows a stack, against every way a player can click it: diamonds in the
     * network, on the player, on the cursor and on the ground must add up to the same number before and after.
     */
    public static void displaySlotsNeverMakeItems(GameTestHelper helper) {
        BlockPos pChest = new BlockPos(2, 2, 2), pCore = new BlockPos(3, 2, 2), pPedestal = new BlockPos(4, 2, 2), pGrid = new BlockPos(5, 2, 2);
        helper.setBlock(new BlockPos(1, 2, 2), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pChest, AEBlocks.ME_CHEST.block().defaultBlockState());
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pPedestal, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        helper.setBlock(pGrid, AHBlocks.HOLO_GRID_PROJECTOR.get().defaultBlockState());
        helper.runAfterDelay(10, () -> (helper.getBlockEntity(pChest, MEChestBlockEntity.class)).setCell(AEItems.ITEM_CELL_1K.stack()));
        helper.runAfterDelay(50, () -> {
            HoloCoreBlockEntity core = helper.getBlockEntity(pCore, HoloCoreBlockEntity.class);
            HoloPedestalBlockEntity pedestal = helper.getBlockEntity(pPedestal, HoloPedestalBlockEntity.class);
            HoloGridProjectorBlockEntity grid = helper.getBlockEntity(pGrid, HoloGridProjectorBlockEntity.class);
            AEItemKey diamond = AEItemKey.of(Items.DIAMOND);
            MEStorage storage = core.getMainNode().getGrid().getStorageService().getInventory();
            storage.insert(diamond, 200, Actionable.MODULATE, IActionSource.empty());
            core.setShowcase(new ItemStack(Items.DIAMOND));
            pedestal.setDisplayItemDirect(new ItemStack(Items.DIAMOND));
            grid.toggle(diamond);
            ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "display_slot_test"));
            BlockPos stand = helper.absolutePos(new BlockPos(3, 3, 5));
            player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
            int shown = 0;
            for (AbstractContainerMenu menu : List.of(
                    new HoloCoreUpgradeMenu(HardlightUpgradeMenu.HOLO_CORE.get(), 1, player.getInventory(), core),
                    new HoloPedestalMenu(HardlightUpgradeMenu.HOLO_PEDESTAL.get(), 2, player.getInventory(), pedestal),
                    new HoloGridProjectorMenu(HardlightUpgradeMenu.HOLO_GRID_PROJECTOR.get(), 3, player.getInventory(), grid))) {
                for (int slot = 0; slot < menu.slots.size(); slot++) {
                    boolean finished = menu.slots.get(slot) instanceof HoloCoreUpgradeMenu.FinishedSlot;
                    if (!finished && !(menu.slots.get(slot) instanceof FakeSlot)) continue;
                    if (!finished && !menu.slots.get(slot).hasItem()) continue;
                    shown++;
                    for (int button : new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8, Inventory.SLOT_OFFHAND}) tryClick(helper, menu, slot, button, ContainerInput.SWAP, 0, player, storage, core, finished);
                    // AE2's screens send number keys as a swap of two slots, either way round, with the other slot empty or not.
                    for (int held : new int[]{0, 1, 64}) {
                        trySwap(helper, (AEBaseMenu) menu, slot, held, false, player, storage, core, finished);
                        trySwap(helper, (AEBaseMenu) menu, slot, held, true, player, storage, core, finished);
                    }
                    for (int carried : new int[]{0, 1, 63, 64}) {
                        for (int button : new int[]{0, 1}) {
                            tryClick(helper, menu, slot, button, ContainerInput.PICKUP, carried, player, storage, core, finished);
                            tryClick(helper, menu, slot, button, ContainerInput.THROW, carried, player, storage, core, finished);
                            tryClick(helper, menu, slot, button, ContainerInput.QUICK_MOVE, carried, player, storage, core, finished);
                            tryClick(helper, menu, slot, button, ContainerInput.QUICK_CRAFT, carried, player, storage, core, finished);
                            // A double click gathers matching stacks from every slot; the clicked slot itself is an empty one.
                            tryClick(helper, menu, slot, button, ContainerInput.PICKUP_ALL, carried, player, storage, core, finished);
                        }
                    }
                }
            }
            helper.assertTrue(shown == 4, "Showcase, finished craft, pedestal and grid slots should all be tried, got " + shown);
            helper.succeed();
        });
    }

    private static void tryClick(GameTestHelper helper, AbstractContainerMenu menu, int slot, int button, ContainerInput type, int carried,
                                 ServerPlayer player, MEStorage storage, HoloCoreBlockEntity core, boolean finished) {
        player.getInventory().clearContent();
        menu.setCarried(carried == 0 ? ItemStack.EMPTY : new ItemStack(Items.DIAMOND, carried));
        if (finished) finish(helper, core);
        long before = diamonds(helper, menu, player, storage);
        if (type == ContainerInput.QUICK_CRAFT) {
            // A drag: begin, over the slot, let go.
            menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, button), type, player);
            menu.clicked(slot, AbstractContainerMenu.getQuickcraftMask(1, button), type, player);
            menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, button), type, player);
        } else if (type == ContainerInput.PICKUP_ALL) {
            menu.clicked(emptySlot(menu), button, type, player);
        } else {
            menu.clicked(slot, button, type, player);
        }
        long after = diamonds(helper, menu, player, storage);
        helper.assertTrue(before == after, menu.getClass().getSimpleName() + " slot " + slot + " " + type + " button " + button + " with " + carried
                + " in hand: diamonds went from " + before + " to " + after);
        for (ItemEntity e : dropped(helper, player)) e.discard();
    }

    private static void trySwap(GameTestHelper helper, AEBaseMenu menu, int slot, int held, boolean reversed, ServerPlayer player,
                                MEStorage storage, HoloCoreBlockEntity core, boolean finished) {
        player.getInventory().clearContent();
        menu.setCarried(ItemStack.EMPTY);
        if (held > 0) player.getInventory().setItem(3, new ItemStack(Items.DIAMOND, held));
        int hotbar = -1;
        for (int i = 0; i < menu.slots.size(); i++) {
            if (menu.slots.get(i).container == player.getInventory() && menu.slots.get(i).getContainerSlot() == 3) hotbar = i;
        }
        helper.assertTrue(hotbar >= 0, "The window should hold the player's hotbar");
        if (finished) finish(helper, core);
        long before = diamonds(helper, menu, player, storage);
        // The key pressed twice: the second press has nothing left to take.
        for (int press = 0; press < 2; press++) {
            if (reversed) menu.swapSlotContents(slot, hotbar);
            else menu.swapSlotContents(hotbar, slot);
        }
        long after = diamonds(helper, menu, player, storage);
        helper.assertTrue(before == after, menu.getClass().getSimpleName() + " slot " + slot + " swapped with a hotbar slot holding " + held
                + ": diamonds went from " + before + " to " + after);
        if (finished && held == 0) {
            helper.assertTrue(player.getInventory().getItem(3).getCount() == 1, "The key should hand out one finished diamond");
        }
    }

    private static int emptySlot(AbstractContainerMenu menu) {
        for (int i = menu.slots.size() - 1; i >= 0; i--) if (!menu.slots.get(i).hasItem()) return i;
        return -999;
    }

    /** Puts a finished diamond in the core's hologram, as the end of a job does. */
    private static void finish(GameTestHelper helper, HoloCoreBlockEntity core) {
        var registries = helper.getLevel().registryAccess();
        CompoundTag tag = core.saveWithoutMetadata(registries);
        tag.store("StasisStack", ItemStack.CODEC, registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), new ItemStack(Items.DIAMOND));
        core.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
    }

    private static List<ItemEntity> dropped(GameTestHelper helper, ServerPlayer player) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(4), e -> e.getItem().is(Items.DIAMOND));
    }

    private static long diamonds(GameTestHelper helper, AbstractContainerMenu menu, ServerPlayer player, MEStorage storage) {
        long n = storage.getAvailableStacks().get(AEItemKey.of(Items.DIAMOND)) + player.getInventory().countItem(Items.DIAMOND);
        if (menu.getCarried().is(Items.DIAMOND)) n += menu.getCarried().getCount();
        for (ItemEntity e : dropped(helper, player)) n += e.getItem().getCount();
        return n;
    }
}

package dev.oculifelis.appliedhardlight.test;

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
import net.minecraftforge.common.ForgeConfigSpec;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.MEStorage;
import appeng.blockentity.storage.ChestBlockEntity;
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
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraft.world.inventory.ClickType;
import appeng.menu.AEBaseMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Shared field cells, client updates and the cost of the room search. */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class AuditTests {

    private static BridgeProjectorBlockEntity projector(GameTestHelper helper, BlockPos p) {
        return (BridgeProjectorBlockEntity) helper.getBlockEntity(p);
    }

    /** Two barriers of two networks cross in one cell: the first keeps it until it lets go, then the second takes over. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void crossingBarriersKeepTheFirstOwner(GameTestHelper helper) {
        BlockPos pA = new BlockPos(5, 2, 5);
        BlockPos pB = new BlockPos(2, 4, 5);
        BlockPos cross = new BlockPos(5, 4, 5);
        BlockPos past = new BlockPos(7, 4, 5);
        helper.setBlock(pA.below(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(new BlockPos(5, 6, 5), Blocks.STONE.defaultBlockState());
        helper.setBlock(new BlockPos(9, 4, 5), Blocks.STONE.defaultBlockState());
        helper.setBlock(pA, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.UP));
        Player ownerA = HardlightTestCompat.mockPlayer(helper);
        Player ownerB = HardlightTestCompat.mockPlayer(helper);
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
            CompoundTag tag = b.getUpdateTag();
            helper.assertTrue(tag.getLongArray("FieldCells").length == b.getProjectedCount() - 1,
                    "Clients should get every cell but the shared one, got " + tag.getLongArray("FieldCells").length + " of " + b.getProjectedCount());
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
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void unchangedMachinesSendNothing(GameTestHelper helper) {
        BlockPos p = new BlockPos(3, 2, 3);
        helper.setBlock(p, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        HoloPedestalBlockEntity be = (HoloPedestalBlockEntity) helper.getBlockEntity(p);
        helper.assertTrue(be.syncToClient(), "The first update should go out");
        helper.assertFalse(be.syncToClient(), "The same state should not go out again");
        be.setDisplayItemDirect(new ItemStack(Items.IRON_INGOT));
        helper.assertFalse(be.syncToClient(), "Setting the shown item should already have sent it");
        helper.succeed();
    }

    /** A 23 block cube, about the largest room a seal accepts, with one doorway: each block is read once. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void largeRoomSearchReadsEachBlockOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(BlockPos.ZERO).above(60);
        int size = 25;
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(base.offset(-2, 0, -2)), new ChunkPos(base.offset(size + 1, 0, size + 1))).toList();
        // GameTest already forces chunks for nearby structures. Only release the ones this test added.
        List<ChunkPos> added = new ArrayList<>();
        for (ChunkPos c : chunks) {
            if (level.setChunkForced(c.x, c.z, true)) added.add(c);
        }
        helper.runAfterDelay(40, () -> {
            try {
                // Forge runs these tests in a normal world here, so the room can lie in solid rock. Clear the air around it,
                // or the doorway opens onto stone and is no opening.
                for (BlockPos p : BlockPos.betweenClosed(base.offset(-2, -2, -2), base.offset(size + 1, size + 1, size + 1))) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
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
                        "The room should be closed with a four cell doorway, got " + scan.seal() + " " + scan.openings()
                                + doorway(level, base));
                helper.assertTrue(scan.reads() <= (size + 2) * (size + 2) * (size + 2), "Each block should be read once, got " + scan.reads());
            } finally {
                for (BlockPos p : BlockPos.betweenClosed(base, base.offset(size - 1, size - 1, size - 1))) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                for (ChunkPos c : added) level.setChunkForced(c.x, c.z, false);
            }
            helper.succeed();
        });
    }

    /** Each doorway cell of the large room and the cells in front of and behind it: the block, and every way to ask whether it is loaded. */
    private static String doorway(ServerLevel level, BlockPos base) {
        StringBuilder out = new StringBuilder(" at " + base.toShortString() + ", forced " + level.getForcedChunks().size());
        for (int x = 12; x <= 13; x++) {
            for (int y = 1; y <= 2; y++) {
                for (int z = -2; z <= 1; z++) {
                    BlockPos p = base.offset(x, y, z);
                    out.append(" | ").append(x).append(' ').append(y).append(' ').append(z).append(' ').append(level.getBlockState(p))
                            .append(" loaded=").append(level.isLoaded(p)).append(" hasChunkAt=").append(level.hasChunkAt(p))
                            .append(" ticking=").append(level.isPositionEntityTicking(p)).append(" solid=").append(!level.getBlockState(p).getCollisionShape(level, p).isEmpty());
                }
            }
        }
        return out.toString();
    }

    /** Signs, screens, the Grid Projector and the pedestal all draw amounts through this, fluids in buckets. */
    @GameTest(template = "empty", timeoutTicks = 20)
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
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void finishedCraftIsNeverCopied(GameTestHelper helper) {
        BlockPos pChest = new BlockPos(2, 2, 2);
        BlockPos pCore = new BlockPos(3, 2, 2);
        helper.setBlock(new BlockPos(1, 2, 2), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pChest, AEBlocks.CHEST.block().defaultBlockState());
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.runAfterDelay(10, () -> ((appeng.blockentity.storage.ChestBlockEntity) helper.getBlockEntity(pChest)).setCell(
                appeng.core.definitions.AEItems.ITEM_CELL_1K.stack()));
        helper.runAfterDelay(50, () -> {
            var core = (dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity) helper.getBlockEntity(pCore);
            var grid = core.getMainNode().getGrid();
            helper.assertTrue(grid != null && core.getMainNode().isActive(), "The core should be on the chest's network");
            var storage = grid.getStorageService().getInventory();
            AEItemKey diamond = AEItemKey.of(Items.DIAMOND);
            CompoundTag tag = core.saveWithoutMetadata();
            tag.put("StasisStack", new ItemStack(Items.DIAMOND).save(new CompoundTag()));
            core.load(tag);
            var player = net.minecraftforge.common.util.FakePlayerFactory.get(helper.getLevel(),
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
            menu.clicked(slot, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
            helper.assertTrue(menu.getCarried().getCount() == 64, "A full stack in hand should not grow, got " + menu.getCarried().getCount());
            menu.setCarried(ItemStack.EMPTY);
            // A number key takes the stored diamond, once.
            menu.clicked(slot, 3, net.minecraft.world.inventory.ClickType.SWAP, player);
            helper.assertTrue(player.getInventory().getItem(3).is(Items.DIAMOND), "A number key should take the finished diamond");
            helper.assertTrue(storage.getAvailableStacks().get(diamond) == 0, "The diamond should come out of storage");
            menu.clicked(slot, 4, net.minecraft.world.inventory.ClickType.SWAP, player);
            helper.assertTrue(player.getInventory().getItem(4).isEmpty(), "The slot should be empty after the first take");
            // With nothing in storage no key gives anything.
            tag = core.saveWithoutMetadata();
            tag.put("StasisStack", new ItemStack(Items.DIAMOND).save(new CompoundTag()));
            core.load(tag);
            menu.clicked(slot, 5, net.minecraft.world.inventory.ClickType.SWAP, player);
            menu.clicked(slot, net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND, net.minecraft.world.inventory.ClickType.SWAP, player);
            helper.assertTrue(player.getInventory().getItem(5).isEmpty() && player.getOffhandItem().isEmpty(),
                    "An empty network should give nothing");
            helper.succeed();
        });
    }

    /** Missing, broken and half-written switch files: read as Forge reads its own configs. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void switchFileSurvivesDamage(GameTestHelper helper) throws java.io.IOException {
        var dir = java.nio.file.Files.createTempDirectory("ah_switches");
        var file = dir.resolve("switches.toml");
        var pack = dir.resolve("pack.toml");
        var backup = dir.resolve("switches.toml.bak");
        // Missing, with a pack default: the pack's copy is used, and its missing entry is filled in.
        java.nio.file.Files.writeString(pack, "[features]\n\ta = false\n");
        Switches s = Switches.read(file, pack);
        helper.assertTrue(!s.a.get() && s.b.get(), "The pack default should be read");
        helper.assertTrue(java.nio.file.Files.readString(file).contains("b = true"), "The missing entry should be written");
        // Broken: kept aside, written anew.
        java.nio.file.Files.writeString(file, "[features\na = fals");
        s = Switches.read(file, dir.resolve("none.toml"));
        helper.assertTrue(s.a.get() && s.b.get(), "A broken file should give the defaults");
        helper.assertTrue(java.nio.file.Files.readString(backup).contains("a = fals"), "The broken file should be kept");
        helper.assertTrue(java.nio.file.Files.readString(file).contains("a = true"), "The file should be written anew");
        // Wrong type and empty.
        java.nio.file.Files.writeString(file, "[features]\na = 3\nb = false\n");
        s = Switches.read(file, pack);
        helper.assertTrue(s.a.get() && !s.b.get(), "Only the wrong entry should go back to its default");
        java.nio.file.Files.writeString(file, "");
        s = Switches.read(file, pack);
        helper.assertTrue(s.a.get() && s.b.get(), "An empty file should give the defaults");
        for (var f : java.util.List.of(file, pack, backup, dir)) java.nio.file.Files.deleteIfExists(f);
        helper.succeed();
    }

    private record Switches(net.minecraftforge.common.ForgeConfigSpec.ConfigValue<Boolean> a, net.minecraftforge.common.ForgeConfigSpec.ConfigValue<Boolean> b) {
        static Switches read(java.nio.file.Path file, java.nio.file.Path pack) {
            var builder = new net.minecraftforge.common.ForgeConfigSpec.Builder();
            builder.push("features");
            Switches s = new Switches(builder.define("a", true), builder.define("b", true));
            builder.pop();
            dev.oculifelis.appliedhardlight.config.AHConfig.load(builder.build(), file, pack);
            return s;
        }
    }

    /** Broken item data reads as nothing, and clearing a value leaves no empty tag that would stop stacking. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void brokenItemDataReadsAsNothing(GameTestHelper helper) {
        var theme = dev.oculifelis.appliedhardlight.registry.AHDataComponents.THEME_ID;
        var origin = dev.oculifelis.appliedhardlight.registry.AHDataComponents.BOUND_ORIGIN;
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.getOrCreateTag().putInt("appliedhardlight:theme_id", 4);
        helper.assertTrue(theme.get(stack) == null, "A number is no theme");
        stack.getOrCreateTag().putString("appliedhardlight:theme_id", "");
        helper.assertTrue(theme.get(stack) == null, "An empty text is no theme");
        stack.getOrCreateTag().putString("appliedhardlight:theme_id", "Not An Id");
        helper.assertTrue(theme.get(stack) == null, "A bad id is no theme");
        theme.remove(stack);
        helper.assertTrue(ItemStack.isSameItemSameTags(stack, new ItemStack(Items.PAPER)), "A cleared item should stack with a new one");
        CompoundTag half = new CompoundTag();
        half.putString("dimension", "minecraft:overworld");
        stack.getOrCreateTag().put("appliedhardlight:bound_origin", half);
        helper.assertTrue(origin.get(stack) == null, "A binding without a position is no binding");
        var at = net.minecraft.core.GlobalPos.of(helper.getLevel().dimension(), new BlockPos(-3, 70, 12));
        origin.set(stack, at);
        ItemStack copy = stack.copy();
        origin.remove(stack);
        helper.assertTrue(at.equals(origin.get(copy)), "A copy should keep its own binding");
        helper.succeed();
    }

    /** A click another mod refused (a land claim) reaches none of this mod's own click handlers, as with AE2's wrench. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void refusedClicksAreLeftAlone(GameTestHelper helper) {
        BlockPos p = new BlockPos(2, 2, 2);
        helper.setBlock(p, AHBlocks.HOLO_CORE.get().defaultBlockState());
        var player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(helper.getLevel());
        BlockPos abs = helper.absolutePos(p);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs), Direction.UP, abs, false);
        for (var item : List.of(appeng.core.definitions.AEItems.CERTUS_QUARTZ_WRENCH, appeng.core.definitions.AEItems.MEMORY_CARD,
                appeng.core.definitions.AEItems.SPEED_CARD)) {
            player.setShiftKeyDown(item == appeng.core.definitions.AEItems.CERTUS_QUARTZ_WRENCH);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, item.stack());
            var event = new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player,
                    net.minecraft.world.InteractionHand.MAIN_HAND, abs, hit);
            event.setUseBlock(net.minecraftforge.eventbus.api.Event.Result.DENY);
            dev.oculifelis.appliedhardlight.block.Wrenching.onWrenchUse(event);
            dev.oculifelis.appliedhardlight.block.MemoryCards.onUse(event);
            dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu.onCapacityCardUse(event);
            helper.assertTrue(!event.isCanceled(), item.id() + " should leave a refused click alone");
        }
        player.setShiftKeyDown(false);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertBlockPresent(AHBlocks.HOLO_CORE.get(), p);
        helper.succeed();
    }

    /**
     * Forge's own on/off entries let "false" in quotes through and crash when it is read. Every switch of this mod
     * takes it as a wrong value instead, and the file is corrected to the default.
     */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void quotedSwitchesFallBackToDefault(GameTestHelper helper) {
        ForgeConfigSpec.Builder plain = new ForgeConfigSpec.Builder();
        ForgeConfigSpec.BooleanValue unsafe = plain.define("switch", true);
        CommentedConfig quoted = CommentedConfig.inMemory();
        quoted.set("switch", "false");
        plain.build().setConfig(quoted);
        boolean crashed = false;
        try {
            boolean read = unsafe.get();
            AppliedHardlightMod.LOGGER.info("Forge read a quoted switch as {}", read);
        } catch (ClassCastException e) {
            crashed = true;
        }
        AppliedHardlightMod.LOGGER.info("QUOTEDSWITCH Forge's own entry crashes on a quoted value: {}", crashed);
        int switches = 0;
        for (ForgeConfigSpec spec : List.of(AHConfig.FEATURES_SPEC, AHConfig.SERVER_SPEC, AHConfig.CLIENT_SPEC)) {
            switches += checkSwitches(helper, spec, spec.getSpec(), new ArrayList<>());
        }
        helper.assertTrue(switches >= AHFeatures.values().length + 3, "Every switch should be checked, got " + switches);
        helper.succeed();
    }

    private static int checkSwitches(GameTestHelper helper, ForgeConfigSpec spec, UnmodifiableConfig level, List<String> path) {
        int found = 0;
        for (var entry : level.valueMap().entrySet()) {
            List<String> at = new ArrayList<>(path);
            at.add(entry.getKey());
            if (entry.getValue() instanceof UnmodifiableConfig inner) {
                found += checkSwitches(helper, spec, inner, at);
            } else if (entry.getValue() instanceof ForgeConfigSpec.ValueSpec value && value.getDefault() instanceof Boolean fallback) {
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
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void displaySlotsNeverMakeItems(GameTestHelper helper) {
        BlockPos pChest = new BlockPos(2, 2, 2), pCore = new BlockPos(3, 2, 2), pPedestal = new BlockPos(4, 2, 2), pGrid = new BlockPos(5, 2, 2);
        helper.setBlock(new BlockPos(1, 2, 2), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pChest, AEBlocks.CHEST.block().defaultBlockState());
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(pPedestal, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        helper.setBlock(pGrid, AHBlocks.HOLO_GRID_PROJECTOR.get().defaultBlockState());
        helper.runAfterDelay(10, () -> ((ChestBlockEntity) helper.getBlockEntity(pChest)).setCell(AEItems.ITEM_CELL_1K.stack()));
        helper.runAfterDelay(50, () -> {
            HoloCoreBlockEntity core = (HoloCoreBlockEntity) helper.getBlockEntity(pCore);
            HoloPedestalBlockEntity pedestal = (HoloPedestalBlockEntity) helper.getBlockEntity(pPedestal);
            HoloGridProjectorBlockEntity grid = (HoloGridProjectorBlockEntity) helper.getBlockEntity(pGrid);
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
                    for (int button : new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8, Inventory.SLOT_OFFHAND}) tryClick(helper, menu, slot, button, ClickType.SWAP, 0, player, storage, core, finished);
                    // AE2's screens send number keys as a swap of two slots, either way round, with the other slot empty or not.
                    for (int held : new int[]{0, 1, 64}) {
                        trySwap(helper, (AEBaseMenu) menu, slot, held, false, player, storage, core, finished);
                        trySwap(helper, (AEBaseMenu) menu, slot, held, true, player, storage, core, finished);
                    }
                    for (int carried : new int[]{0, 1, 63, 64}) {
                        for (int button : new int[]{0, 1}) {
                            tryClick(helper, menu, slot, button, ClickType.PICKUP, carried, player, storage, core, finished);
                            tryClick(helper, menu, slot, button, ClickType.THROW, carried, player, storage, core, finished);
                            tryClick(helper, menu, slot, button, ClickType.QUICK_MOVE, carried, player, storage, core, finished);
                            tryClick(helper, menu, slot, button, ClickType.QUICK_CRAFT, carried, player, storage, core, finished);
                            // A double click gathers matching stacks from every slot; the clicked slot itself is an empty one.
                            tryClick(helper, menu, slot, button, ClickType.PICKUP_ALL, carried, player, storage, core, finished);
                        }
                    }
                }
            }
            helper.assertTrue(shown == 4, "Showcase, finished craft, pedestal and grid slots should all be tried, got " + shown);
            helper.succeed();
        });
    }

    private static void tryClick(GameTestHelper helper, AbstractContainerMenu menu, int slot, int button, ClickType type, int carried,
                                 ServerPlayer player, MEStorage storage, HoloCoreBlockEntity core, boolean finished) {
        player.getInventory().clearContent();
        menu.setCarried(carried == 0 ? ItemStack.EMPTY : new ItemStack(Items.DIAMOND, carried));
        if (finished) finish(helper, core);
        long before = diamonds(helper, menu, player, storage);
        if (type == ClickType.QUICK_CRAFT) {
            // A drag: begin, over the slot, let go.
            menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, button), type, player);
            menu.clicked(slot, AbstractContainerMenu.getQuickcraftMask(1, button), type, player);
            menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, button), type, player);
        } else if (type == ClickType.PICKUP_ALL) {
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
        CompoundTag tag = core.saveWithoutMetadata();
        tag.put("StasisStack", new ItemStack(Items.DIAMOND).save(new CompoundTag()));
        core.load(tag);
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

    /**
     * AE2 on this version refuses a window style that pulls in the same file twice, and the window then never opens,
     * without a word in the log. Every window style of this mod must load each file once and name textures that exist.
     */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void windowStylesLoadEachFileOnce(GameTestHelper helper) {
        for (String name : List.of("bridge_projector", "capacity", "grid_projector", "holo_core", "holo_pedestal", "holotable")) {
            readStyle(helper, "appliedhardlight_" + name + ".json", new java.util.HashSet<>());
        }
        helper.succeed();
    }

    private static void readStyle(GameTestHelper helper, String path, java.util.Set<String> seen) {
        helper.assertTrue(seen.add(path), path + " is loaded twice: " + seen);
        var style = net.minecraft.util.GsonHelper.parse(asset(helper, "screens/" + path));
        if (style.has("background")) asset(helper, "textures/" + style.getAsJsonObject("background").get("texture").getAsString());
        if (!style.has("includes")) return;
        String folder = path.substring(0, path.lastIndexOf('/') + 1);
        for (var include : style.getAsJsonArray("includes")) readStyle(helper, folder + include.getAsString(), seen);
    }

    private static String asset(GameTestHelper helper, String path) {
        for (Class<?> mod : List.of(AppliedHardlightMod.class, AEBlocks.class)) {
            try (var in = mod.getResourceAsStream("/assets/ae2/" + path)) {
                if (in != null) return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            } catch (java.io.IOException e) {
                helper.fail(path + ": " + e);
            }
        }
        helper.fail("Missing ae2:" + path);
        return "{}";
    }
}

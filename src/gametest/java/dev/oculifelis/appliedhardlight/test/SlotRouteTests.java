package dev.oculifelis.appliedhardlight.test;

import appeng.api.AECapabilities;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.RedstoneMode;
import appeng.api.config.Settings;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.blockentity.networking.EnergyCellBlockEntity;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.network.serverbound.ConfigButtonPacket;
import appeng.core.network.serverbound.InventoryActionPacket;
import appeng.core.network.serverbound.SwapSlotsPacket;
import appeng.core.network.serverbound.SwitchGuisPacket;
import appeng.helpers.InventoryAction;
import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.me.crafting.CraftAmountMenu;
import com.mojang.authlib.GameProfile;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.menu.BridgeProjectorMenu;
import dev.oculifelis.appliedhardlight.menu.GridHolotableMenu;
import dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu;
import dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu;
import dev.oculifelis.appliedhardlight.menu.HoloGridProjectorMenu;
import dev.oculifelis.appliedhardlight.menu.HoloPedestalMenu;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Every way to move an item, against every slot of every window this mod has. One test per way, and each goes in the way
 * a client's does: the vanilla click packet through the player's connection, AE2's packets through their server handler.
 * Everything in the network, the machines, the player, the cursor and on the ground must add up to the same before and
 * after, so nothing is handed out for free and nothing is eaten.
 */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class SlotRouteTests {
    private static final BlockPos CHEST = new BlockPos(2, 2, 2), CORE = new BlockPos(3, 2, 2), PEDESTAL = new BlockPos(4, 2, 2), GRID = new BlockPos(5, 2, 2);
    private static final BlockPos PROJECTOR = new BlockPos(2, 2, 6), EMITTER = new BlockPos(4, 2, 6), TABLE = new BlockPos(6, 2, 6);
    private static final int TOOL_SLOT = 8;

    private enum Window { CORE, PEDESTAL, GRID, PROJECTOR, EMITTER, TABLE }

    private interface Move {
        void run(Rig rig, int slot);
    }

    /** The machines, a real player with a connection, and the open window. */
    private static final class Rig {
        final GameTestHelper helper;
        final ServerLevel level;
        final ServerPlayer player;
        final HoloCoreBlockEntity core;
        final HoloPedestalBlockEntity pedestal;
        final HoloGridProjectorBlockEntity grid;
        final BridgeProjectorBlockEntity projector;
        final HardlightEmitterBlockEntity emitter;
        final GridHolotableBlockEntity table;
        final MEStorage storage;
        Window window;
        boolean tool;
        /** Nothing of the finished craft is left in storage. */
        boolean broke;
        String what = "";
        int tried;

        Rig(GameTestHelper helper, GameType mode) {
            this.helper = helper;
            level = helper.getLevel();
            core = (HoloCoreBlockEntity) at(CORE);
            pedestal = (HoloPedestalBlockEntity) at(PEDESTAL);
            grid = (HoloGridProjectorBlockEntity) at(GRID);
            projector = (BridgeProjectorBlockEntity) at(PROJECTOR);
            emitter = (HardlightEmitterBlockEntity) at(EMITTER);
            table = (GridHolotableBlockEntity) at(TABLE);
            storage = core.getMainNode().getGrid().getStorageService().getInventory();
            core.setShowcase(new ItemStack(Items.DIAMOND));
            pedestal.setDisplayItemDirect(new ItemStack(Items.DIAMOND));
            grid.toggle(AEItemKey.of(Items.DIAMOND));
            player = join(helper, mode);
        }

        BlockEntity at(BlockPos p) {
            return level.getBlockEntity(helper.absolutePos(p));
        }

        AEBaseMenu menu() {
            return (AEBaseMenu) player.containerMenu;
        }

        void open(Window w, boolean withTool) {
            player.closeContainer();
            window = w;
            tool = withTool;
            player.getInventory().clearContent();
            if (withTool) player.getInventory().setItem(TOOL_SLOT, AEItems.NETWORK_TOOL.stack());
            switch (w) {
                case CORE -> HardlightUpgradeMenu.openHoloCore(player, core);
                case PEDESTAL -> HoloPedestalMenu.open(player, pedestal);
                case GRID -> HoloGridProjectorMenu.open(player, grid);
                case PROJECTOR -> BridgeProjectorMenu.open(player, projector);
                case EMITTER -> HardlightUpgradeMenu.open(player, emitter);
                case TABLE -> GridHolotableMenu.open(player, table);
            }
            helper.assertTrue(player.containerMenu instanceof AEBaseMenu, "The " + w + " window should open");
            helper.assertTrue(!withTool || !menu().getSlots(SlotSemantics.TOOLBOX).isEmpty(), "The Network Tool's card slots should show in " + w);
        }

        static boolean upgrades(Window w) {
            return w == Window.CORE || w == Window.PROJECTOR || w == Window.EMITTER;
        }

        /** Known stock everywhere, and a finished diamond in the hologram. */
        void prepare(ItemStack carried, boolean full) {
            Inventory inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) if (!tool || i != TOOL_SLOT) inv.setItem(i, ItemStack.EMPTY);
            if (full) {
                for (int i = 0; i < 36; i++) if (!tool || i != TOOL_SLOT) inv.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            } else {
                inv.setItem(0, AEItems.CAPACITY_CARD.stack(5));
                inv.setItem(1, AEItems.SPEED_CARD.stack(5));
                inv.setItem(3, new ItemStack(Items.DIAMOND, 63));
                inv.setItem(20, new ItemStack(Items.DIAMOND));
                inv.setItem(21, new ItemStack(Items.EMERALD, 3));
            }
            menu().setCarried(carried);
            stock();
        }

        void stock() {
            AEItemKey diamond = AEItemKey.of(Items.DIAMOND);
            long have = storage.getAvailableStacks().get(diamond);
            if (broke) storage.extract(diamond, Long.MAX_VALUE, Actionable.MODULATE, IActionSource.empty());
            else if (have < 100) storage.insert(diamond, 200 - have, Actionable.MODULATE, IActionSource.empty());
            if (core.getStasisStack().isEmpty()) finish(new ItemStack(Items.DIAMOND));
            if (projector.getUpgrades().getStackInSlot(0).isEmpty()) projector.getUpgrades().setItemDirect(0, AEItems.CAPACITY_CARD.stack());
            if (core.getUpgrades().getStackInSlot(0).isEmpty()) core.getUpgrades().setItemDirect(0, AEItems.SPEED_CARD.stack());
        }

        void finish(ItemStack done) {
            var registries = level.registryAccess();
            CompoundTag tag = core.saveWithoutMetadata(registries);
            tag.put("StasisStack", done.save(registries));
            core.loadWithComponents(tag, registries);
        }

        void click(int slot, int button, ClickType type) {
            AbstractContainerMenu menu = player.containerMenu;
            player.connection.handleContainerClick(new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(), slot, button, type, ItemStack.EMPTY, new Int2ObjectOpenHashMap<>()));
        }

        List<ItemEntity> dropped() {
            return level.getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(3));
        }

        Map<String, Long> census() {
            Map<String, Long> all = new TreeMap<>();
            for (var e : storage.getAvailableStacks()) if (e.getKey() instanceof AEItemKey k) add(all, k.toStack(), e.getLongValue());
            for (IUpgradeInventory cards : List.of(core.getUpgrades(), projector.getUpgrades(), emitter.getUpgrades())) {
                for (ItemStack s : cards) add(all, s, s.getCount());
            }
            Inventory inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) add(all, inv.getItem(i), inv.getItem(i).getCount());
            add(all, player.containerMenu.getCarried(), player.containerMenu.getCarried().getCount());
            if (player.containerMenu instanceof AEBaseMenu m) {
                for (Slot s : m.getSlots(SlotSemantics.TOOLBOX)) add(all, s.getItem(), s.getItem().getCount());
            }
            for (ItemEntity e : dropped()) add(all, e.getItem(), e.getItem().getCount());
            return all;
        }

        private static void add(Map<String, Long> all, ItemStack stack, long count) {
            if (stack.isEmpty() || count == 0) return;
            all.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), count, Long::sum);
            BundleContents inside = stack.get(DataComponents.BUNDLE_CONTENTS);
            if (inside != null) inside.itemCopyStream().forEach(s -> add(all, s, s.getCount()));
        }

        /** Runs one move and checks that nothing appeared and nothing was lost. */
        void balanced(int slot, String how, Runnable move) {
            String name = name(slot);
            Map<String, Long> before = census();
            move.run();
            Map<String, Long> after = census();
            tried++;
            if (!before.equals(after)) {
                helper.fail(what + how + " on " + window + " slot " + slot + " (" + name + ")" + (tool ? " with a Network Tool" : "")
                        + ": had " + before + ", now " + after);
            }
            for (ItemEntity e : dropped()) e.discard();
        }

        String name(int slot) {
            return slot < 0 || slot >= player.containerMenu.slots.size() ? "none" : player.containerMenu.slots.get(slot).getClass().getSimpleName();
        }

        boolean finishedSlot(int slot) {
            return player.containerMenu.slots.get(slot) instanceof HoloCoreUpgradeMenu.FinishedSlot;
        }

        boolean inventorySlot(int slot) {
            return player.containerMenu.slots.get(slot).container == player.getInventory();
        }
    }

    private static ServerPlayer join(GameTestHelper helper, GameType mode) {
        MinecraftServer server = helper.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "slot_route"), false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(mode);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        player.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.getInventory().clearContent();
        return player;
    }

    private static void run(GameTestHelper helper, Consumer<Rig> body) {
        run(helper, false, body);
    }

    /** With {@code drainable} the network runs on a plain Energy Cell, so a test can empty it. */
    private static void run(GameTestHelper helper, boolean drainable, Consumer<Rig> body) {
        BlockPos power = new BlockPos(1, 2, 2);
        helper.setBlock(power, (drainable ? AEBlocks.ENERGY_CELL : AEBlocks.CREATIVE_ENERGY_CELL).block().defaultBlockState());
        if (drainable) ((EnergyCellBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(power))).injectAEPower(150000, Actionable.MODULATE);
        helper.setBlock(CHEST, AEBlocks.ME_CHEST.block().defaultBlockState());
        helper.setBlock(CORE, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(PEDESTAL, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        helper.setBlock(GRID, AHBlocks.HOLO_GRID_PROJECTOR.get().defaultBlockState());
        helper.setBlock(PROJECTOR, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState());
        helper.setBlock(EMITTER, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.setBlock(TABLE, AHBlocks.GRID_HOLOTABLE.get().defaultBlockState());
        helper.runAfterDelay(10, () -> ((MEChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(CHEST))).setCell(AEItems.ITEM_CELL_1K.stack()));
        helper.runAfterDelay(50, () -> {
            Rig rig = new Rig(helper, GameType.SURVIVAL);
            try {
                body.accept(rig);
                helper.assertTrue(rig.tried > 0, "Nothing was tried");
            } finally {
                rig.player.closeContainer();
                helper.getLevel().getServer().getPlayerList().remove(rig.player);
            }
            helper.succeed();
        });
    }

    /** The move on every slot of every window, with and without a Network Tool, for each thing the cursor may hold. */
    private static void everySlot(Rig rig, List<ItemStack> cursors, boolean full, Move move) {
        for (Window w : Window.values()) {
            for (boolean tool : new boolean[]{false, true}) {
                if (tool && !Rig.upgrades(w)) continue;
                rig.open(w, tool);
                for (int slot = 0; slot < rig.player.containerMenu.slots.size(); slot++) {
                    // The player's own slots get every cursor in one window and two in the others.
                    int most = rig.inventorySlot(slot) && w != Window.TABLE ? 2 : cursors.size();
                    for (ItemStack cursor : cursors.subList(0, Math.min(most, cursors.size()))) {
                        rig.prepare(cursor.copy(), full);
                        rig.what = (cursor.isEmpty() ? "Empty hand" : cursor.toString()) + (full ? ", full inventory" : "") + ", ";
                        move.run(rig, slot);
                    }
                }
            }
        }
    }

    private static List<ItemStack> cursors() {
        return List.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND), new ItemStack(Items.DIAMOND, 63), new ItemStack(Items.DIAMOND, 64),
                new ItemStack(Items.EMERALD, 2), AEItems.SPEED_CARD.stack(3), AEItems.CAPACITY_CARD.stack(3), new ItemStack(Items.WATER_BUCKET));
    }

    private static final List<ItemStack> EMPTY_HAND = List.of(ItemStack.EMPTY);

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeClicks(GameTestHelper helper) {
        run(helper, r -> everySlot(r, cursors(), false, (rig, slot) -> {
            for (int button : new int[]{0, 1}) {
                rig.stock();
                boolean pays = rig.finishedSlot(slot) && rig.player.containerMenu.getCarried().isEmpty();
                rig.balanced(slot, button == 0 ? "left-click" : "right-click", () -> rig.click(slot, button, ClickType.PICKUP));
                if (pays) {
                    helper.assertTrue(rig.player.containerMenu.getCarried().is(Items.DIAMOND) && rig.core.getStasisStack().isEmpty(),
                            "A click should hand out the finished diamond");
                    rig.player.containerMenu.setCarried(ItemStack.EMPTY);
                }
            }
        }));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeShiftClick(GameTestHelper helper) {
        run(helper, r -> {
            for (boolean full : new boolean[]{false, true}) {
                everySlot(r, List.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND, 2)), full, (rig, slot) -> {
                    rig.balanced(slot, "shift-click", () -> rig.click(slot, 0, ClickType.QUICK_MOVE));
                    if (rig.finishedSlot(slot)) {
                        helper.assertTrue(rig.core.getStasisStack().isEmpty() != full,
                                full ? "With no room the finished craft should stay" : "A shift-click should hand out the finished craft");
                    }
                });
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeNumberAndOffhandKeys(GameTestHelper helper) {
        run(helper, r -> everySlot(r, EMPTY_HAND, false, (rig, slot) -> {
            for (int button : new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8, Inventory.SLOT_OFFHAND, 9, 36, 41, -1}) {
                // AE2 leaves the key of the locked Network Tool slot open on other inventory slots, in its own windows too.
                if (rig.tool && button == TOOL_SLOT) continue;
                rig.prepare(ItemStack.EMPTY, false);
                rig.balanced(slot, "key " + button, () -> rig.click(slot, button, ClickType.SWAP));
            }
        }));
    }

    /** AE2's screens send a number key over most slots as a swap of two slot numbers. Any two may be sent. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeSwapPacket(GameTestHelper helper) {
        run(helper, r -> everySlot(r, EMPTY_HAND, false, (rig, slot) -> {
            // Two inventory slots are the same in every window, so one window is enough for those.
            if (!rig.inventorySlot(slot) || rig.window == Window.TABLE) {
                for (int other = 0; other < rig.player.containerMenu.slots.size(); other++) {
                    int to = other;
                    rig.stock();
                    rig.balanced(slot, "swap packet with slot " + to, () -> new SwapSlotsPacket(slot, to).handleOnServer(rig.player));
                    rig.stock();
                    rig.balanced(slot, "swap packet from slot " + to, () -> new SwapSlotsPacket(to, slot).handleOnServer(rig.player));
                }
            }
            for (int forged : new int[]{-1, -999, 500}) {
                rig.stock();
                rig.balanced(slot, "swap packet with forged slot " + forged, () -> {
                    try {
                        new SwapSlotsPacket(slot, forged).handleOnServer(rig.player);
                    } catch (IndexOutOfBoundsException refused) {
                        // AE2's own lookup throws, which drops the sender's connection
                    }
                });
            }
        }));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeDoubleClick(GameTestHelper helper) {
        List<ItemStack> held = List.of(new ItemStack(Items.DIAMOND), new ItemStack(Items.DIAMOND, 63), AEItems.SPEED_CARD.stack());
        run(helper, r -> everySlot(r, held, false, (rig, slot) -> {
            rig.balanced(slot, "double-click", () -> rig.click(slot, 0, ClickType.PICKUP_ALL));
            rig.stock();
            rig.balanced(slot, "double-click from the end", () -> rig.click(slot, 1, ClickType.PICKUP_ALL));
        }));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeDrag(GameTestHelper helper) {
        run(helper, r -> everySlot(r, cursors(), false, (rig, slot) -> {
            for (int type : new int[]{0, 1, 2}) {
                rig.balanced(slot, "drag " + type + " from here to the end", () -> {
                    rig.click(-999, AbstractContainerMenu.getQuickcraftMask(0, type), ClickType.QUICK_CRAFT);
                    for (int s = slot; s < rig.player.containerMenu.slots.size(); s++) {
                        rig.click(s, AbstractContainerMenu.getQuickcraftMask(1, type), ClickType.QUICK_CRAFT);
                    }
                    rig.click(-999, AbstractContainerMenu.getQuickcraftMask(2, type), ClickType.QUICK_CRAFT);
                });
            }
        }));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeDrop(GameTestHelper helper) {
        run(helper, r -> everySlot(r, List.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND, 5)), false, (rig, slot) -> {
            rig.balanced(slot, "drop key", () -> rig.click(slot, 0, ClickType.THROW));
            rig.stock();
            rig.balanced(slot, "ctrl-drop", () -> rig.click(slot, 1, ClickType.THROW));
            rig.balanced(slot, "drop outside the window", () -> rig.click(-999, 1, ClickType.PICKUP));
            for (int forged : new int[]{-1, 500}) {
                for (ClickType type : ClickType.values()) {
                    // Vanilla takes -1 for "no slot" and has no answer to a key press there, in any window.
                    if (forged == -1 && (type == ClickType.SWAP || type == ClickType.QUICK_CRAFT)) continue;
                    rig.balanced(slot, type + " on forged slot " + forged, () -> rig.click(forged, 0, type));
                }
            }
        }));
    }

    /** A survival middle click does nothing. A creative one copies a stack to the cursor, as in any window, and takes nothing. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeMiddleClick(GameTestHelper helper) {
        run(helper, r -> {
            everySlot(r, EMPTY_HAND, false, (rig, slot) -> rig.balanced(slot, "middle-click", () -> rig.click(slot, 2, ClickType.CLONE)));
            r.player.setGameMode(GameType.CREATIVE);
            everySlot(r, EMPTY_HAND, false, (rig, slot) -> {
                ItemStack shown = rig.player.containerMenu.slots.get(slot).getItem().copy();
                rig.balanced(slot, "creative middle-click", () -> {
                    rig.click(slot, 2, ClickType.CLONE);
                    helper.assertTrue(ItemStack.isSameItem(rig.player.containerMenu.getCarried(), shown), "A creative middle-click should copy what the slot shows");
                    rig.player.containerMenu.setCarried(ItemStack.EMPTY);
                });
            });
        });
    }

    /** AE2's packet for its own mouse actions and for items dragged in from a recipe viewer, every action on every slot. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeInventoryActions(GameTestHelper helper) {
        run(helper, r -> everySlot(r, cursors(), false, (rig, slot) -> {
            for (InventoryAction action : InventoryAction.values()) {
                rig.stock();
                if (action == InventoryAction.SET_FILTER) {
                    for (ItemStack ghost : List.of(new ItemStack(Items.DIAMOND, 64), new ItemStack(Items.WATER_BUCKET), ItemStack.EMPTY)) {
                        rig.balanced(slot, "ghost " + ghost, () -> new InventoryActionPacket(action, slot, ghost).handleOnServer(rig.player));
                    }
                } else {
                    rig.balanced(slot, "AE2 action " + action, () -> new InventoryActionPacket(action, slot, 0L).handleOnServer(rig.player));
                }
            }
            for (int forged : new int[]{-1, 500}) {
                rig.balanced(slot, "AE2 action on forged slot " + forged, () -> {
                    new InventoryActionPacket(InventoryAction.MOVE_REGION, forged, 0L).handleOnServer(rig.player);
                    new InventoryActionPacket(InventoryAction.SET_FILTER, forged, new ItemStack(Items.DIAMOND)).handleOnServer(rig.player);
                });
            }
        }));
    }

    /** A bundle is clicked onto slots, and a stack onto a shown bundle. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeBundles(GameTestHelper helper) {
        BundleContents.Mutable gold = new BundleContents.Mutable(BundleContents.EMPTY);
        gold.tryInsert(new ItemStack(Items.GOLD_INGOT, 3));
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, gold.toImmutable());
        run(helper, r -> {
            everySlot(r, List.of(bundle), false, (rig, slot) -> {
                for (int button : new int[]{0, 1, 1}) {
                    rig.stock();
                    rig.balanced(slot, "bundle, button " + button, () -> rig.click(slot, button, ClickType.PICKUP));
                }
            });
            r.open(Window.CORE, false);
            for (int slot = 0; slot < r.player.containerMenu.slots.size(); slot++) {
                if (!r.finishedSlot(slot)) continue;
                int s = slot;
                for (ItemStack cursor : List.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND, 5))) {
                    for (int button : new int[]{0, 1}) {
                        r.finish(bundle.copy());
                        r.prepare(cursor.copy(), false);
                        r.what = cursor + ", ";
                        r.balanced(s, "click on a finished bundle that is not in storage", () -> r.click(s, button, ClickType.PICKUP));
                    }
                }
            }
        });
    }

    /** AE2's packet that swaps the window for another of the same machine, with a stack on the cursor. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeSubWindows(GameTestHelper helper) {
        run(helper, rig -> {
            for (Window w : Window.values()) {
                for (boolean full : new boolean[]{false, true}) {
                    rig.open(w, false);
                    rig.prepare(new ItemStack(Items.DIAMOND, 7), full);
                    rig.what = "7 diamonds on the cursor, ";
                    rig.balanced(-1, "craft amount window and back", () -> {
                        SwitchGuisPacket.openSubMenu(CraftAmountMenu.TYPE).handleOnServer(rig.player);
                        SwitchGuisPacket.returnToParentMenu().handleOnServer(rig.player);
                    });
                    rig.open(w, false);
                    rig.prepare(new ItemStack(Items.DIAMOND, 7), full);
                    rig.balanced(-1, "back with no sub-window, then close", () -> {
                        SwitchGuisPacket.returnToParentMenu().handleOnServer(rig.player);
                        rig.player.closeContainer();
                    });
                }
            }
        });
    }

    /** AE2's packet for machine settings skips our buttons. It may only reach modes our buttons offer, and moves no items. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeConfigPacket(GameTestHelper helper) {
        run(helper, rig -> {
            for (Window w : Window.values()) {
                rig.open(w, false);
                rig.prepare(new ItemStack(Items.DIAMOND, 7), false);
                rig.what = "";
                for (boolean backwards : new boolean[]{false, true}) {
                    for (int i = 0; i < 8; i++) {
                        rig.balanced(-1, "mode packet", () -> new ConfigButtonPacket(BridgeProjectorBlockEntity.PROJECTOR_MODE, backwards).handleOnServer(rig.player));
                        rig.balanced(-1, "redstone packet", () -> new ConfigButtonPacket(Settings.REDSTONE_CONTROLLED, backwards).handleOnServer(rig.player));
                        helper.assertTrue(rig.projector.getRedstoneMode() != RedstoneMode.SIGNAL_PULSE, "The projector has no pulse mode");
                        helper.assertTrue(rig.projector.getMode() == rig.projector.getConfigManager().getSetting(BridgeProjectorBlockEntity.PROJECTOR_MODE),
                                "Mode and setting should agree");
                    }
                }
            }
        });
    }

    /** Hoppers, pipes and AE2 buses: no machine of this mod opens an inventory to the outside, on any face. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeOutside(GameTestHelper helper) {
        BlockPos hopperIn = CORE.above(), hopperOut = CORE.below();
        helper.setBlock(hopperIn, Blocks.HOPPER.defaultBlockState());
        helper.setBlock(hopperOut, Blocks.HOPPER.defaultBlockState());
        ((Container) helper.getLevel().getBlockEntity(helper.absolutePos(hopperIn))).setItem(0, new ItemStack(Items.DIAMOND, 9));
        run(helper, rig -> {
            for (BlockPos p : List.of(CORE, PEDESTAL, GRID, PROJECTOR, EMITTER, TABLE)) {
                BlockPos abs = helper.absolutePos(p);
                rig.tried++;
                helper.assertTrue(HopperBlockEntity.getContainerAt(rig.level, abs) == null, "No hopper should see a container at " + p);
                for (Direction side : new Direction[]{null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
                    helper.assertTrue(rig.level.getCapability(Capabilities.ItemHandler.BLOCK, abs, side) == null
                            && rig.level.getCapability(Capabilities.FluidHandler.BLOCK, abs, side) == null
                            && rig.level.getCapability(AECapabilities.ME_STORAGE, abs, side) == null
                            && rig.level.getCapability(AECapabilities.GENERIC_INTERNAL_INV, abs, side) == null,
                            "No pipe or bus should see an inventory at " + p + " from " + side);
                }
            }
            Container in = (Container) rig.at(hopperIn), out = (Container) rig.at(hopperOut);
            helper.assertTrue(in.getItem(0).getCount() == 9 && out.isEmpty(), "Fifty ticks of hoppers should move nothing");
        });
    }

    /** Someone else already took the finished craft out of storage, so no way may hand it out. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeUnpaid(GameTestHelper helper) {
        run(helper, rig -> {
            rig.broke = true;
            finishedSlotEveryWay(rig, "Nothing in storage, ", () -> {});
        });
    }

    /** The craft is in storage but the network cannot pay for the move: it stays there and in the window. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void routeUnpowered(GameTestHelper helper) {
        run(helper, true, rig -> {
            helper.assertTrue(rig.core.getMainNode().isActive(), "The network should run before its power is gone");
            var energy = rig.core.getMainNode().getGrid().getEnergyService();
            energy.extractAEPower(1.0e9, Actionable.MODULATE, PowerMultiplier.ONE);
            helper.assertTrue(energy.extractAEPower(1.0, Actionable.SIMULATE, PowerMultiplier.ONE) < 0.01, "The network should be out of power");
            finishedSlotEveryWay(rig, "No power, ", () -> helper.assertTrue(!rig.core.getStasisStack().isEmpty(),
                    rig.what + "the finished craft should stay in the window"));
        });
    }

    /** Every click and AE2 packet on the finished-craft slot, for each thing the cursor may hold. */
    private static void finishedSlotEveryWay(Rig rig, String why, Runnable after) {
        rig.open(Window.CORE, false);
        int slots = rig.player.containerMenu.slots.size();
        for (int slot = 0; slot < slots; slot++) {
            if (!rig.finishedSlot(slot)) continue;
            int s = slot;
            for (ItemStack cursor : cursors()) {
                rig.what = why + cursor + " in hand, ";
                for (ClickType type : ClickType.values()) {
                    if (type == ClickType.QUICK_CRAFT) continue;
                    for (int button : type == ClickType.SWAP ? new int[]{0, 2, Inventory.SLOT_OFFHAND} : new int[]{0, 1}) {
                        rig.prepare(cursor.copy(), false);
                        rig.balanced(s, type + " " + button, () -> rig.click(s, button, type));
                        after.run();
                    }
                }
                for (InventoryAction action : InventoryAction.values()) {
                    if (action == InventoryAction.SET_FILTER) continue;
                    rig.prepare(cursor.copy(), false);
                    rig.balanced(s, "AE2 action " + action, () -> new InventoryActionPacket(action, s, 0L).handleOnServer(rig.player));
                    after.run();
                }
                rig.prepare(cursor.copy(), false);
                for (int other = 0; other < slots; other++) {
                    int to = other;
                    rig.balanced(s, "swap packet with slot " + to, () -> new SwapSlotsPacket(s, to).handleOnServer(rig.player));
                    rig.balanced(s, "swap packet from slot " + to, () -> new SwapSlotsPacket(to, s).handleOnServer(rig.player));
                    after.run();
                }
            }
        }
    }
}

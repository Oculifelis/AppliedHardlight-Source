package dev.oculifelis.appliedhardlight.test;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.mojang.authlib.GameProfile;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.MemoryCards;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.BridgeTileStyle;
import dev.oculifelis.appliedhardlight.menu.BridgeProjectorMenu;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.UUID;

/** Each Bridge Projector's own pattern: saving, syncing, the window buttons and the server default. */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class BridgePatternGameTests {

    private static final BlockPos FIRST = new BlockPos(2, 2, 2);
    private static final BlockPos SECOND = new BlockPos(7, 2, 2);
    private static final String KEY = "bridgePattern";

    private static void place(GameTestHelper helper, BlockPos p) {
        helper.setBlock(p.north(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(p, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState().setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
    }

    private static BridgeProjectorBlockEntity projector(GameTestHelper helper, BlockPos p) {
        return (BridgeProjectorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(p));
    }

    private static void expect(GameTestHelper helper, BridgeTileStyle wanted, BridgeTileStyle got, String what) {
        helper.assertTrue(wanted == got, what + ": expected " + wanted + ", got " + got);
    }

    /** A second projector that has read {@code tag}, the way a reloaded chunk or a client does. */
    private static BridgeProjectorBlockEntity load(GameTestHelper helper, BridgeProjectorBlockEntity from, CompoundTag tag) {
        BridgeProjectorBlockEntity copy = new BridgeProjectorBlockEntity(from.getBlockPos(), from.getBlockState());
        copy.loadWithComponents(tag, helper.getLevel().registryAccess());
        return copy;
    }

    private static ServerPlayer join(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "bridge_pattern"), false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        player.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.getInventory().clearContent();
        return player;
    }

    /** Sends a button press through the server's own packet handler, with the checks a real client meets. */
    private static void press(ServerPlayer player, int window, int button) {
        player.connection.handleContainerButtonClick(new ServerboundContainerButtonClickPacket(window, button));
    }

    /** Every pattern is written to the save by name and reads back. The change marks the chunk for saving. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bridgePatternSavesAndReloads(GameTestHelper helper) {
        place(helper, FIRST);
        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = projector(helper, FIRST);
            for (BridgeTileStyle style : BridgeTileStyle.values()) {
                be.setBridgePattern(style);
                CompoundTag saved = be.saveWithoutMetadata(helper.getLevel().registryAccess());
                String name = saved.getString(KEY);
                helper.assertTrue(style.name().equals(name), "The save should name " + style + ", got '" + name + "'");
                expect(helper, style, load(helper, be, saved).getBridgePattern(), "A saved pattern should load back");
            }
            var chunk = helper.getLevel().getChunkAt(be.getBlockPos());
            chunk.setUnsaved(false);
            be.setBridgePattern(BridgeTileStyle.HEX);
            helper.assertTrue(chunk.isUnsaved(), "A new pattern should mark the chunk for saving");
            helper.succeed();
        });
    }

    /** A save with a pattern this version does not know, or with none, loads as Classic and keeps its other settings. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bridgePatternUnknownNameIsClassic(GameTestHelper helper) {
        place(helper, FIRST);
        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = projector(helper, FIRST);
            be.setMode(BridgeProjectorBlockEntity.Mode.BARRIER);
            be.setBridgePattern(BridgeTileStyle.SCAN);
            CompoundTag unknown = be.saveWithoutMetadata(helper.getLevel().registryAccess());
            unknown.putString(KEY, "NO_SUCH_PATTERN");
            BridgeProjectorBlockEntity copy = load(helper, be, unknown);
            expect(helper, BridgeTileStyle.CLASSIC, copy.getBridgePattern(), "An unknown pattern");
            helper.assertTrue(copy.getMode() == BridgeProjectorBlockEntity.Mode.BARRIER, "An unknown pattern should not cost the mode, got " + copy.getMode());
            CompoundTag missing = be.saveWithoutMetadata(helper.getLevel().registryAccess());
            missing.remove(KEY);
            expect(helper, BridgeTileStyle.CLASSIC, load(helper, be, missing).getBridgePattern(), "A save without a pattern");
            helper.succeed();
        });
    }

    /** The pattern is in the data every client gets with the chunk and again after a change. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bridgePatternReachesClients(GameTestHelper helper) {
        place(helper, FIRST);
        helper.runAfterDelay(5, () -> {
            BridgeProjectorBlockEntity be = projector(helper, FIRST);
            for (BridgeTileStyle style : new BridgeTileStyle[]{BridgeTileStyle.CIRCUIT, BridgeTileStyle.BRAIDED_ENERGY, BridgeTileStyle.CLASSIC}) {
                be.setBridgePattern(style);
                CompoundTag chunkData = be.getUpdateTag(helper.getLevel().registryAccess());
                String name = chunkData.getString(KEY);
                helper.assertTrue(style.name().equals(name), "The chunk data should name " + style + ", got '" + name + "'");
                expect(helper, style, load(helper, be, chunkData).getBridgePattern(), "A client that reads the chunk data");
                helper.assertTrue(be.getUpdatePacket() instanceof ClientboundBlockEntityDataPacket, "The projector should have an update packet");
                CompoundTag packetData = ((ClientboundBlockEntityDataPacket) be.getUpdatePacket()).getTag();
                helper.assertTrue(packetData != null && style.name().equals(packetData.getString(KEY)), "The update packet should name " + style);
            }
            helper.succeed();
        });
    }

    /** The two window buttons step through all patterns, wrap at both ends and leave the mode and redstone setting alone. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bridgePatternButtonsStepAndWrap(GameTestHelper helper) {
        place(helper, FIRST);
        helper.runAfterDelay(5, () -> {
            ServerPlayer player = join(helper);
            try {
                BridgeProjectorBlockEntity be = projector(helper, FIRST);
                be.setBridgePattern(BridgeTileStyle.CLASSIC);
                var mode = be.getMode();
                var redstone = be.getRedstoneMode();
                BridgeProjectorMenu.open(player, be);
                helper.assertTrue(player.containerMenu instanceof BridgeProjectorMenu, "The projector's window should open");
                BridgeProjectorMenu menu = (BridgeProjectorMenu) player.containerMenu;
                BridgeTileStyle[] all = BridgeTileStyle.values();
                for (int i = 1; i <= all.length; i++) {
                    press(player, menu.containerId, BridgeProjectorMenu.BUTTON_NEXT_PATTERN);
                    expect(helper, all[i % all.length], be.getBridgePattern(), "Press " + i + " of the next button");
                    menu.broadcastChanges();
                    expect(helper, all[i % all.length], menu.getBridgePattern(), "The window after press " + i);
                }
                for (int i = 1; i <= all.length; i++) {
                    press(player, menu.containerId, BridgeProjectorMenu.BUTTON_PREV_PATTERN);
                    expect(helper, all[all.length - i], be.getBridgePattern(), "Press " + i + " of the previous button");
                }
                helper.assertTrue(be.getMode() == mode && be.getRedstoneMode() == redstone, "The pattern buttons should not touch the mode or redstone setting");
                press(player, menu.containerId, BridgeProjectorMenu.BUTTON_NEXT_MODE);
                expect(helper, BridgeTileStyle.CLASSIC, be.getBridgePattern(), "The mode button should leave the pattern alone");
                helper.assertTrue(!menu.clickMenuButton(player, 99), "An unknown button should be refused");
            } finally {
                leave(helper, player);
            }
            helper.succeed();
        });
    }

    /** Presses from a spectator, for another window or after the window closed change nothing on the server. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bridgePatternButtonsNeedPermission(GameTestHelper helper) {
        place(helper, FIRST);
        helper.runAfterDelay(5, () -> {
            ServerPlayer player = join(helper);
            try {
                BridgeProjectorBlockEntity be = projector(helper, FIRST);
                be.setBridgePattern(BridgeTileStyle.WEAVE);
                press(player, player.containerMenu.containerId, BridgeProjectorMenu.BUTTON_NEXT_PATTERN);
                expect(helper, BridgeTileStyle.WEAVE, be.getBridgePattern(), "A press without the window open");
                BridgeProjectorMenu.open(player, be);
                helper.assertTrue(player.containerMenu instanceof BridgeProjectorMenu, "The projector's window should open");
                int window = player.containerMenu.containerId;
                for (int button : new int[]{BridgeProjectorMenu.BUTTON_NEXT_PATTERN, BridgeProjectorMenu.BUTTON_PREV_PATTERN}) {
                    press(player, window + 1, button);
                    expect(helper, BridgeTileStyle.WEAVE, be.getBridgePattern(), "A press for another window");
                    player.setGameMode(GameType.SPECTATOR);
                    press(player, window, button);
                    expect(helper, BridgeTileStyle.WEAVE, be.getBridgePattern(), "A spectator's press");
                    player.setGameMode(GameType.SURVIVAL);
                }
                // The same window works once the player may use it, so the checks above were not passing by accident.
                press(player, window, BridgeProjectorMenu.BUTTON_NEXT_PATTERN);
                expect(helper, BridgeTileStyle.DATA_RAIN, be.getBridgePattern(), "A survival player's press");
                player.closeContainer();
                press(player, window, BridgeProjectorMenu.BUTTON_NEXT_PATTERN);
                expect(helper, BridgeTileStyle.DATA_RAIN, be.getBridgePattern(), "A press after the window closed");
            } finally {
                leave(helper, player);
            }
            helper.succeed();
        });
    }

    /** Two projectors keep their own patterns, and a press in one window leaves the other projector alone. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bridgePatternIsPerProjector(GameTestHelper helper) {
        place(helper, FIRST);
        place(helper, SECOND);
        helper.runAfterDelay(5, () -> {
            projector(helper, FIRST).setBridgePattern(BridgeTileStyle.HEX);
            projector(helper, SECOND).setBridgePattern(BridgeTileStyle.RUNE_GLYPHS);
        });
        helper.runAfterDelay(30, () -> {
            BridgeProjectorBlockEntity a = projector(helper, FIRST);
            BridgeProjectorBlockEntity b = projector(helper, SECOND);
            expect(helper, BridgeTileStyle.HEX, a.getBridgePattern(), "The first projector");
            expect(helper, BridgeTileStyle.RUNE_GLYPHS, b.getBridgePattern(), "The second projector");
            ServerPlayer player = join(helper);
            try {
                BridgeProjectorMenu.open(player, b);
                press(player, player.containerMenu.containerId, BridgeProjectorMenu.BUTTON_NEXT_PATTERN);
            } finally {
                leave(helper, player);
            }
            expect(helper, BridgeTileStyle.HEX, a.getBridgePattern(), "The first projector after a press on the second");
            expect(helper, BridgeTileStyle.HERRINGBONE, b.getBridgePattern(), "The second projector after its press");
            helper.succeed();
        });
    }

    /** A Memory Card carries the pattern to another projector with the other settings. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bridgePatternCopiesByMemoryCard(GameTestHelper helper) {
        place(helper, FIRST);
        place(helper, SECOND);
        helper.runAfterDelay(5, () -> {
            projector(helper, FIRST).setBridgePattern(BridgeTileStyle.CRYSTAL_FACETS);
            projector(helper, SECOND).setBridgePattern(BridgeTileStyle.CLASSIC);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            var card = AEItems.MEMORY_CARD.stack();
            player.setShiftKeyDown(true);
            MemoryCards.use(helper.getLevel(), helper.absolutePos(FIRST), player, card);
            player.setShiftKeyDown(false);
            MemoryCards.use(helper.getLevel(), helper.absolutePos(SECOND), player, card);
            expect(helper, BridgeTileStyle.CRYSTAL_FACETS, projector(helper, SECOND).getBridgePattern(), "The projector that got the card's settings");
            expect(helper, BridgeTileStyle.CRYSTAL_FACETS, projector(helper, FIRST).getBridgePattern(), "The projector the card was saved from");
            helper.succeed();
        });
    }

    /** A projector placed in the world starts with the server's default. Changing the default leaves placed ones alone. */
    // The default is one value for the whole server, so this runs in a batch of its own.
    @GameTest(template = "empty", timeoutTicks = 200, batch = "bridge_pattern_default")
    public static void bridgePatternDefaultFromServerConfig(GameTestHelper helper) {
        BridgeTileStyle before = AHConfig.DEFAULT_BRIDGE_PATTERN.get();
        AHConfig.DEFAULT_BRIDGE_PATTERN.set(BridgeTileStyle.STARFIELD);
        place(helper, FIRST);
        helper.runAfterDelay(5, () -> {
            try {
                expect(helper, BridgeTileStyle.STARFIELD, projector(helper, FIRST).getBridgePattern(), "A new projector with the default set to STARFIELD");
            } finally {
                AHConfig.DEFAULT_BRIDGE_PATTERN.set(BridgeTileStyle.CLASSIC);
            }
            place(helper, SECOND);
        });
        helper.runAfterDelay(10, () -> {
            try {
                expect(helper, BridgeTileStyle.CLASSIC, projector(helper, SECOND).getBridgePattern(), "A new projector with the default set to CLASSIC");
                expect(helper, BridgeTileStyle.STARFIELD, projector(helper, FIRST).getBridgePattern(), "A placed projector after the default changed");
            } finally {
                AHConfig.DEFAULT_BRIDGE_PATTERN.set(before);
            }
            helper.succeed();
        });
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        player.closeContainer();
        helper.getLevel().getServer().getPlayerList().remove(player);
    }
}

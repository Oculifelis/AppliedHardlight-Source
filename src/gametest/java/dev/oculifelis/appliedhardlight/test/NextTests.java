package dev.oculifelis.appliedhardlight.test;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.data.BridgeClaims;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTest;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 1.1.0 fixes: audit findings 18, 19, 20, 22, 24, 26 and Holo Sign channel use. */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class NextTests {

    // ---- audit 19 and 24: a blocked Holo-Core keeps its output and retries; each craft fires AE2's auto-craft event
    private static final java.util.concurrent.atomic.AtomicInteger BIRCH_CRAFT_EVENTS = new java.util.concurrent.atomic.AtomicInteger();
    private static boolean listening;

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void holoCoreWaitsWhenBlockedAndFiresCraftEvent(GameTestHelper helper) {
        if (!listening) {
            listening = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                    (net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent e) -> {
                        if (e.getCrafting().is(Items.BIRCH_PLANKS) && !e.getInventory().isEmpty()) BIRCH_CRAFT_EVENTS.incrementAndGet();
                    });
        }
        int before = BIRCH_CRAFT_EVENTS.get();
        BlockPos pCell = new BlockPos(1, 2, 2);
        BlockPos pCore = new BlockPos(2, 2, 2);
        BlockPos pBack = new BlockPos(2, 2, 3);
        helper.setBlock(pCell, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.runAfterDelay(20, () -> {
            HoloCoreBlockEntity core = ((HoloCoreBlockEntity) helper.getBlockEntity(pCore));
            core.getUpgrades().addItems(AEItems.SPEED_CARD.stack(4));
            appeng.api.crafting.IPatternDetails details = HardlightTestCompat.planksPattern(helper.getLevel(), "birch_planks", Items.BIRCH_LOG, Items.BIRCH_PLANKS);
            helper.assertTrue(details != null, "Birch planks pattern should decode");
            appeng.api.stacks.KeyCounter[] table = new appeng.api.stacks.KeyCounter[details.getInputs().length];
            for (int i = 0; i < table.length; i++) {
                table[i] = new appeng.api.stacks.KeyCounter();
                var input = details.getInputs()[i];
                table[i].add(input.getPossibleInputs()[0].what(), input.getMultiplier());
            }
            helper.assertTrue(core.pushPattern(details, table, Direction.SOUTH), "The core should take the pushed pattern");
        });
        helper.runAfterDelay(51, () -> {
            HoloCoreBlockEntity core = ((HoloCoreBlockEntity) helper.getBlockEntity(pCore));
            helper.assertTrue(core.getHeldOutputCount() > 0, "The finished planks should wait in the core");
            // only this test crafts birch planks, so the event comes from this core
            helper.assertTrue(BIRCH_CRAFT_EVENTS.get() == before + 1,
                    "The craft should fire the item-crafted event with its inputs, as AE2's Molecular Assembler does");
            helper.setBlock(pBack, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        });
        helper.runAfterDelay(75, () -> {
            helper.assertTrue(((HoloCoreBlockEntity) helper.getBlockEntity(pCore)).getHeldOutputCount() == 0,
                    "Once the push face has room the planks should leave");
            helper.succeed();
        });
    }

    // ---- audit 18: a route that never reaches a receiver lights no mirror and publishes no path
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void brokenBeamLeavesMirrorsDark(GameTestHelper helper) {
        BlockPos pCell = new BlockPos(1, 2, 1);
        BlockPos pEmitA = new BlockPos(1, 2, 2);
        BlockPos pMirror = new BlockPos(1, 2, 6);
        BlockPos pEmitB = new BlockPos(5, 2, 6);
        BlockPos pStone = new BlockPos(5, 2, 7);
        helper.setBlock(pCell, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pEmitA, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.setBlock(pMirror, AHBlocks.FLUIX_MIRROR.get().defaultBlockState());
        helper.setBlock(pEmitB, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.setBlock(pStone, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        helper.runAfterDelay(10, () -> {
            ((FluixMirrorBlockEntity) helper.getBlockEntity(pMirror)).setNextTargetPos(helper.absolutePos(pStone));
            ((HardlightEmitterBlockEntity) helper.getBlockEntity(pEmitA)).setNextHopPos(helper.absolutePos(pMirror));
        });
        helper.runAfterDelay(35, () -> {
            HardlightEmitterBlockEntity a = ((HardlightEmitterBlockEntity) helper.getBlockEntity(pEmitA));
            a.refreshOpticalLink();
            helper.assertFalse(a.isBeamActive(), "A route ending on stone should not be active");
            helper.assertTrue(a.getResolvedPath().isEmpty(), "A broken route should publish no path");
            helper.assertFalse(((FluixMirrorBlockEntity) helper.getBlockEntity(pMirror)).isLit(), "A mirror on a broken route should stay dark");
            ((FluixMirrorBlockEntity) helper.getBlockEntity(pMirror)).setNextTargetPos(helper.absolutePos(pEmitB));
        });
        helper.runAfterDelay(60, () -> {
            HardlightEmitterBlockEntity a = ((HardlightEmitterBlockEntity) helper.getBlockEntity(pEmitA));
            a.refreshOpticalLink();
            helper.assertTrue(a.isBeamActive() && a.getResolvedPath().size() == 3, "The finished route should go live");
            helper.assertTrue(((FluixMirrorBlockEntity) helper.getBlockEntity(pMirror)).isLit(), "The mirror should light once the route reaches a receiver");
            helper.succeed();
        });
    }

    // ---- audit 20: a beam is drawn by the distance to its path, not to its source
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void beamCullingMeasuresThePath(GameTestHelper helper) {
        List<BlockPos> path = List.of(new BlockPos(0, 64, 0), new BlockPos(200, 64, 0), new BlockPos(200, 64, 200));
        helper.assertTrue(HardlightEmitterBlockEntity.pathWithin(path, new Vec3(150, 64, 40), 64), "A player beside the middle of a long beam should see it");
        helper.assertTrue(HardlightEmitterBlockEntity.pathWithin(path, new Vec3(240, 64, 190), 64), "A player beside the far end should see it");
        helper.assertFalse(HardlightEmitterBlockEntity.pathWithin(path, new Vec3(100, 64, 120), 64), "A player far from every segment should not");
        helper.succeed();
    }

    // ---- audit 26: tiles released in unloaded chunks wait by chunk
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void bridgeClaimsWaitByChunk(GameTestHelper helper) {
        var level = helper.getLevel();
        var claims = BridgeClaims.get(level);
        int base = claims.pendingCount();
        int baseChunks = claims.pendingChunkCount();
        BlockPos projector = new BlockPos(29_000_000, 70, 29_000_000);
        BlockPos[] far = {new BlockPos(29_000_001, 70, 29_000_000), new BlockPos(29_000_002, 70, 29_000_000), new BlockPos(29_000_100, 70, 29_000_000)};
        helper.assertFalse(level.isLoaded(far[0]), "The far tiles should be in unloaded chunks");
        for (BlockPos p : far) claims.claim(projector, p);
        for (BlockPos p : far) claims.release(level, projector, p);
        helper.assertTrue(claims.pendingCount() == base + 3, "Three released tiles should wait");
        helper.assertTrue(claims.pendingChunkCount() == baseChunks + 2, "They should wait in two chunk entries");
        for (BlockPos p : far) claims.claim(projector, p);
        helper.assertTrue(claims.pendingCount() == base && claims.pendingChunkCount() == baseChunks, "Claiming again should cancel the waits");
        for (BlockPos p : far) claims.release(level, projector, p);
        for (BlockPos p : far) claims.claim(projector, p);
        helper.succeed();
    }

    // ---- audit 22: each machine's advancement hangs off the root, so it is earned with any other group off
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void advancementsHangOffTheRoot(GameTestHelper helper) {
        var advancements = helper.getLevel().getServer().getAdvancements();
        for (String name : new String[]{"hardlight_bridge", "holo_core", "grid_holotable", "optical_bridge", "prism_theme"}) {
            var holder = advancements.get(AppliedHardlightMod.id(name));
            helper.assertTrue(holder != null, "Advancement " + name + " should load");
            helper.assertTrue(AppliedHardlightMod.id("root").equals(holder.value().parent().orElse(null)),
                    "Advancement " + name + " should hang off the root");
            helper.assertTrue(!holder.value().parent().orElseThrow().toString().contains("optical"), name + " should not need the optical group");
        }
        helper.succeed();
    }

    // ---- Holo Sign channels: as AE2 monitors, each sign takes one; an ad-hoc network shuts down past 8
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void holoSignsFollowAdHocChannelLimit(GameTestHelper helper) {
        helper.setBlock(new BlockPos(0, 2, 1), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        BlockState sign = AHBlocks.HOLO_SIGN.get().defaultBlockState().setValue(HoloSignBlock.FACING, Direction.NORTH);
        for (int x = 1; x <= 8; x++) helper.setBlock(new BlockPos(x, 2, 1), sign);
        helper.runAfterDelay(60, () -> {
            for (int x = 1; x <= 8; x++) {
                helper.assertTrue(((HoloSignBlockEntity) helper.getBlockEntity(new BlockPos(x, 2, 1))).getMainNode().isActive(),
                        "With 8 signs on an ad-hoc network sign " + x + " should be online");
            }
            helper.setBlock(new BlockPos(9, 2, 1), sign);
        });
        helper.runAfterDelay(120, () -> {
            for (int x = 1; x <= 9; x++) {
                helper.assertFalse(((HoloSignBlockEntity) helper.getBlockEntity(new BlockPos(x, 2, 1))).getMainNode().isActive(),
                        "A ninth channel device shuts an ad-hoc network down, as in AE2; sign " + x + " should be offline");
            }
            helper.setBlock(new BlockPos(9, 2, 1), Blocks.AIR.defaultBlockState());
        });
        helper.runAfterDelay(180, () -> {
            for (int x = 1; x <= 8; x++) {
                helper.assertTrue(((HoloSignBlockEntity) helper.getBlockEntity(new BlockPos(x, 2, 1))).getMainNode().isActive(),
                        "Back to 8 signs, sign " + x + " should be online again");
            }
            helper.succeed();
        });
    }

    // ---- audit 24b: taking away a linked receiver on the controller's side leaves no network running around it
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void removedReceiverLeavesNoNetwork(GameTestHelper helper) {
        BlockPos pSender = new BlockPos(1, 2, 1);
        BlockPos pReceiver = new BlockPos(1, 2, 5);
        BlockPos pController = new BlockPos(1, 2, 6);
        BlockPos pCell = new BlockPos(1, 2, 7);
        helper.setBlock(pSender, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.setBlock(pReceiver, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
        helper.setBlock(pController, AEBlocks.CONTROLLER.block().defaultBlockState());
        helper.setBlock(pCell, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        appeng.api.networking.IGridNode[] removed = new appeng.api.networking.IGridNode[1];
        helper.runAfterDelay(10, () -> ((HardlightEmitterBlockEntity) helper.getBlockEntity(pSender)).setNextHopPos(helper.absolutePos(pReceiver)));
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(((HardlightEmitterBlockEntity) helper.getBlockEntity(pSender)).isBeamActive(), "The beam should link the two emitters");
            removed[0] = ((HardlightEmitterBlockEntity) helper.getBlockEntity(pReceiver)).getMainNode().getNode();
            helper.assertTrue(removed[0] != null, "The receiver should be on the network");
            boolean fromReceiver = false;
            for (var link : ((HardlightEmitterBlockEntity) helper.getBlockEntity(pSender)).getMainNode().getNode().getConnections()) fromReceiver |= link.a() == removed[0];
            helper.assertTrue(fromReceiver, "The link should run from the receiver, which is nearer the controller");
            helper.setBlock(pReceiver, Blocks.AIR.defaultBlockState());
        });
        helper.runAfterDelay(150, () -> {
            helper.assertFalse(((HardlightEmitterBlockEntity) helper.getBlockEntity(pSender)).isBeamActive(), "The beam should be off without its receiver");
            for (appeng.me.Grid grid : appeng.hooks.ticking.TickHandler.instance().getGridList()) {
                for (var node : grid.getNodes()) {
                    helper.assertTrue(node != removed[0], "The removed receiver should not have a network of its own");
                }
            }
            helper.succeed();
        });
    }

    /** AE2's Network Tool panel starts below the Holo Core's card slots (10 pixels of frame, 18 a card). */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void holoCoreToolPanelClearsCards(GameTestHelper helper) {
        com.google.gson.JsonObject style;
        try (var in = HoloCoreBlockEntity.class.getResourceAsStream("/assets/ae2/screens/appliedhardlight_holo_core.json")) {
            style = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        helper.assertTrue(style.has("widgets") && style.getAsJsonObject("widgets").has("toolbox"),
                "The Holo Core window should place the Network Tool panel itself");
        int cardsEnd = 10 + 18 * HoloCoreBlockEntity.ACCELERATION_SLOTS;
        int panel = style.getAsJsonObject("widgets").getAsJsonObject("toolbox").get("top").getAsInt();
        int slots = style.getAsJsonObject("slots").getAsJsonObject("TOOLBOX").get("top").getAsInt();
        helper.assertTrue(panel >= cardsEnd, "The Network Tool panel starts at " + panel + ", over the cards that end at " + cardsEnd);
        helper.assertTrue(slots > panel, "The Network Tool's slots should sit inside its panel");
        helper.succeed();
    }
}

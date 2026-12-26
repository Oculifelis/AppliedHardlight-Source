package dev.oculifelis.appliedhardlight.gametest;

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

/** 1.1.0 fixes: audit findings 18, 19, 20, 22, 24, 26 and Holo Sign channel use. */
public final class NextTests {
    private NextTests() {}

    // ---- audit 19 and 24: a blocked Holo-Core keeps its output and retries; each craft fires AE2's auto-craft event
    private static final java.util.concurrent.atomic.AtomicInteger BIRCH_CRAFT_EVENTS = new java.util.concurrent.atomic.AtomicInteger();
    private static boolean listening;

    // registered as holo_core_waits_when_blocked_and_fires_craft_event (120 ticks)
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
            HoloCoreBlockEntity core = helper.getBlockEntity(pCore, HoloCoreBlockEntity.class);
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
            HoloCoreBlockEntity core = helper.getBlockEntity(pCore, HoloCoreBlockEntity.class);
            helper.assertTrue(core.getHeldOutputCount() > 0, "The finished planks should wait in the core");
            // only this test crafts birch planks, so the event comes from this core
            helper.assertTrue(BIRCH_CRAFT_EVENTS.get() == before + 1,
                    "The craft should fire the item-crafted event with its inputs, as AE2's Molecular Assembler does");
            helper.setBlock(pBack, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        });
        helper.runAfterDelay(75, () -> {
            helper.assertTrue(helper.getBlockEntity(pCore, HoloCoreBlockEntity.class).getHeldOutputCount() == 0,
                    "Once the push face has room the planks should leave");
            helper.succeed();
        });
    }

    // ---- audit 18: a route that never reaches a receiver lights no mirror and publishes no path
    // registered as broken_beam_leaves_mirrors_dark (100 ticks)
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
            helper.getBlockEntity(pMirror, FluixMirrorBlockEntity.class).setNextTargetPos(helper.absolutePos(pStone));
            helper.getBlockEntity(pEmitA, HardlightEmitterBlockEntity.class).setNextHopPos(helper.absolutePos(pMirror));
        });
        helper.runAfterDelay(35, () -> {
            HardlightEmitterBlockEntity a = helper.getBlockEntity(pEmitA, HardlightEmitterBlockEntity.class);
            a.refreshOpticalLink();
            helper.assertFalse(a.isBeamActive(), "A route ending on stone should not be active");
            helper.assertTrue(a.getResolvedPath().isEmpty(), "A broken route should publish no path");
            helper.assertFalse(helper.getBlockEntity(pMirror, FluixMirrorBlockEntity.class).isLit(), "A mirror on a broken route should stay dark");
            helper.getBlockEntity(pMirror, FluixMirrorBlockEntity.class).setNextTargetPos(helper.absolutePos(pEmitB));
        });
        helper.runAfterDelay(60, () -> {
            HardlightEmitterBlockEntity a = helper.getBlockEntity(pEmitA, HardlightEmitterBlockEntity.class);
            a.refreshOpticalLink();
            helper.assertTrue(a.isBeamActive() && a.getResolvedPath().size() == 3, "The finished route should go live");
            helper.assertTrue(helper.getBlockEntity(pMirror, FluixMirrorBlockEntity.class).isLit(), "The mirror should light once the route reaches a receiver");
            helper.succeed();
        });
    }

    // ---- audit 20: a beam is drawn by the distance to its path, not to its source
    // registered as beam_culling_measures_the_path (20 ticks)
    public static void beamCullingMeasuresThePath(GameTestHelper helper) {
        List<BlockPos> path = List.of(new BlockPos(0, 64, 0), new BlockPos(200, 64, 0), new BlockPos(200, 64, 200));
        helper.assertTrue(HardlightEmitterBlockEntity.pathWithin(path, new Vec3(150, 64, 40), 64), "A player beside the middle of a long beam should see it");
        helper.assertTrue(HardlightEmitterBlockEntity.pathWithin(path, new Vec3(240, 64, 190), 64), "A player beside the far end should see it");
        helper.assertFalse(HardlightEmitterBlockEntity.pathWithin(path, new Vec3(100, 64, 120), 64), "A player far from every segment should not");
        helper.succeed();
    }

    // ---- audit 26: tiles released in unloaded chunks wait by chunk
    // registered as bridge_claims_wait_by_chunk (20 ticks)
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
    // registered as advancements_hang_off_the_root (20 ticks)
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
    // registered as holo_signs_follow_ad_hoc_channel_limit (200 ticks)
    public static void holoSignsFollowAdHocChannelLimit(GameTestHelper helper) {
        helper.setBlock(new BlockPos(0, 2, 1), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        BlockState sign = AHBlocks.HOLO_SIGN.get().defaultBlockState().setValue(HoloSignBlock.FACING, Direction.NORTH);
        for (int x = 1; x <= 8; x++) helper.setBlock(new BlockPos(x, 2, 1), sign);
        helper.runAfterDelay(60, () -> {
            for (int x = 1; x <= 8; x++) {
                helper.assertTrue(helper.getBlockEntity(new BlockPos(x, 2, 1), HoloSignBlockEntity.class).getMainNode().isActive(),
                        "With 8 signs on an ad-hoc network sign " + x + " should be online");
            }
            helper.setBlock(new BlockPos(9, 2, 1), sign);
        });
        helper.runAfterDelay(120, () -> {
            for (int x = 1; x <= 9; x++) {
                helper.assertFalse(helper.getBlockEntity(new BlockPos(x, 2, 1), HoloSignBlockEntity.class).getMainNode().isActive(),
                        "A ninth channel device shuts an ad-hoc network down, as in AE2; sign " + x + " should be offline");
            }
            helper.setBlock(new BlockPos(9, 2, 1), Blocks.AIR.defaultBlockState());
        });
        helper.runAfterDelay(180, () -> {
            for (int x = 1; x <= 8; x++) {
                helper.assertTrue(helper.getBlockEntity(new BlockPos(x, 2, 1), HoloSignBlockEntity.class).getMainNode().isActive(),
                        "Back to 8 signs, sign " + x + " should be online again");
            }
            helper.succeed();
        });
    }

    // ---- audit 24b: taking away a linked receiver on the controller's side leaves no network running around it
    // registered as removed_receiver_leaves_no_network (200 ticks)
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
        helper.runAfterDelay(10, () -> helper.getBlockEntity(pSender, HardlightEmitterBlockEntity.class).setNextHopPos(helper.absolutePos(pReceiver)));
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(helper.getBlockEntity(pSender, HardlightEmitterBlockEntity.class).isBeamActive(), "The beam should link the two emitters");
            removed[0] = helper.getBlockEntity(pReceiver, HardlightEmitterBlockEntity.class).getMainNode().getNode();
            helper.assertTrue(removed[0] != null, "The receiver should be on the network");
            boolean fromReceiver = false;
            for (var link : helper.getBlockEntity(pSender, HardlightEmitterBlockEntity.class).getMainNode().getNode().getConnections()) fromReceiver |= link.a() == removed[0];
            helper.assertTrue(fromReceiver, "The link should run from the receiver, which is nearer the controller");
            helper.setBlock(pReceiver, Blocks.AIR.defaultBlockState());
        });
        helper.runAfterDelay(150, () -> {
            helper.assertFalse(helper.getBlockEntity(pSender, HardlightEmitterBlockEntity.class).isBeamActive(), "The beam should be off without its receiver");
            for (appeng.me.Grid grid : appeng.hooks.ticking.TickHandler.instance().getGridList()) {
                for (var node : grid.getNodes()) {
                    helper.assertTrue(node != removed[0], "The removed receiver should not have a network of its own");
                }
            }
            helper.succeed();
        });
    }

    // ---- audit 24b: a projector saved on Minecraft 1.20.1 or 1.21.1 keeps its players and the way its room walls face
    // registered as older_projector_save_keeps_players_and_walls (20 ticks)
    public static void olderProjectorSaveKeepsPlayersAndWalls(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(5, 3, 2));
        var registries = helper.getLevel().registryAccess();
        java.util.UUID friend = java.util.UUID.fromString("0f3a5c1e-7b2d-4e6f-8a9b-1c2d3e4f5a6b");
        var ids = new net.minecraft.nbt.ListTag();
        ids.add(net.minecraft.nbt.StringTag.valueOf(friend.toString()));
        var walls = new net.minecraft.nbt.ListTag();
        walls.add(new net.minecraft.nbt.IntArrayTag(new int[]{at.getX() + 2, at.getY(), at.getZ(), Direction.Axis.Z.ordinal()}));
        var old = new net.minecraft.nbt.CompoundTag();
        old.put("Allowed", ids);
        old.put("AllowedByHand", ids.copy());
        old.put("RoomAxes", walls);
        // the second pass reads what this version wrote
        for (int pass = 0; pass < 2; pass++) {
            var projector = new dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity(at,
                    AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState());
            projector.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                    net.minecraft.util.ProblemReporter.DISCARDING, registries, old));
            old = projector.saveWithoutMetadata(registries);
            for (String key : new String[]{"Allowed", "AllowedByHand"}) {
                var kept = old.read(key, net.minecraft.core.UUIDUtil.CODEC.listOf()).orElse(List.of());
                helper.assertTrue(kept.equals(List.of(friend)), key + " should keep the player, got " + kept);
            }
            var wall = old.getListOrEmpty("RoomAxes").getCompoundOrEmpty(0);
            helper.assertTrue(wall.getIntOr("Axis", -1) == Direction.Axis.Z.ordinal()
                    && wall.read("Pos", BlockPos.CODEC).orElse(BlockPos.ZERO).equals(at.east(2)), "The wall should keep its place and facing, got " + wall);
        }
        helper.succeed();
    }

    /** AE2's Network Tool panel starts below the Holo Core's card slots (10 pixels of frame, 18 a card). */
    // registered as holo_core_tool_panel_clears_cards (20 ticks)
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

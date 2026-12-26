package dev.oculifelis.appliedhardlight.gametest;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.data.BridgeClaims;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Builds a small Hardlight base in a server world and checks it after a restart, so a world saved on one Minecraft
 * version can be opened on the next. Runs only with -Dappliedhardlight.oldWorld=make or check, then stops the server.
 */
@EventBusSubscriber(modid = "appliedhardlight_test")
public final class OldWorldProbe {
    private static final Logger LOG = LoggerFactory.getLogger("OldWorldProbe");
    private static final String MODE = System.getProperty("appliedhardlight.oldWorld", "");
    private static final Path FACTS = Path.of("oldworld-facts.txt");
    private static final int Y = 100;
    private static final BlockPos BRIDGE = new BlockPos(10, Y, 11);
    private static final BlockPos EMIT_A = new BlockPos(30, Y, 11);
    private static final BlockPos MIRROR = new BlockPos(30, Y, 15);
    private static final BlockPos EMIT_B = new BlockPos(34, Y, 15);
    private static final BlockPos TABLE = new BlockPos(35, Y, 15);
    private static final BlockPos FILTERED = new BlockPos(45, Y, 11);
    private static final BlockPos UNFILTERED = new BlockPos(45, Y, 20);
    private static final BlockPos CORE = new BlockPos(45, Y, 30);
    private static final BlockPos SIGN = new BlockPos(30, Y, 50);
    private static final BlockPos WALL = new BlockPos(1, Y, 50);
    private static final int WALL_WIDTH = 10;
    private static final int WALL_HEIGHT = 30;
    /** A bridge cell whose projector is gone, in a chunk nobody has loaded since. */
    private static final BlockPos STRAY = new BlockPos(1600, Y, 1600);

    private static final List<String> FAULTS = new ArrayList<>();
    private static int ticks;
    private static int waited;
    private static boolean released;

    private OldWorldProbe() {}

    /** Built on use: item keys cannot be made while mods are still loading. */
    private static AEKey[] filter() {
        return new AEKey[] {null, AEItemKey.of(Items.IRON_INGOT), null, AEFluidKey.of(Fluids.WATER), null, null,
                AEItemKey.of(Items.GOLD_INGOT)};
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (MODE.isEmpty()) return;
        ServerLevel level = event.getServer().overworld();
        ticks++;
        try {
            boolean done = MODE.equals("make") ? make(level) : check(level);
            if (!done) return;
        } catch (Exception e) {
            LOG.error("Old world run stopped", e);
            FAULTS.add(e.toString());
        }
        FAULTS.forEach(f -> LOG.error("SELFTEST FAIL {}", f));
        LOG.info("SELFTEST {} old world {}: {} faults", FAULTS.isEmpty() ? "PASS" : "FAIL", MODE, FAULTS.size());
        ticks = Integer.MIN_VALUE;
        event.getServer().halt(false);
    }

    private static void want(boolean ok, String fault) {
        if (!ok) FAULTS.add(fault);
    }

    private static void force(ServerLevel level) {
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) level.setChunkForced(x, z, true);
    }

    @SuppressWarnings("unchecked")
    private static <T> T at(ServerLevel level, BlockPos pos) {
        return (T) Objects.requireNonNull(level.getBlockEntity(pos), "nothing at " + pos);
    }

    private static boolean make(ServerLevel level) throws Exception {
        if (ticks < 0) return false;
        if (ticks == 1) {
            force(level);
            BlockState cell = AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState();
            level.setBlockAndUpdate(BRIDGE.north(), cell);
            level.setBlockAndUpdate(BRIDGE, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState()
                    .setValue(BridgeProjectorBlock.FACING, Direction.SOUTH));
            level.setBlockAndUpdate(EMIT_A.north(), cell);
            level.setBlockAndUpdate(EMIT_A, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
            level.setBlockAndUpdate(MIRROR, AHBlocks.FLUIX_MIRROR.get().defaultBlockState());
            level.setBlockAndUpdate(EMIT_B, AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState());
            level.setBlockAndUpdate(TABLE, AHBlocks.GRID_HOLOTABLE.get().defaultBlockState());
            for (BlockPos p : List.of(FILTERED, UNFILTERED)) {
                level.setBlockAndUpdate(p.below(), cell);
                level.setBlockAndUpdate(p, AHBlocks.HOLO_GRID_PROJECTOR.get().defaultBlockState());
            }
            level.setBlockAndUpdate(CORE.below(), cell);
            level.setBlockAndUpdate(CORE, AHBlocks.HOLO_CORE.get().defaultBlockState());
            BlockState sign = AHBlocks.HOLO_SIGN.get().defaultBlockState().setValue(HoloSignBlock.FACING, Direction.NORTH);
            level.setBlockAndUpdate(SIGN.south(), cell);
            level.setBlockAndUpdate(SIGN, sign);
            for (int x = 0; x < WALL_WIDTH; x++) {
                for (int y = 0; y < WALL_HEIGHT; y++) level.setBlockAndUpdate(WALL.offset(x, y, 0), sign);
            }
            level.getChunk(STRAY);
            level.setBlockAndUpdate(STRAY, AHBlocks.HARDLIGHT_TILE.get().defaultBlockState());
            BridgeClaims.get(level).claim(STRAY.north(200), STRAY);
        }
        if (ticks == 40) {
            BridgeProjectorBlockEntity bridge = at(level, BRIDGE);
            bridge.getUpgrades().addItems(AEItems.CAPACITY_CARD.stack(2));
            HoloCoreBlockEntity core = at(level, CORE);
            core.getUpgrades().addItems(AEItems.SPEED_CARD.stack(3));
            core.setShowcase(new ItemStack(Items.DIAMOND));
            HoloSignBlockEntity sign = at(level, SIGN);
            sign.setKey(AEItemKey.of(Items.EMERALD));
            HoloGridProjectorBlockEntity filtered = at(level, FILTERED);
            AEKey[] keys = filter();
            for (int i = 0; i < keys.length; i++) {
                if (keys[i] != null) filtered.getConfig().setStack(i, new GenericStack(keys[i], 1));
            }
            FluixMirrorBlockEntity mirror = at(level, MIRROR);
            mirror.setNextTargetPos(EMIT_B);
            HardlightEmitterBlockEntity emitter = at(level, EMIT_A);
            emitter.setNextHopPos(MIRROR);
        }
        if (ticks < 300) return false;
        if (!released) {
            if (level.isLoaded(STRAY)) {
                if (++waited > 6000) throw new IllegalStateException("the far chunk stays loaded");
                return false;
            }
            BridgeClaims.get(level).release(level, STRAY.north(200), STRAY);
            released = true;
        }
        BridgeProjectorBlockEntity bridge = at(level, BRIDGE);
        HardlightEmitterBlockEntity emitter = at(level, EMIT_A);
        want(bridge.getProjectedCount() >= 15, "the bridge has " + bridge.getProjectedCount() + " cells");
        want(emitter.isBeamActive(), "the beam is off");
        want(BridgeClaims.get(level).pendingCount() == 1, "cells waiting for removal: " + BridgeClaims.get(level).pendingCount());
        List<String> facts = new ArrayList<>();
        for (BlockPos p : bridge.getProjectedCells()) facts.add(p.getX() + " " + p.getY() + " " + p.getZ());
        Files.write(FACTS, facts);
        return true;
    }

    private static Set<BlockPos> savedCells() throws Exception {
        Set<BlockPos> out = new HashSet<>();
        for (String line : Files.readAllLines(FACTS)) {
            String[] p = line.trim().split(" ");
            out.add(new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])));
        }
        return out;
    }

    private static void checkBridge(ServerLevel level, String when) throws Exception {
        BridgeProjectorBlockEntity bridge = at(level, BRIDGE);
        Set<BlockPos> saved = savedCells();
        Set<BlockPos> now = new HashSet<>(bridge.getProjectedCells());
        want(now.equals(saved), when + ": the bridge had " + saved.size() + " cells and has " + now.size());
        int missing = 0, unowned = 0;
        for (BlockPos p : saved) {
            if (!level.getBlockState(p).is(AHBlocks.HARDLIGHT_TILE.get())) missing++;
            if (!BRIDGE.equals(BridgeClaims.get(level).decider(p))) unowned++;
        }
        want(missing == 0 && unowned == 0, when + ": " + missing + " bridge blocks gone, " + unowned + " without their projector");
    }

    private static boolean check(ServerLevel level) throws Exception {
        if (ticks < 0) return false;
        if (ticks == 1) {
            force(level);
            BridgeClaims claims = BridgeClaims.get(level);
            want(claims.pendingCount() == 1, "cells waiting for removal after loading: " + claims.pendingCount());
            checkBridge(level, "first tick");
        }
        if (ticks == 5) checkBridge(level, "tick 5");
        if (ticks < 200) return false;
        if (ticks == 200) {
            checkBridge(level, "tick 200");
            BridgeProjectorBlockEntity bridge = at(level, BRIDGE);
            want(bridge.getUpgrades().getInstalledUpgrades(AEItems.CAPACITY_CARD) == 2, "the projector lost its cards");
            HardlightEmitterBlockEntity emitter = at(level, EMIT_A);
            GridHolotableBlockEntity table = at(level, TABLE);
            want(emitter.isBeamActive() && emitter.getResolvedPath().size() == 3, "the beam should run over the mirror, on: "
                    + emitter.isBeamActive() + ", points: " + emitter.getResolvedPath().size());
            want(emitter.getMainNode().getGrid() != null && emitter.getMainNode().getGrid() == table.getMainNode().getGrid(),
                    "the beam should join both ends to one network");
            HoloGridProjectorBlockEntity filtered = at(level, FILTERED);
            AEKey[] keys = filter();
            for (int i = 0; i < filtered.getConfig().size(); i++) {
                AEKey key = i < keys.length ? keys[i] : null;
                want(Objects.equals(filtered.getConfig().getKey(i), key),
                        "filter slot " + i + " held " + key + " and holds " + filtered.getConfig().getKey(i));
            }
            HoloGridProjectorBlockEntity unfiltered = at(level, UNFILTERED);
            want(unfiltered.getFilter().isEmpty(), "the empty filter holds " + unfiltered.getFilter());
            HoloCoreBlockEntity core = at(level, CORE);
            want(core.getAccelerationCards() == 3 && core.getShowcaseStack().is(Items.DIAMOND), "the Core has "
                    + core.getAccelerationCards() + " cards and shows " + core.getShowcaseStack());
            HoloSignBlockEntity sign = at(level, SIGN);
            want(Objects.equals(sign.getKey(), AEItemKey.of(Items.EMERALD)), "the set sign shows " + sign.getKey());
            checkWall(level);
            level.getChunk(STRAY);
            want(level.getBlockState(STRAY).is(AHBlocks.HARDLIGHT_TILE.get()), "the stray cell was not in the old world");
            level.setChunkForced(STRAY.getX() >> 4, STRAY.getZ() >> 4, true);
        }
        if (ticks < 280) return false;
        want(level.getBlockState(STRAY).isAir() && BridgeClaims.get(level).pendingCount() == 0, "the stray cell should go once its chunk loads: "
                + level.getBlockState(STRAY) + ", waiting " + BridgeClaims.get(level).pendingCount());
        return true;
    }

    private static void checkWall(ServerLevel level) {
        Map<BlockPos, Integer> drawn = new HashMap<>();
        Set<Integer> totals = new HashSet<>();
        Direction right = HoloSignBlock.right(Direction.NORTH);
        int panels = 0;
        for (int x = 0; x < WALL_WIDTH; x++) {
            for (int y = 0; y < WALL_HEIGHT; y++) {
                HoloSignBlockEntity sign = at(level, WALL.offset(x, y, 0));
                panels++;
                if (!sign.isScreenOrigin()) continue;
                totals.add(sign.getScreenTotal());
                for (int v = 0; v < sign.getScreenHeight(); v++) {
                    for (int u = 0; u < sign.getScreenWidth(); u++) {
                        drawn.merge(WALL.offset(x, y, 0).relative(right, u).above(v), 1, Integer::sum);
                    }
                }
            }
        }
        long twice = drawn.values().stream().filter(n -> n > 1).count();
        want(drawn.size() == panels && twice == 0 && totals.equals(Set.of(panels)),
                "sign wall of " + panels + ": " + drawn.size() + " drawn, " + twice + " drawn more than once, sizes " + totals);
    }
}

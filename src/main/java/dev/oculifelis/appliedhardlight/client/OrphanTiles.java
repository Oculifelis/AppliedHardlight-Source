package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.HardlightTileBlock;
import dev.oculifelis.appliedhardlight.config.BridgeTileStyle;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.context.ContextKey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Draws bridge tiles and painted barrier panes whose projector is not drawing them, for example when the client has
 * the tiles' chunk but not the projector's. Painted cells have no block model, so without this they would be solid
 * but invisible. They are drawn in the default pattern and theme, since both live in the projector.
 */
public final class OrphanTiles {
    private static final int SCAN_TICKS = 20;
    private static final int MAX_TILES = 4096;

    /** What one chunk section holds. */
    private record Cells(List<BridgeTiles.Tile> tiles, List<BarrierPanes.Pane> panes) {}

    static final ContextKey<State> STATE = new ContextKey<>(AppliedHardlightMod.id("orphan_tiles"));

    /** What one frame draws. The section map is replaced on each scan, never changed. */
    record State(Map<Long, Cells> sections, BridgeTiles.Skin skin, BridgeTiles.Skin paneSkin, double loopTime, Vec3 cam) {}

    private static Map<Long, Cells> bySection = Map.of();
    private static final BridgeTiles SKINS = new BridgeTiles();
    private static long scannedAt = Long.MIN_VALUE;
    private static Level scannedLevel;

    private enum Part { FLOOR, RIM, PANE }

    private OrphanTiles() {}

    @Nullable
    static State extract(ClientLevel level, Vec3 cam, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            bySection = Map.of();
            scannedLevel = null;
            return null;
        }
        long now = level.getGameTime();
        if (level != scannedLevel || now < scannedAt || now - scannedAt >= SCAN_TICKS) {
            scan(level, mc.player.blockPosition(), mc.options.getEffectiveRenderDistance(), now);
            scannedLevel = level;
            scannedAt = now;
        }
        if (bySection.isEmpty()) return null;
        BridgeTiles.Skin skin = SKINS.skin(BridgeTileStyle.CLASSIC, HardlightTheme.DEFAULT_ID);
        BridgeTiles.Skin paneSkin = SKINS.paneSkin(HardlightTheme.DEFAULT_ID);
        return skin == null || paneSkin == null ? null : new State(bySection, skin, paneSkin,
                BridgeTiles.loopTime(now, partialTick), cam);
    }

    static void submit(PoseStack pose, SubmitNodeCollector collector, State s) {
        for (Part part : Part.values()) {
            for (var e : s.sections().entrySet()) draw(pose, collector, e.getKey(), e.getValue(), s, part);
        }
    }

    private static void draw(PoseStack pose, SubmitNodeCollector collector, long section,
                             Cells cells, State s, Part part) {
        if (part == Part.PANE ? cells.panes().isEmpty() : cells.tiles().isEmpty()) return;
        Vec3 cam = s.cam();
        int ox = SectionPos.sectionToBlockCoord(SectionPos.x(section));
        int oy = SectionPos.sectionToBlockCoord(SectionPos.y(section));
        int oz = SectionPos.sectionToBlockCoord(SectionPos.z(section));
        pose.pushPose();
        pose.translate(ox - cam.x, oy - cam.y, oz - cam.z);
        double cx = cam.x - ox, cy = cam.y - oy, cz = cam.z - oz;
        switch (part) {
            // the even fill of the Classic pattern, too faint to write depth
            case FLOOR -> TileLight.submitEven(collector, pose, s.skin().floor(), null,
                    (p, vc, color) -> BridgeTiles.drawFloors(p, vc, cells.tiles(), s.skin(), s.loopTime(), cx, cy, cz, color));
            case RIM -> {
                SubmitNodeCollector.CustomGeometryRenderer rims = (p, vc) -> BridgeTiles.drawRims(p, vc, cells.tiles(), cx, cy, cz);
                collector.submitCustomGeometry(pose, BridgeTiles.culled(s.skin().rim()), rims);
                TileLight.keepOverWater(collector, pose, s.skin().rim(), rims);
            }
            case PANE -> TileLight.submitPane(collector, pose, s.paneSkin().floor(),
                    (p, vc) -> BarrierPanes.draw(p, vc, cells.panes(), s.paneSkin(), s.loopTime(), cx, cy, cz));
        }
        pose.popPose();
    }

    /**
     * Finds loaded painted tiles and panes no projector drew lately. Sections without such blocks are skipped by their
     * palette. The block model shows the other tiles.
     */
    private static void scan(ClientLevel level, BlockPos center, int radiusChunks, long now) {
        Map<Long, Cells> found = new HashMap<>();
        bySection = found;
        Block tile = AHBlocks.HARDLIGHT_TILE.get();
        Block barrier = AHBlocks.HARDLIGHT_BARRIER.get();
        Predicate<BlockState> drawnHere = st -> (st.is(tile) || st.is(barrier)) && st.getValue(HardlightTileBlock.PAINTED);
        Set<Long> covered = new HashSet<>();
        BridgeTiles.coveredCells(level, now, covered);
        BarrierPanes.coveredCells(level, now, covered);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        int ccx = center.getX() >> 4, ccz = center.getZ() >> 4;
        int count = 0;
        for (int x = -radiusChunks; x <= radiusChunks; x++) {
            for (int z = -radiusChunks; z <= radiusChunks; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(ccx + x, ccz + z, false);
                if (chunk == null) continue;
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection sec = sections[i];
                    if (sec == null || sec.hasOnlyAir() || !sec.maybeHas(drawnHere)) continue;
                    int sy = chunk.getSectionYFromSectionIndex(i);
                    int bx = (ccx + x) << 4, by = SectionPos.sectionToBlockCoord(sy), bz = (ccz + z) << 4;
                    Cells cells = null;
                    for (int ly = 0; ly < 16; ly++) {
                        for (int lz = 0; lz < 16; lz++) {
                            for (int lx = 0; lx < 16; lx++) {
                                BlockState st = sec.getBlockState(lx, ly, lz);
                                if (!drawnHere.test(st)) continue;
                                m.set(bx + lx, by + ly, bz + lz);
                                if (covered.contains(m.asLong())) continue;
                                if (cells == null) cells = new Cells(new ArrayList<>(), new ArrayList<>());
                                if (st.is(tile)) {
                                    BridgeTiles.Tile t = BridgeTiles.tileAt(level, m, n, lx, ly, lz);
                                    if (t != null) cells.tiles().add(t);
                                } else {
                                    BarrierPanes.Pane p = BarrierPanes.paneAt(level, m, n, lx, ly, lz);
                                    if (p != null) cells.panes().add(p);
                                }
                                if (++count >= MAX_TILES) {
                                    found.put(SectionPos.asLong(ccx + x, sy, ccz + z), cells);
                                    return;
                                }
                            }
                        }
                    }
                    if (cells != null) found.put(SectionPos.asLong(ccx + x, sy, ccz + z), cells);
                }
            }
        }
    }
}

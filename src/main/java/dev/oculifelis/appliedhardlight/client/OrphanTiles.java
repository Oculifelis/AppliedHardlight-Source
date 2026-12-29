package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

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

    private static final Map<Long, Cells> BY_SECTION = new HashMap<>();
    private static final BridgeTiles SKINS = new BridgeTiles();
    private static long scannedAt = Long.MIN_VALUE;
    private static Level scannedLevel;
    /** Animation time of the current picture, kept for the passes after water. */
    private static double loopTime;

    private enum Part { FLOOR, RIM, PANE }

    private OrphanTiles() {}

    /** Drawn before water and glass, like the tiles of a projector, so they stay in sight behind both. */
    public static void render(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            BY_SECTION.clear();
            scannedLevel = null;
            return;
        }
        long now = level.getGameTime();
        loopTime = BridgeTiles.loopTime(now, partialTick);
        if (level != scannedLevel || now < scannedAt || now - scannedAt >= SCAN_TICKS) {
            scan(level, mc.player.blockPosition(), mc.options.getEffectiveRenderDistance(), now);
            scannedLevel = level;
            scannedAt = now;
        }
        if (BY_SECTION.isEmpty()) return;
        BridgeTiles.Skin skin = SKINS.skin(BridgeTileStyle.CLASSIC, HardlightTheme.DEFAULT_ID);
        BridgeTiles.Skin paneSkin = SKINS.paneSkin(HardlightTheme.DEFAULT_ID);
        if (skin == null || paneSkin == null) return;

        if (LateFloors.drawnEarly()) all(pose, buf, TileLight.field(skin.floor()), skin, loopTime, cam, Part.FLOOR, LateFloors.HALF);
        all(pose, buf, RenderType.entityTranslucent(skin.rim()), skin, loopTime, cam, Part.RIM, BridgeTiles.WHITE);
        all(pose, buf, TileLight.field(paneSkin.floor()), paneSkin, loopTime, cam, Part.PANE, BridgeTiles.WHITE);
        all(pose, buf, TileLight.lineDepth(paneSkin.floor()), paneSkin, loopTime, cam, Part.PANE, TileLight.LINE_CUTOFF);
    }

    /** The floors drawn after water. See {@link LateFloors}. */
    public static void renderLate(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam) {
        BridgeTiles.Skin skin = floorSkin();
        if (skin == null) return;
        RenderType type = LateFloors.lateType(skin);
        drawFloors(pose, buf.getBuffer(type), cam, LateFloors.lateColor());
        buf.endBatch(type);
    }

    static boolean any() {
        return floorSkin() != null;
    }

    /** The skin of the floors, or null with nothing to draw. */
    static BridgeTiles.Skin floorSkin() {
        ClientLevel level = Minecraft.getInstance().level;
        if (BY_SECTION.isEmpty() || level == null || level != scannedLevel) return null;
        return SKINS.skin(BridgeTileStyle.CLASSIC, HardlightTheme.DEFAULT_ID);
    }

    static void drawFloors(PoseStack pose, VertexConsumer vc, Vec3 cam, int color) {
        BridgeTiles.Skin skin = floorSkin();
        if (skin == null) return;
        for (var e : BY_SECTION.entrySet()) draw(pose, vc, e.getKey(), e.getValue(), skin, loopTime, cam, Part.FLOOR, color);
    }

    private static void all(PoseStack pose, MultiBufferSource.BufferSource buf, RenderType type, BridgeTiles.Skin skin, double time,
                            Vec3 cam, Part part, int color) {
        VertexConsumer vc = buf.getBuffer(type);
        for (var e : BY_SECTION.entrySet()) draw(pose, vc, e.getKey(), e.getValue(), skin, time, cam, part, color);
        buf.endBatch(type);
    }

    private static void draw(PoseStack pose, VertexConsumer vc, long section, Cells cells,
                             BridgeTiles.Skin skin, double time, Vec3 cam, Part part, int color) {
        int ox = SectionPos.sectionToBlockCoord(SectionPos.x(section));
        int oy = SectionPos.sectionToBlockCoord(SectionPos.y(section));
        int oz = SectionPos.sectionToBlockCoord(SectionPos.z(section));
        pose.pushPose();
        pose.translate(ox - cam.x, oy - cam.y, oz - cam.z);
        double cx = cam.x - ox, cy = cam.y - oy, cz = cam.z - oz;
        switch (part) {
            case FLOOR -> BridgeTiles.drawFloors(pose.last(), vc, cells.tiles(), skin, time, cx, cy, cz, color);
            case RIM -> BridgeTiles.drawRims(pose.last(), vc, cells.tiles(), cx, cy, cz);
            case PANE -> BarrierPanes.draw(pose.last(), vc, cells.panes(), skin, time, cx, cy, cz, color);
        }
        pose.popPose();
    }

    /**
     * Finds loaded painted tiles and panes no projector drew lately. Sections without such blocks are skipped by their
     * palette. The block model shows the other tiles.
     */
    private static void scan(ClientLevel level, BlockPos center, int radiusChunks, long now) {
        BY_SECTION.clear();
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
                                    BY_SECTION.put(SectionPos.asLong(ccx + x, sy, ccz + z), cells);
                                    return;
                                }
                            }
                        }
                    }
                    if (cells != null) BY_SECTION.put(SectionPos.asLong(ccx + x, sy, ccz + z), cells);
                }
            }
        }
    }
}

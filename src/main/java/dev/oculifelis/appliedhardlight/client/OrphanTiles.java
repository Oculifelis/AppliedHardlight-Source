package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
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

    private OrphanTiles() {}

    /** Drawn before water and glass, like the tiles of a projector, so they stay in sight behind both. */
    public static void render(PoseStack pose, SubmitNodeCollector collector, Vec3 cam, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            BY_SECTION.clear();
            scannedLevel = null;
            return;
        }
        long now = level.getGameTime();
        if (level != scannedLevel || now < scannedAt || now - scannedAt >= SCAN_TICKS) {
            scan(level, mc.player.blockPosition(), mc.options.getEffectiveRenderDistance(), now);
            scannedLevel = level;
            scannedAt = now;
        }
        if (BY_SECTION.isEmpty()) return;
        BridgeTiles.Skin skin = SKINS.skin(BridgeTileStyle.CLASSIC, HardlightTheme.DEFAULT_ID);
        BridgeTiles.Skin paneSkin = SKINS.paneSkin(HardlightTheme.DEFAULT_ID);
        if (skin == null || paneSkin == null) return;

        double loopTime = BridgeTiles.loopTime(now, partialTick);
        for (var e : BY_SECTION.entrySet()) {
            BlockPos origin = SectionPos.of(e.getKey()).origin();
            List<BridgeTiles.Tile> tiles = e.getValue().tiles();
            List<BarrierPanes.Pane> panes = e.getValue().panes();
            double cx = cam.x - origin.getX(), cy = cam.y - origin.getY(), cz = cam.z - origin.getZ();
            pose.pushPose();
            pose.translate(-cx, -cy, -cz);
            if (!tiles.isEmpty()) {
                LateFloors.submit(collector, pose, origin, null, tiles, skin, loopTime, cx, cy, cz);
                TileLight.submit(collector, 1, pose, skin.rim(), (p, vc) -> BridgeTiles.drawRims(p, vc, tiles, cx, cy, cz));
            }
            if (!panes.isEmpty()) {
                TileLight.submitPane(collector, pose, paneSkin.floor(),
                        (p, vc) -> BarrierPanes.draw(p, vc, panes, paneSkin, loopTime, cx, cy, cz));
            }
            pose.popPose();
        }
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

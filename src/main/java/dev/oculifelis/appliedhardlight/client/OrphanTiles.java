package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.BridgeTileStyle;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.context.ContextKey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Draws themed bridge tiles whose projector is not drawing them, for example when the client has the tiles' chunk
 * but not the projector's. The block model is hidden for themed styles, so without this such tiles would be solid
 * but invisible. They are drawn in the default theme, since the theme lives in the projector.
 */
public final class OrphanTiles {
    private static final int SCAN_TICKS = 20;
    private static final int MAX_TILES = 4096;

    static final ContextKey<State> STATE = new ContextKey<>(AppliedHardlightMod.id("orphan_tiles"));

    /** What one frame draws. The section map is replaced on each scan, never changed. */
    record State(Map<Long, List<BridgeTiles.Tile>> sections, BridgeTiles.Skin skin, long now, Vec3 cam) {}

    private static Map<Long, List<BridgeTiles.Tile>> bySection = Map.of();
    private static final BridgeTiles SKINS = new BridgeTiles();
    private static long scannedAt = Long.MIN_VALUE;
    private static Level scannedLevel;

    private OrphanTiles() {}

    @Nullable
    static State extract(ClientLevel level, Vec3 cam) {
        Minecraft mc = Minecraft.getInstance();
        BridgeTileStyle style = AHConfig.BRIDGE_TILE_STYLE.get();
        if (mc.player == null || style == BridgeTileStyle.CLASSIC) {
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
        BridgeTiles.Skin skin = SKINS.skin(style, HardlightTheme.DEFAULT_ID);
        return skin == null ? null : new State(bySection, skin, now, cam);
    }

    static void submit(PoseStack pose, SubmitNodeCollector collector, State s) {
        var floorType = BridgeTiles.culled(s.skin().floor());
        for (var e : s.sections().entrySet()) draw(pose, collector, floorType, e.getKey(), e.getValue(), s, true);
        var rimType = BridgeTiles.culled(s.skin().rim());
        for (var e : s.sections().entrySet()) draw(pose, collector, rimType, e.getKey(), e.getValue(), s, false);
    }

    private static void draw(PoseStack pose, SubmitNodeCollector collector, RenderType type, long section,
                             List<BridgeTiles.Tile> tiles, State s, boolean floors) {
        Vec3 cam = s.cam();
        int ox = SectionPos.sectionToBlockCoord(SectionPos.x(section));
        int oy = SectionPos.sectionToBlockCoord(SectionPos.y(section));
        int oz = SectionPos.sectionToBlockCoord(SectionPos.z(section));
        pose.pushPose();
        pose.translate(ox - cam.x, oy - cam.y, oz - cam.z);
        double cx = cam.x - ox, cy = cam.y - oy, cz = cam.z - oz;
        collector.submitCustomGeometry(pose, type, (p, vc) -> {
            if (floors) BridgeTiles.drawFloors(p, vc, tiles, s.skin(), s.now(), cx, cy, cz);
            else BridgeTiles.drawRims(p, vc, tiles, cx, cy, cz);
        });
        pose.popPose();
    }

    /** Finds loaded tiles no projector drew lately. Sections without the tile block are skipped by their palette. */
    private static void scan(ClientLevel level, BlockPos center, int radiusChunks, long now) {
        Map<Long, List<BridgeTiles.Tile>> found = new HashMap<>();
        bySection = found;
        Block tile = AHBlocks.HARDLIGHT_TILE.get();
        Set<Long> covered = new HashSet<>();
        BridgeTiles.coveredCells(level, now, covered);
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
                    if (sec == null || sec.hasOnlyAir() || !sec.maybeHas(st -> st.is(tile))) continue;
                    int sy = chunk.getSectionYFromSectionIndex(i);
                    int bx = (ccx + x) << 4, by = SectionPos.sectionToBlockCoord(sy), bz = (ccz + z) << 4;
                    List<BridgeTiles.Tile> list = null;
                    for (int ly = 0; ly < 16; ly++) {
                        for (int lz = 0; lz < 16; lz++) {
                            for (int lx = 0; lx < 16; lx++) {
                                if (!sec.getBlockState(lx, ly, lz).is(tile)) continue;
                                m.set(bx + lx, by + ly, bz + lz);
                                if (covered.contains(m.asLong())) continue;
                                BridgeTiles.Tile t = BridgeTiles.tileAt(level, m, n, lx, ly, lz);
                                if (t == null) continue;
                                if (list == null) list = new ArrayList<>();
                                list.add(t);
                                if (++count >= MAX_TILES) {
                                    found.put(SectionPos.asLong(ccx + x, sy, ccz + z), list);
                                    return;
                                }
                            }
                        }
                    }
                    if (list != null) found.put(SectionPos.asLong(ccx + x, sy, ccz + z), list);
                }
            }
        }
    }
}

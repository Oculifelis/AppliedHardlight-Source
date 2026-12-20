package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/**
 * Draws themed bridge tiles whose projector is not drawing them, for example when the client has the tiles' chunk
 * but not the projector's. The block model is hidden for themed styles, so without this such tiles would be solid
 * but invisible. They are drawn in the default theme, since the theme lives in the projector.
 */
public final class OrphanTiles {
    private static final int SCAN_TICKS = 20;
    private static final int MAX_TILES = 4096;

    private static final Map<Long, List<BridgeTiles.Tile>> BY_SECTION = new HashMap<>();
    private static final BridgeTiles SKINS = new BridgeTiles();
    private static long scannedAt = Long.MIN_VALUE;
    private static Level scannedLevel;

    private OrphanTiles() {}

    public static void render(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        BridgeTileStyle style = AHConfig.BRIDGE_TILE_STYLE.get();
        if (level == null || mc.player == null || style == BridgeTileStyle.CLASSIC) {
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
        BridgeTiles.Skin skin = SKINS.skin(style, HardlightTheme.DEFAULT_ID);
        if (skin == null) return;

        var floorType = BridgeTiles.culled(skin.floor());
        VertexConsumer floor = buf.getBuffer(floorType);
        for (var e : BY_SECTION.entrySet()) draw(pose, floor, e.getKey(), e.getValue(), skin, now, cam, true);
        buf.endBatch(floorType);
        var rimType = BridgeTiles.culled(skin.rim());
        VertexConsumer rim = buf.getBuffer(rimType);
        for (var e : BY_SECTION.entrySet()) draw(pose, rim, e.getKey(), e.getValue(), skin, now, cam, false);
        buf.endBatch(rimType);
    }

    private static void draw(PoseStack pose, VertexConsumer vc, long section, List<BridgeTiles.Tile> tiles,
                             BridgeTiles.Skin skin, long now, Vec3 cam, boolean floors) {
        int ox = SectionPos.sectionToBlockCoord(SectionPos.x(section));
        int oy = SectionPos.sectionToBlockCoord(SectionPos.y(section));
        int oz = SectionPos.sectionToBlockCoord(SectionPos.z(section));
        pose.pushPose();
        pose.translate(ox - cam.x, oy - cam.y, oz - cam.z);
        double cx = cam.x - ox, cy = cam.y - oy, cz = cam.z - oz;
        if (floors) BridgeTiles.drawFloors(pose.last(), vc, tiles, skin, now, cx, cy, cz);
        else BridgeTiles.drawRims(pose.last(), vc, tiles, cx, cy, cz);
        pose.popPose();
    }

    /** Finds loaded tiles no projector drew lately. Sections without the tile block are skipped by their palette. */
    private static void scan(ClientLevel level, BlockPos center, int radiusChunks, long now) {
        BY_SECTION.clear();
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
                                    BY_SECTION.put(SectionPos.asLong(ccx + x, sy, ccz + z), list);
                                    return;
                                }
                            }
                        }
                    }
                    if (list != null) BY_SECTION.put(SectionPos.asLong(ccx + x, sy, ccz + z), list);
                }
            }
        }
    }
}

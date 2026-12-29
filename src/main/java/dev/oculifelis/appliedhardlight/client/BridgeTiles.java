package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.HardlightTileBlock;
import dev.oculifelis.appliedhardlight.config.BridgeTileStyle;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Draws hardlight bridge tiles in a picked pattern and the projector's theme color. Mirrors the tile block model
 * (floor cube, rim strips on open sides, corner posts) so the look only changes in its textures.
 * Textures: {@code assets/<theme ns>/textures/bridge_tile/<style>/<theme path>.png} (a vertical strip of square
 * frames that together last 24 ticks) and {@code <theme path>_rim.png} (row 0 is the edge strip, column 0 the corner post).
 * A theme without its own files gets the default theme's, recolored to its shades. The classic field uses the block
 * model's own textures that way. One instance per renderer, so a resource reload (which rebuilds renderers) clears
 * the cache.
 */
public final class BridgeTiles {
    /** Every strip plays once in this many ticks, however many frames it has. */
    private static final int LOOP_TICKS = 24;
    private static final float PX = 1.0f / 16.0f;
    private static final float E = 0.01f * PX;
    static final int WHITE = 0xFFFFFFFF;
    private static final int LIGHT = 0xF000F0;
    private static final int OVERLAY = OverlayTexture.NO_OVERLAY;
    private static final Direction[] RIM_SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    public record Skin(Identifier floor, Identifier rim, int frames) {}

    /** One tile in front of a projector: offset from the projector, open faces, rim sides and whether it is painted. */
    public record Tile(int dx, int dy, int dz, int open, int rims, boolean painted) {}

    /**
     * Camera value for scenes whose view is not the player's camera (guide scenes): every open face is drawn and
     * the {@link #culled} render type drops the ones facing away, so the look matches the world.
     */
    public static final double NO_CAMERA = Double.NaN;

    private static final Map<Identifier, RenderType> CULLED = new HashMap<>();

    /** Holds the whole theme, so new shades after a data reload give a new texture. */
    private record Key(BridgeTileStyle style, HardlightTheme theme) {}

    private final Map<Key, Optional<Skin>> cache = new HashMap<>();
    private final Map<HardlightTheme, Optional<Skin>> panes = new HashMap<>();

    /** Same as {@code RenderTypes.entityTranslucent} but with back faces culled. */
    public static RenderType culled(Identifier texture) {
        return CULLED.computeIfAbsent(texture, tex -> RenderType.create("appliedhardlight_bridge_tile",
                RenderSetup.builder(RenderPipelines.ENTITY_TRANSLUCENT_CULL)
                        .withTexture("Sampler0", tex)
                        .useLightmap()
                        .useOverlay()
                        .sortOnUpload()
                        .createRenderSetup()));
    }

    /** Textures for this style and theme, or null when neither the theme nor the default theme has any. */
    public @Nullable Skin skin(BridgeTileStyle style, Identifier themeId) {
        HardlightTheme theme = AHDataReload.getTheme(themeId);
        return cache.computeIfAbsent(new Key(style, theme), k -> find(style, theme)).orElse(null);
    }

    private static Optional<Skin> find(BridgeTileStyle style, HardlightTheme theme) {
        Optional<Skin> own = files(style, theme.id());
        if (own.isPresent() || theme.id().equals(HardlightTheme.DEFAULT_ID)) return own;
        return files(style, HardlightTheme.DEFAULT_ID).map(fluix -> recolored(fluix, style.folder(), theme,
                style == BridgeTileStyle.CLASSIC ? TileTint.CLASSIC_STEPS : TileTint.FLUIX_STEPS));
    }

    /** The barrier pane texture in this theme's color, or null when the game has none. */
    @Nullable
    public Skin paneSkin(Identifier themeId) {
        HardlightTheme theme = AHDataReload.getTheme(themeId);
        return panes.computeIfAbsent(theme, t -> blockTextures("hardlight_barrier", "hardlight_barrier")
                .map(fluix -> t.id().equals(HardlightTheme.DEFAULT_ID) ? fluix : recolored(fluix, "barrier", t, TileTint.FLUIX_STEPS)))
                .orElse(null);
    }

    private static Skin recolored(Skin fluix, String folder, HardlightTheme theme, float[] steps) {
        String name = folder + "/" + theme.id().getNamespace() + "/" + theme.id().getPath();
        try {
            return new Skin(TileTint.recolored(fluix.floor(), name, theme, steps),
                    TileTint.recolored(fluix.rim(), name + "_rim", theme, steps), fluix.frames());
        } catch (IOException e) {
            AppliedHardlightMod.LOGGER.warn("Could not recolor the bridge tile texture {}: {}", name, e.getMessage());
            return fluix;
        }
    }

    private static Optional<Skin> files(BridgeTileStyle style, Identifier themeId) {
        if (style == BridgeTileStyle.CLASSIC && themeId.equals(HardlightTheme.DEFAULT_ID)) {
            return blockTextures("hardlight_tile", "hardlight_tile_rim");
        }
        String base = "textures/bridge_tile/" + style.folder() + "/" + themeId.getPath();
        Identifier floor = Identifier.fromNamespaceAndPath(themeId.getNamespace(), base + ".png");
        Identifier rim = Identifier.fromNamespaceAndPath(themeId.getNamespace(), base + "_rim.png");
        return pair(floor, rim);
    }

    private static Optional<Skin> blockTextures(String floor, String rim) {
        return pair(AppliedHardlightMod.id("textures/block/" + floor + ".png"), AppliedHardlightMod.id("textures/block/" + rim + ".png"));
    }

    private static Optional<Skin> pair(Identifier floor, Identifier rim) {
        var rm = Minecraft.getInstance().getResourceManager();
        Optional<Resource> floorRes = rm.getResource(floor);
        if (floorRes.isEmpty() || rm.getResource(rim).isEmpty()) return Optional.empty();
        return Optional.of(new Skin(floor, rim, frameCount(floorRes.get())));
    }

    /** Square frames in a vertical strip, read from the PNG header. */
    private static int frameCount(Resource res) {
        try (InputStream in = res.open(); DataInputStream data = new DataInputStream(in)) {
            data.skipNBytes(16);
            int w = data.readInt();
            int h = data.readInt();
            return w > 0 && h >= w ? h / w : 1;
        } catch (IOException e) {
            return 1;
        }
    }

    /** Collects the walkway tiles in front of a projector, in the same span and width its renderer uses. */
    public static void collect(Level level, BlockPos origin, Direction facing, Direction side, int halfWidth, int span, List<Tile> out) {
        out.clear();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        for (int k = 1; k <= span; k++) {
            for (int w = -halfWidth; w <= halfWidth; w++) {
                int dx = facing.getStepX() * k + side.getStepX() * w;
                int dy = facing.getStepY() * k + side.getStepY() * w;
                int dz = facing.getStepZ() * k + side.getStepZ() * w;
                m.setWithOffset(origin, dx, dy, dz);
                Tile t = tileAt(level, m, n, dx, dy, dz);
                if (t != null) out.add(t);
            }
        }
    }

    /** The tile in the cell at {@code m}, drawn at offset dx/dy/dz, or null when the cell holds no tile. */
    @Nullable
    static Tile tileAt(Level level, BlockPos m, BlockPos.MutableBlockPos n, int dx, int dy, int dz) {
        BlockState st = level.getBlockState(m);
        if (!st.is(AHBlocks.HARDLIGHT_TILE.get())) return null;
        int open = 0;
        for (Direction d : Direction.values()) {
            n.setWithOffset(m, d);
            BlockState ns = level.getBlockState(n);
            if (!ns.is(AHBlocks.HARDLIGHT_TILE.get()) && !solid(level, n, ns)) open |= 1 << d.ordinal();
        }
        return new Tile(dx, dy, dz, open, rimsOf(st), st.getValue(HardlightTileBlock.PAINTED));
    }

    static boolean solid(Level level, BlockPos pos, BlockState st) {
        return st.isSolidRender();
    }

    private static int rimsOf(BlockState st) {
        int rims = 0;
        if (!st.getValue(HardlightTileBlock.NORTH)) rims |= 1;
        if (!st.getValue(HardlightTileBlock.EAST)) rims |= 2;
        if (!st.getValue(HardlightTileBlock.SOUTH)) rims |= 4;
        if (!st.getValue(HardlightTileBlock.WEST)) rims |= 8;
        return rims;
    }

    /** Ticks between full re-reads of a projector's tiles; in between, only the tiles themselves are checked once a tick. */
    private static final int REFRESH_TICKS = 20;
    /** How recently another projector must have drawn to keep a shared cell, and how far apart two crossing ones can be. */
    private static final int SHARE_TICKS = 5, SHARE_REACH = 160;
    /** Caches drawn recently, so the fallback for tiles without a loaded projector skips their cells. */
    private static final Map<Cache, Boolean> LIVE = new java.util.WeakHashMap<>();

    /** One projector's tiles, kept between frames instead of read from the world for every frame. */
    public static final class Cache {
        private final List<Tile> tiles = new java.util.ArrayList<>();
        /** The painted tiles this projector draws: a cell two bridges share is drawn by one of them. */
        private List<Tile> own = List.of();
        private long ownAt = Long.MIN_VALUE;
        private long key = Long.MIN_VALUE;
        private long collectedAt = Long.MIN_VALUE;
        private long checkedAt = Long.MIN_VALUE;
        private long usedAt = Long.MIN_VALUE;
        @Nullable
        private Level level;
        private BlockPos origin = BlockPos.ZERO;
    }

    /**
     * The tiles in front of a projector. A full read happens when the bridge's span, width or facing changes, when one
     * of its tiles or its pattern changes (checked once a tick), and every {@link #REFRESH_TICKS} ticks for blocks placed beside it.
     */
    public static List<Tile> cached(Cache c, Level level, BlockPos origin, Direction facing, Direction side, int halfWidth,
                                    int span, BridgeTileStyle style, long gameTime) {
        long key = ((((long) span * 64 + halfWidth) * 8 + facing.ordinal()) * 8 + side.ordinal()) * 32 + style.ordinal();
        boolean stale = key != c.key || level != c.level || !origin.equals(c.origin)
                || gameTime < c.collectedAt || gameTime - c.collectedAt >= REFRESH_TICKS;
        if (!stale && gameTime != c.checkedAt) {
            c.checkedAt = gameTime;
            stale = changed(c, level);
        }
        if (stale) {
            collect(level, origin, facing, side, halfWidth, span, c.tiles);
            c.key = key;
            c.level = level;
            c.origin = origin.immutable();
            c.collectedAt = gameTime;
            c.checkedAt = gameTime;
        }
        c.usedAt = gameTime;
        synchronized (LIVE) {
            LIVE.put(c, Boolean.TRUE);
            if (stale || gameTime != c.ownAt) {
                c.own = own(c, gameTime);
                c.ownAt = gameTime;
            }
        }
        return c.own;
    }

    /** Called for a projector that leaves its tiles to the block model, so nothing counts it as drawing them. */
    public static void idle(Cache c) {
        synchronized (LIVE) {
            LIVE.remove(c);
        }
        c.key = Long.MIN_VALUE;
    }

    /** Where two bridges cross, the projector with the lowest position draws the shared cells, so they never flicker. */
    private static List<Tile> own(Cache c, long gameTime) {
        java.util.Set<Long> taken = null;
        for (Cache o : LIVE.keySet()) {
            if (o == c || o.level != c.level || o.origin.compareTo(c.origin) >= 0) continue;
            if (gameTime < o.usedAt || gameTime - o.usedAt > SHARE_TICKS || o.origin.distManhattan(c.origin) > SHARE_REACH) continue;
            if (taken == null) taken = new java.util.HashSet<>();
            for (Tile t : o.tiles) if (t.painted()) taken.add(at(o, t));
        }
        List<Tile> out = new java.util.ArrayList<>(c.tiles.size());
        for (Tile t : c.tiles) if (t.painted() && (taken == null || !taken.contains(at(c, t)))) out.add(t);
        return out;
    }

    private static long at(Cache c, Tile t) {
        return BlockPos.asLong(c.origin.getX() + t.dx(), c.origin.getY() + t.dy(), c.origin.getZ() + t.dz());
    }

    private static boolean changed(Cache c, Level level) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (Tile t : c.tiles) {
            BlockState st = level.getBlockState(m.setWithOffset(c.origin, t.dx(), t.dy(), t.dz()));
            if (!st.is(AHBlocks.HARDLIGHT_TILE.get()) || rimsOf(st) != t.rims()
                    || st.getValue(HardlightTileBlock.PAINTED) != t.painted()) return true;
        }
        return false;
    }

    /** Adds the cells a loaded projector in this level drew in the last two seconds. */
    static void coveredCells(Level level, long gameTime, java.util.Set<Long> out) {
        synchronized (LIVE) {
            for (Cache c : LIVE.keySet()) {
                if (c.level != level || gameTime - c.usedAt > 40 || gameTime < c.usedAt) continue;
                for (Tile t : c.tiles) out.add(at(c, t));
            }
        }
    }

    /** Animation time in ticks, 0 up to {@link #LOOP_TICKS}. The partial tick lets strips of more than 24 frames show them all. */
    public static double loopTime(long gameTime, float partialTick) {
        return Math.floorMod(gameTime, LOOP_TICKS) + Math.max(0.0, Math.min(0.999, partialTick));
    }

    /** The animation frame at a {@link #loopTime}. */
    static int frame(Skin skin, double loopTime) {
        return (int) (loopTime * Math.max(1, skin.frames()) / LOOP_TICKS);
    }

    public static void drawFloors(PoseStack.Pose p, VertexConsumer vc, List<Tile> tiles, Skin skin, double loopTime,
                                  double camX, double camY, double camZ) {
        drawFloors(p, vc, tiles, skin, loopTime, camX, camY, camZ, WHITE);
    }

    /** Animated floor cubes. Camera is relative to the projector block origin. */
    public static void drawFloors(PoseStack.Pose p, VertexConsumer vc, List<Tile> tiles, Skin skin, double loopTime,
                                  double camX, double camY, double camZ, int color) {
        float vs = 1.0f / Math.max(1, skin.frames());
        float v0 = frame(skin, loopTime) * vs;
        for (Tile t : tiles) {
            for (Direction d : Direction.values()) {
                face(p, vc, t, 0, d, 0, 0, 0, 1, 1, 1, 0, v0, 1, v0 + vs, camX, camY, camZ, color);
            }
        }
    }

    /** Rim strips along open sides and posts at open corners, as in the block model. */
    public static void drawRims(PoseStack.Pose p, VertexConsumer vc, List<Tile> tiles, double camX, double camY, double camZ) {
        for (Tile t : tiles) {
            for (int r = 0; r < 4; r++) {
                if ((t.rims() & (1 << r)) == 0) continue;
                // top strip
                face(p, vc, t, r, Direction.UP, -E, 15 * PX, -E, 1 + E, 1 + E, PX, 0, 0, 1, PX, camX, camY, camZ);
                face(p, vc, t, r, Direction.NORTH, -E, 15 * PX, -E, 1 + E, 1 + E, PX, 0, 0, 1, PX, camX, camY, camZ);
                // bottom strip
                face(p, vc, t, r, Direction.DOWN, -E, -E, -E, 1 + E, PX, PX, 0, 0, 1, PX, camX, camY, camZ);
                face(p, vc, t, r, Direction.NORTH, -E, -E, -E, 1 + E, PX, PX, 0, 0, 1, PX, camX, camY, camZ);
                // corner post where this side and the next one counter-clockwise are both open
                int prev = (r + 3) % 4;
                if ((t.rims() & (1 << prev)) != 0) {
                    face(p, vc, t, r, Direction.NORTH, -E, -E, -E, PX, 1 + E, PX, 0, 0, PX, 1, camX, camY, camZ);
                    face(p, vc, t, r, Direction.WEST, -E, -E, -E, PX, 1 + E, PX, 0, 0, PX, 1, camX, camY, camZ);
                }
            }
        }
    }

    private static void face(PoseStack.Pose p, VertexConsumer vc, Tile t, int rot, Direction dir,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float u0, float v0, float u1, float v1, double camX, double camY, double camZ) {
        face(p, vc, t, rot, dir, x0, y0, z0, x1, y1, z1, u0, v0, u1, v1, camX, camY, camZ, WHITE);
    }

    /**
     * One face of a box given in block space (0..1) before a clockwise y rotation of {@code rot} quarter turns.
     * Skipped when the rotated side is closed (a tile or a solid block beside it) or faces away from the camera.
     * A camera of {@link #NO_CAMERA} keeps every open face and leaves back faces to {@link #culled}.
     */
    private static void face(PoseStack.Pose p, VertexConsumer vc, Tile t, int rot, Direction dir,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float u0, float v0, float u1, float v1, double camX, double camY, double camZ, int color) {
        Direction out = dir;
        for (int i = 0; i < rot; i++) if (out.getAxis() != Direction.Axis.Y) out = out.getClockWise();
        if ((t.open() & (1 << out.ordinal())) == 0) return;

        float[] c = corners(dir, x0, y0, z0, x1, y1, z1);
        for (int i = 0; i < 4; i++) {
            for (int r = 0; r < rot; r++) {
                float x = c[i * 3], z = c[i * 3 + 2];
                c[i * 3] = 1 - z;
                c[i * 3 + 2] = x;
            }
            c[i * 3] += t.dx();
            c[i * 3 + 1] += t.dy();
            c[i * 3 + 2] += t.dz();
        }
        double mx = (c[0] + c[6]) * 0.5, my = (c[1] + c[7]) * 0.5, mz = (c[2] + c[8]) * 0.5;
        if (!Double.isNaN(camX) && (camX - mx) * out.getStepX() + (camY - my) * out.getStepY() + (camZ - mz) * out.getStepZ() <= 0) return;

        vtx(p, vc, c[0], c[1], c[2], u0, v0, color);
        vtx(p, vc, c[3], c[4], c[5], u0, v1, color);
        vtx(p, vc, c[6], c[7], c[8], u1, v1, color);
        vtx(p, vc, c[9], c[10], c[11], u1, v0, color);
    }

    /** Corners of one box side, TL, BL, BR, TR as seen from outside. */
    /** The front face of the projector whose tiles these are, a hair in front of the block's own. */
    static void lens(PoseStack.Pose p, VertexConsumer vc, Direction facing) {
        float[] c = corners(facing, -0.002f, -0.002f, -0.002f, 1.002f, 1.002f, 1.002f);
        HardlightVfx.quad(p, vc, c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], c[8], c[9], c[10], c[11], WHITE);
    }

    static float[] corners(Direction dir, float x0, float y0, float z0, float x1, float y1, float z1) {
        return switch (dir) {
            case UP -> new float[]{x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0};
            case DOWN -> new float[]{x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1};
            case NORTH -> new float[]{x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0};
            case SOUTH -> new float[]{x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1};
            case WEST -> new float[]{x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1};
            case EAST -> new float[]{x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0};
        };
    }

    static void vtx(PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, float u, float v) {
        vtx(p, vc, x, y, z, u, v, WHITE);
    }

    static void vtx(PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, float u, float v, int color) {
        vc.addVertex(p, x, y, z)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(OVERLAY)
                .setLight(LIGHT)
                .setNormal(0.0f, 1.0f, 0.0f);
    }
}

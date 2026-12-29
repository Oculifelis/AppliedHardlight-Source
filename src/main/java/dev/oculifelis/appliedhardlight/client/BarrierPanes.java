package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.HardlightBarrierBlock;
import dev.oculifelis.appliedhardlight.block.HardlightTileBlock;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Draws the panes of a painted barrier or room seal in the projector's color. The shape is that of the barrier block
 * model, which stays in charge of panes in the default color.
 */
public final class BarrierPanes {
    private static final float NEAR = 7.0f / 16.0f;
    private static final float FAR = 9.0f / 16.0f;
    /** Ticks between full re-reads, for blocks placed beside a pane. */
    private static final int REFRESH_TICKS = 20;

    /** One painted pane: offset from the projector, the axis it faces along, and its open sides. */
    public record Pane(int dx, int dy, int dz, Direction.Axis axis, int open) {}

    /** One projector's panes, kept between frames. */
    public static final class Cache {
        private final List<Pane> panes = new ArrayList<>();
        private int revision = -1;
        private long collectedAt = Long.MIN_VALUE;
        private long checkedAt = Long.MIN_VALUE;
        private long usedAt = Long.MIN_VALUE;
        @Nullable
        private Level level;
        private BlockPos origin = BlockPos.ZERO;
    }

    /** Caches drawn recently, so {@link OrphanTiles} skips their cells. */
    private static final Map<Cache, Boolean> LIVE = new WeakHashMap<>();

    /** The painted panes among the cells a projector decides over. */
    public static List<Pane> cached(Cache c, BridgeProjectorBlockEntity be, Level level, long gameTime) {
        BlockPos origin = be.getBlockPos();
        boolean stale = be.fieldRevision() != c.revision || level != c.level || !origin.equals(c.origin)
                || gameTime < c.collectedAt || gameTime - c.collectedAt >= REFRESH_TICKS;
        if (!stale && gameTime != c.checkedAt) {
            c.checkedAt = gameTime;
            stale = changed(c, level);
        }
        if (stale) {
            c.panes.clear();
            BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
            for (BlockPos cell : be.fieldCells()) {
                Pane p = paneAt(level, cell, n, cell.getX() - origin.getX(), cell.getY() - origin.getY(), cell.getZ() - origin.getZ());
                if (p != null) c.panes.add(p);
            }
            c.revision = be.fieldRevision();
            c.level = level;
            c.origin = origin.immutable();
            c.collectedAt = gameTime;
            c.checkedAt = gameTime;
        }
        c.usedAt = gameTime;
        if (!c.panes.isEmpty()) {
            synchronized (LIVE) {
                LIVE.put(c, Boolean.TRUE);
            }
        }
        return c.panes;
    }

    private static boolean changed(Cache c, Level level) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (Pane p : c.panes) {
            BlockState st = level.getBlockState(m.setWithOffset(c.origin, p.dx(), p.dy(), p.dz()));
            if (!painted(st) || st.getValue(HardlightBarrierBlock.AXIS) != p.axis()) return true;
        }
        return false;
    }

    private static boolean painted(BlockState st) {
        return st.is(AHBlocks.HARDLIGHT_BARRIER.get()) && st.getValue(HardlightTileBlock.PAINTED);
    }

    /** The painted pane in the cell at {@code m}, drawn at offset dx/dy/dz, or null when there is none. */
    @Nullable
    static Pane paneAt(Level level, BlockPos m, BlockPos.MutableBlockPos n, int dx, int dy, int dz) {
        BlockState st = level.getBlockState(m);
        if (!painted(st)) return null;
        Direction.Axis axis = st.getValue(HardlightBarrierBlock.AXIS);
        int open = 0;
        for (Direction d : Direction.values()) {
            if (d.getAxis() != axis) {
                n.setWithOffset(m, d);
                BlockState ns = level.getBlockState(n);
                if (ns.is(st.getBlock()) && ns.getValue(HardlightBarrierBlock.AXIS) == axis || BridgeTiles.solid(level, n, ns)) continue;
            }
            open |= 1 << d.ordinal();
        }
        return new Pane(dx, dy, dz, axis, open);
    }

    /** Adds the cells a loaded projector in this level drew in the last two seconds. */
    static void coveredCells(Level level, long gameTime, Set<Long> out) {
        synchronized (LIVE) {
            for (Cache c : LIVE.keySet()) {
                if (c.level != level || gameTime - c.usedAt > 40 || gameTime < c.usedAt) continue;
                for (Pane p : c.panes) out.add(BlockPos.asLong(c.origin.getX() + p.dx(), c.origin.getY() + p.dy(), c.origin.getZ() + p.dz()));
            }
        }
    }

    /** Camera is relative to the block the offsets count from, as in {@link BridgeTiles#drawFloors}. */
    public static void draw(PoseStack.Pose pose, VertexConsumer vc, List<Pane> panes, BridgeTiles.Skin skin, double loopTime,
                            double camX, double camY, double camZ) {
        float vs = 1.0f / Math.max(1, skin.frames());
        float top = BridgeTiles.frame(skin, loopTime) * vs;
        for (Pane p : panes) {
            for (Direction dir : Direction.values()) {
                Direction out = turned(dir, p.axis());
                if ((p.open() & (1 << out.ordinal())) == 0) continue;
                float[] c = BridgeTiles.corners(dir, 0, 0, NEAR, 1, 1, FAR);
                for (int i = 0; i < 12; i += 3) turn(c, i, p);
                double mx = (c[0] + c[6]) * 0.5, my = (c[1] + c[7]) * 0.5, mz = (c[2] + c[8]) * 0.5;
                if (!Double.isNaN(camX) && (camX - mx) * out.getStepX() + (camY - my) * out.getStepY() + (camZ - mz) * out.getStepZ() <= 0) continue;

                float u0 = dir.getAxis() == Direction.Axis.X ? NEAR : 0, u1 = dir.getAxis() == Direction.Axis.X ? FAR : 1;
                float v0 = top + (dir.getAxis() == Direction.Axis.Y ? NEAR : 0) * vs, v1 = top + (dir.getAxis() == Direction.Axis.Y ? FAR : 1) * vs;
                BridgeTiles.vtx(pose, vc, c[0], c[1], c[2], u0, v0, BridgeTiles.WHITE);
                BridgeTiles.vtx(pose, vc, c[3], c[4], c[5], u0, v1, BridgeTiles.WHITE);
                BridgeTiles.vtx(pose, vc, c[6], c[7], c[8], u1, v1, BridgeTiles.WHITE);
                BridgeTiles.vtx(pose, vc, c[9], c[10], c[11], u1, v0, BridgeTiles.WHITE);
            }
        }
    }

    /** Where a side of the pane model points once the model is turned to face along {@code axis}. */
    private static Direction turned(Direction dir, Direction.Axis axis) {
        return switch (axis) {
            case Z -> dir;
            case X -> dir.getAxis() == Direction.Axis.Y ? dir : dir.getClockWise();
            case Y -> switch (dir) {
                case NORTH -> Direction.DOWN;
                case SOUTH -> Direction.UP;
                case UP -> Direction.NORTH;
                case DOWN -> Direction.SOUTH;
                default -> dir;
            };
        };
    }

    /** Turns one corner the same way as the block state does, then moves it to its cell. */
    private static void turn(float[] c, int i, Pane p) {
        float x = c[i], y = c[i + 1], z = c[i + 2];
        switch (p.axis()) {
            case X -> { c[i] = 1 - z; c[i + 2] = x; }
            case Y -> { c[i + 1] = z; c[i + 2] = 1 - y; }
            case Z -> { }
        }
        c[i] += p.dx();
        c[i + 1] += p.dy();
        c[i + 2] += p.dz();
    }

    private BarrierPanes() {}
}

package dev.oculifelis.appliedhardlight.client;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Finds the ground under the level parts of a beam. The answer is kept for a while, since the ground rarely changes. */
public final class BeamFloor {
    private static final int REFRESH_TICKS = 40;
    private static final int MAX_DROP = 3;
    private static final float[] STRENGTH = {0.0f, 0.35f, 0.25f, 0.15f};
    /** Numbers per strip: x0, z0, x1, z1, y, strength. */
    public static final int STRIDE = 6;

    private double[] strips = new double[0];
    private int count;
    private long nextScan = Long.MIN_VALUE;
    private long lastScan;
    private int pathHash;

    public int count() {
        return count;
    }

    public double[] strips() {
        return strips;
    }

    /** Strips are measured from the corner of {@code origin}. */
    public void update(Level level, BlockPos origin, List<BlockPos> path, long gameTime) {
        int hash = path.hashCode();
        if (hash == pathHash && gameTime < nextScan && gameTime >= lastScan) return;
        pathHash = hash;
        lastScan = gameTime;
        nextScan = gameTime + REFRESH_TICKS;
        count = 0;
        for (int i = 0; i < path.size() - 1; i++) scan(level, origin, path.get(i), path.get(i + 1));
    }

    private void scan(Level level, BlockPos origin, BlockPos a, BlockPos b) {
        int dx = Integer.signum(b.getX() - a.getX()), dz = Integer.signum(b.getZ() - a.getZ());
        if (a.getY() != b.getY() || (dx != 0) == (dz != 0)) return;
        int length = Math.abs(b.getX() - a.getX()) + Math.abs(b.getZ() - a.getZ());
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int runStart = 0, runDrop = 0;
        for (int k = 1; k <= length; k++) {
            int drop = k == length ? 0 : drop(level, at.set(a.getX() + dx * k, a.getY(), a.getZ() + dz * k));
            if (drop == runDrop) continue;
            if (runDrop > 0) add(origin, a, dx, dz, runStart, k, runDrop);
            runStart = k;
            runDrop = drop;
        }
    }

    /** How many blocks down the ground is, or 0 when there is none close enough. */
    private static int drop(Level level, BlockPos.MutableBlockPos at) {
        for (int d = 1; d <= MAX_DROP; d++) {
            at.move(Direction.DOWN);
            var state = level.getBlockState(at);
            if (state.isAir()) continue;
            return state.isFaceSturdy(level, at, Direction.UP) && state.canOcclude() ? d : 0;
        }
        return 0;
    }

    private void add(BlockPos origin, BlockPos a, int dx, int dz, int from, int to, int drop) {
        if (strips.length < (count + 1) * STRIDE) {
            strips = java.util.Arrays.copyOf(strips, Math.max(STRIDE * 4, strips.length * 2));
        }
        double x = a.getX() - origin.getX() + 0.5, z = a.getZ() - origin.getZ() + 0.5;
        int o = count++ * STRIDE;
        strips[o] = x + dx * (from - 0.5);
        strips[o + 1] = z + dz * (from - 0.5);
        strips[o + 2] = x + dx * (to - 0.5);
        strips[o + 3] = z + dz * (to - 0.5);
        strips[o + 4] = a.getY() - origin.getY() - drop + 1;
        strips[o + 5] = STRENGTH[drop];
    }
}

package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import net.minecraft.core.Direction;

/**
 * Draws the rails of one patterned bridge with Improved Transparency. Every point carries how far behind the near
 * surface of its own bridge it lies, and the vertex shader uses that to give it the depth of that surface. Only right
 * for a bridge without gaps, since a block in a gap could stand between the surface and the rail.
 */
public final class NearRails {
    /** A little outside the pattern, which itself sits a hair outside the block. */
    private static final double OUT = 0.004;

    /** Eye and near face along x, y and z. NaN where the eye is between both faces. */
    private final double[] eye;
    private final double[] face = new double[3];

    public NearRails(Direction facing, Direction side, int halfWidth, int span, double camX, double camY, double camZ) {
        eye = new double[]{camX, camY, camZ};
        int[] f = {facing.getStepX(), facing.getStepY(), facing.getStepZ()};
        int[] s = {side.getStepX(), side.getStepY(), side.getStepZ()};
        for (int i = 0; i < 3; i++) {
            double low, high;
            if (f[i] != 0) {
                low = 0.5 + Math.min(f[i] * 0.5, f[i] * (span + 0.5));
                high = 0.5 + Math.max(f[i] * 0.5, f[i] * (span + 0.5));
            } else {
                double half = s[i] != 0 ? halfWidth + 0.5 : 0.5;
                low = 0.5 - half;
                high = 0.5 + half;
            }
            low -= OUT;
            high += OUT;
            face[i] = eye[i] > high + 0.001 ? high : eye[i] < low - 0.001 ? low : Double.NaN;
        }
    }

    /** Distance of a point divided by the distance of the near surface in front of it, at least 1. */
    float behind(double x, double y, double z) {
        double least = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 3; i++) least = Math.min(least, along(i, x, y, z));
        return Double.isInfinite(least) ? 1.0f : (float) Math.max(1.0, least);
    }

    private double along(int axis, double x, double y, double z) {
        if (Double.isNaN(face[axis])) return Double.POSITIVE_INFINITY;
        return ((axis == 0 ? x : axis == 1 ? y : z) - eye[axis]) / (face[axis] - eye[axis]);
    }

    /** A bar, cut where another face of the bridge comes in front of it. */
    public void bar(PoseStack.Pose p, VertexConsumer vc, double ax, double ay, double az,
                    double bx, double by, double bz, double half, int argb) {
        double[] a = {along(0, ax, ay, az), along(1, ax, ay, az), along(2, ax, ay, az), 1.0};
        double[] b = {along(0, bx, by, bz), along(1, bx, by, bz), along(2, bx, by, bz), 1.0};
        double[] cuts = new double[8];
        int n = 0;
        cuts[n++] = 0.0;
        for (int i = 0; i < 4; i++) {
            for (int j = i + 1; j < 4; j++) {
                double from = a[i] - a[j], to = b[i] - b[j];
                if (from * to < 0.0 && Double.isFinite(from) && Double.isFinite(to)) cuts[n++] = from / (from - to);
            }
        }
        cuts[n++] = 1.0;
        Arrays.sort(cuts, 0, n);
        HardlightVfx.rails = this;
        try {
            for (int i = 1; i < n; i++) {
                double s = cuts[i - 1], t = cuts[i];
                HardlightVfx.bar(p, vc, ax + (bx - ax) * s, ay + (by - ay) * s, az + (bz - az) * s,
                        ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t, half, argb);
            }
        } finally {
            HardlightVfx.rails = null;
        }
    }
}

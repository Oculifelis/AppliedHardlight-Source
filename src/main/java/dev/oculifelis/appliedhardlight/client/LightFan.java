package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import net.minecraft.core.Direction;

/**
 * The light over a Room Projector that works without a bridge: rays lean out of its slit with bright spots moving up
 * them, and square frames rise through the rays, widen and fade. Use: set {@link LightBeam#camera} and
 * {@link LightBeam#colors}, then {@link #glow} into a {@link HardlightVfx#GLOW} consumer and {@link #light} into a
 * {@link SoftBeam#ADD} consumer. Render thread only.
 *
 * <p>Positions are in pixels: a along the slit, h out of the block's front (16 is its surface), b across the slit.
 */
public final class LightFan {
    private static final int COLUMNS = 10, LEANS = 3, FRAMES = 3;
    /** Ticks until the whole picture repeats. */
    private static final double LOOP = 60.0;
    /** Pixels between two bright spots on a ray. */
    private static final int SPOT_GAP = 24;
    private static final double TAU = Math.PI * 2.0;
    private static final String SLIT = "cmcwwwwcmc";
    /** Rays stay under half opaque, so they write no depth. */
    private static final double RAY_ALPHA = 0.49;
    /** Tinted strips beside the slit: near edge b, height, opacity. They lie just above the block's own faces. */
    private static final double[][] TROUGH = {
            {-2, 15.56, 0.6}, {1, 15.56, 0.6}, {-3, 15.56, 0.384}, {2, 15.56, 0.384}, {-4, 14.06, 0.48}, {3, 14.06, 0.48}};
    /** A fixed random number for each ray, so they differ in length and timing. */
    private static final double[][] SEED = new double[LEANS][COLUMNS];

    static {
        for (int j = 0; j < LEANS; j++) {
            for (int i = 0; i < COLUMNS; i++) {
                double x = Math.sin(i * 127.1 + (j + 3) * 311.7) * 43758.5453;
                SEED[j][i] = x - Math.floor(x);
            }
        }
    }

    // Directions in the world of a, h and b.
    private static double ax, ay, az, hx, hy, hz, bx, by, bz;
    /** Camera in pixels along a, h and b. */
    private static double camA, camH, camB;

    private LightFan() {}

    /** The lit slit, the rays and the frames. With particles on Minimal only the slit is lit. */
    public static void glow(PoseStack.Pose p, VertexConsumer vc, Direction facing, double time) {
        orient(facing);
        for (int i = 0; i < COLUMNS; i++) {
            flat(p, vc, i - 5, i - 4, -1, 1, 14.85, HardlightVfx.rgba(LightBeam.tint(SLIT.charAt(i)), 1.0f));
        }
        int line = LightBeam.tint('v');
        for (double[] s : TROUGH) flat(p, vc, -5, 5, s[0], s[0] + 1, s[1], HardlightVfx.rgba(line, (float) s[2]));

        float share = HardlightSparks.share();
        if (share <= 0) return;
        rays(p, vc, time, share < 1, false);
        for (int m = 0; m < (share < 1 ? 1 : FRAMES); m++) {
            double a = time / LOOP + (double) m / FRAMES;
            frame(p, vc, a - Math.floor(a));
        }
    }

    /** The white core of the rays and the bright spots on them. */
    public static void light(PoseStack.Pose p, VertexConsumer add, Direction facing, double time) {
        float share = HardlightSparks.share();
        if (share <= 0) return;
        orient(facing);
        rays(p, add, time, share < 1, true);
    }

    private static void orient(Direction facing) {
        hx = facing.getStepX(); hy = facing.getStepY(); hz = facing.getStepZ();
        // The slit runs level on a side face, and east to west on the top and bottom.
        boolean alongZ = facing.getAxis() == Direction.Axis.X;
        ax = alongZ ? 0 : 1; ay = 0; az = alongZ ? 1 : 0;
        bx = ay * hz - az * hy; by = az * hx - ax * hz; bz = ax * hy - ay * hx;
        double x = (LightBeam.camX - 0.5) * 16, y = (LightBeam.camY - 0.5) * 16, z = (LightBeam.camZ - 0.5) * 16;
        camA = x * ax + y * ay + z * az;
        camH = x * hx + y * hy + z * hz + 8;
        camB = x * bx + y * by + z * bz;
    }

    /** One strip per ray, a pixel wide and turned to the camera, with one quad per pixel of its length. */
    private static void rays(PoseStack.Pose p, VertexConsumer vc, double time, boolean half, boolean additive) {
        int core = LightBeam.tint('c'), light = LightBeam.tint('m'), line = LightBeam.tint('v'), glow = LightBeam.tint('g');
        double bloom = additive ? AHConfig.BEAM_BLOOM_INTENSITY.get() : 1.0;
        double turn = time / LOOP;
        for (int j = 0; j < LEANS; j++) {
            for (int i = 0; i < COLUMNS; i++) {
                boolean strong = (i + j) % 2 == 0;
                if (half && !strong) continue;
                double r = i - 4.5, lean = j - 1, seed = SEED[j][i];
                double pa = r, ph = 14.9, pb = lean * 0.6;
                double da = r * 0.115, dh = 1, db = lean * 0.36;
                double l = Math.sqrt(da * da + dh * dh + db * db);
                da /= l; dh /= l; db /= l;
                double va = camA - pa, vh = camH - ph, vb = camB - pb;
                double sa = dh * vb - db * vh, sh = db * va - da * vb, sb = da * vh - dh * va;
                double w = Math.sqrt(sa * sa + sh * sh + sb * sb);
                if (w < 1.0e-4) continue; // seen exactly end on
                sa *= 0.5 / w; sh *= 0.5 / w; sb *= 0.5 / w;

                int length = (int) (15 + 5 * seed - Math.abs(r) * 0.9 - Math.abs(lean) * 2
                        + 2.2 * Math.sin(TAU * (turn * (strong ? 1 : 2) + seed)));
                double spot = (turn * (1 + (i * 3 + j) % 2) + seed) * SPOT_GAP;
                for (int n = 1; n < length; n++) {
                    double f = (double) n / length;
                    double e = spot - n;
                    e -= Math.floor(e / SPOT_GAP) * SPOT_GAP;
                    double hot = Math.max(0, 1 - Math.abs(e - 1.5) / 2.5) * (1 - f * 0.4);
                    int base = f < 0.18 ? HardlightVfx.mix(0xFFFFFF, core, (float) (f / 0.18))
                            : f < 0.38 ? HardlightVfx.mix(core, light, (float) ((f - 0.18) / 0.2))
                            : f < 0.65 ? HardlightVfx.mix(light, line, (float) ((f - 0.38) / 0.27))
                            : HardlightVfx.mix(line, glow, (float) ((f - 0.65) / 0.35));
                    int argb;
                    if (additive) {
                        double k = (0.5 * hot + Math.max(0, 0.3 - f) * 0.35) * bloom;
                        if (k <= 0.004) continue;
                        argb = LightBeam.additive(HardlightVfx.whiten(base, 0.3f), (float) k);
                    } else {
                        double k = (0.36 * Math.pow(1 - f, 0.8) + 0.05) * (strong ? 1 : 0.45) * Math.min(1, 0.35 + n * 0.13);
                        argb = HardlightVfx.rgba(HardlightVfx.whiten(base, (float) (0.6 * hot)), (float) Math.min(RAY_ALPHA, k * 1.35));
                    }
                    double a0 = pa + da * n, h0 = ph + dh * n, b0 = pb + db * n;
                    double a1 = a0 + da, h1 = h0 + dh, b1 = b0 + db;
                    quad(p, vc, a0 - sa, h0 - sh, b0 - sb, a0 + sa, h0 + sh, b0 + sb,
                            a1 + sa, h1 + sh, b1 + sb, a1 - sa, h1 - sh, b1 - sb, argb);
                }
            }
        }
    }

    /** One frame at {@code a} of its way up, 0 to 1. */
    private static void frame(PoseStack.Pose p, VertexConsumer vc, double a) {
        double alpha = Math.min(1, a * 8) * Math.pow(1 - a, 0.7);
        if (alpha <= 0.02) return;
        int rgb = HardlightVfx.mix(LightBeam.tint('c'), LightBeam.tint('v'), (float) Math.min(1, a * 1.6));
        int front = HardlightVfx.rgba(rgb, (float) alpha), side = HardlightVfx.rgba(HardlightVfx.mix(0, rgb, 0.84f), (float) alpha);
        double h = 17 + a * 17, la = 5 + a * 4.6, lb = 2.2 + a * 6.4, w = 0.5;
        for (int s = -1; s <= 1; s += 2) {
            bar(p, vc, -la - w, la + w, h - w, h + w, s * lb - w, s * lb + w, front, side);
            bar(p, vc, s * la - w, s * la + w, h - w, h + w, -lb + w, lb - w, front, side);
        }
    }

    /** A see-through bar. Only the sides turned to the camera are drawn, so it does not show its far side through itself. */
    private static void bar(PoseStack.Pose p, VertexConsumer vc, double a0, double a1, double h0, double h1, double b0, double b1,
                            int front, int side) {
        if (camH > h1) flat(p, vc, a0, a1, b0, b1, h1, front);
        else if (camH < h0) flat(p, vc, a0, a1, b0, b1, h0, side);
        if (camB > b1 || camB < b0) {
            double b = camB > b1 ? b1 : b0;
            quad(p, vc, a0, h0, b, a1, h0, b, a1, h1, b, a0, h1, b, side);
        }
        if (camA > a1 || camA < a0) {
            double a = camA > a1 ? a1 : a0;
            quad(p, vc, a, h0, b0, a, h0, b1, a, h1, b1, a, h1, b0, side);
        }
    }

    /** Rectangle level with the block's front. */
    private static void flat(PoseStack.Pose p, VertexConsumer vc, double a0, double a1, double b0, double b1, double h, int argb) {
        quad(p, vc, a0, h, b0, a1, h, b0, a1, h, b1, a0, h, b1, argb);
    }

    private static void quad(PoseStack.Pose p, VertexConsumer vc, double a1, double h1, double b1, double a2, double h2, double b2,
                             double a3, double h3, double b3, double a4, double h4, double b4, int argb) {
        HardlightVfx.quad(p, vc,
                at(a1, h1, b1, ax, hx, bx), at(a1, h1, b1, ay, hy, by), at(a1, h1, b1, az, hz, bz),
                at(a2, h2, b2, ax, hx, bx), at(a2, h2, b2, ay, hy, by), at(a2, h2, b2, az, hz, bz),
                at(a3, h3, b3, ax, hx, bx), at(a3, h3, b3, ay, hy, by), at(a3, h3, b3, az, hz, bz),
                at(a4, h4, b4, ax, hx, bx), at(a4, h4, b4, ay, hy, by), at(a4, h4, b4, az, hz, bz), argb);
    }

    private static double at(double a, double h, double b, double alongA, double alongH, double alongB) {
        return 0.5 + (a * alongA + (h - 8) * alongH + b * alongB) / 16;
    }
}

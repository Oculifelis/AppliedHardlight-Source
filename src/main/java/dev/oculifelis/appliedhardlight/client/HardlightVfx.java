package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Quaternionf;

/**
 * Hardlight geometry kit. Every shape is built from flat, full-bright quads in one translucent
 * emissive render type, so beams, rings and holograms stay crisp at any distance and work with
 * shader packs. All methods write into a caller supplied consumer for {@link #GLOW}.
 */
public final class HardlightVfx {
    public static final RenderType GLOW = RenderType.entityTranslucentEmissive(
            AppliedHardlightMod.id("textures/effect/hardlight_white.png"), false);
    /** AE2's own marker for a locked Conversion Monitor: small dots at the corners of the screen. */
    public static final RenderType MONITOR_LOCK = RenderType.entityTranslucentEmissive(
            new net.minecraft.resources.ResourceLocation("ae2", "textures/part/conversion_monitor_medium_locked.png"), false);

    public static final float PX = 1.0f / 16.0f;
    private static final int LIGHT = LightTexture.FULL_BRIGHT;
    private static final int OVERLAY = OverlayTexture.NO_OVERLAY;
    private static final double TAU = Math.PI * 2.0;
    private static final float MIN_ALPHA = 0.12f;

    /** Scratch frame for oriented shapes: right xyz, up xyz. Render thread only. */
    private static final double[] FRAME = new double[6];
    /** Scratch corner offsets for oriented prisms (4 corners x xyz). */
    private static final double[] CORNERS = new double[12];
    /** Scratch point for path lookups. */
    private static final double[] POINT = new double[3];

    private HardlightVfx() {}

    /** Turns a flat label toward the camera: +x to the viewer's right, +z at the viewer. */
    public static Quaternionf facingCamera() {
        return new Quaternionf(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation()).rotateY((float) Math.PI);
    }

    // ------------------------------------------------------------------ colour helpers

    public static int rgba(int rgb, float alpha) {
        if (alpha <= 0.02f) return rgb & 0xFFFFFF;
        float a = Math.min(1.0f, Math.max(MIN_ALPHA, alpha));
        return ((int) (a * 255.0f + 0.5f) << 24) | (rgb & 0xFFFFFF);
    }

    public static int rgb(float r, float g, float b) {
        return (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
    }

    public static int mix(int rgbA, int rgbB, float t) {
        float u = 1.0f - t;
        int r = (int) (((rgbA >> 16) & 0xFF) * u + ((rgbB >> 16) & 0xFF) * t);
        int g = (int) (((rgbA >> 8) & 0xFF) * u + ((rgbB >> 8) & 0xFF) * t);
        int b = (int) ((rgbA & 0xFF) * u + (rgbB & 0xFF) * t);
        return (r << 16) | (g << 8) | b;
    }

    public static int whiten(int rgb, float t) {
        return mix(rgb, 0xFFFFFF, t);
    }

    private static int shade(int argb, float k) {
        int r = (int) (((argb >> 16) & 0xFF) * k);
        int g = (int) (((argb >> 8) & 0xFF) * k);
        int b = (int) ((argb & 0xFF) * k);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    private static int clamp255(float f) {
        return Math.min(255, Math.max(0, (int) (f * 255.0f + 0.5f)));
    }

    private static boolean visible(int argb) {
        return (argb >>> 24) != 0;
    }

    // ------------------------------------------------------------------ raw emitters

    private static void vtx(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z, int argb) {
        vc.vertex(p.pose(), (float) x, (float) y, (float) z)
                .color(argb)
                .uv(0.5f, 0.5f)
                .overlayCoords(OVERLAY)
                .uv2(LIGHT)
                .normal(0.0f, 1.0f, 0.0f).endVertex();
    }

    /** Flat textured rectangle facing +z. The texture runs from (u0, v0) at its top left to (u1, v1), in 0 to 1. */
    public static void texturedQuad(PoseStack.Pose p, VertexConsumer vc, double x0, double y0, double x1, double y1, double z,
                                    float u0, float v0, float u1, float v1, int argb) {
        uvVtx(p, vc, x0, y0, z, u0, v1, argb);
        uvVtx(p, vc, x1, y0, z, u1, v1, argb);
        uvVtx(p, vc, x1, y1, z, u1, v0, argb);
        uvVtx(p, vc, x0, y1, z, u0, v0, argb);
    }

    private static void uvVtx(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z, float u, float v, int argb) {
        vc.vertex(p.pose(), (float) x, (float) y, (float) z)
                .color(argb)
                .uv(u, v)
                .overlayCoords(OVERLAY)
                .uv2(LIGHT)
                .normal(0.0f, 1.0f, 0.0f).endVertex();
    }

    public static void quad(PoseStack.Pose p, VertexConsumer vc,
                            double x1, double y1, double z1, double x2, double y2, double z2,
                            double x3, double y3, double z3, double x4, double y4, double z4, int argb) {
        vtx(p, vc, x1, y1, z1, argb);
        vtx(p, vc, x2, y2, z2, argb);
        vtx(p, vc, x3, y3, z3, argb);
        vtx(p, vc, x4, y4, z4, argb);
    }

    /** Quad with its own colour on each corner, for soft gradients. */
    public static void quad4(PoseStack.Pose p, VertexConsumer vc,
                             double x1, double y1, double z1, double x2, double y2, double z2,
                             double x3, double y3, double z3, double x4, double y4, double z4,
                             int c1, int c2, int c3, int c4) {
        vtx(p, vc, x1, y1, z1, c1);
        vtx(p, vc, x2, y2, z2, c2);
        vtx(p, vc, x3, y3, z3, c3);
        vtx(p, vc, x4, y4, z4, c4);
    }

    /** Quad with colour c0 on the first two corners and c1 on the last two. */
    private static void quad2(PoseStack.Pose p, VertexConsumer vc,
                              double x1, double y1, double z1, double x2, double y2, double z2,
                              double x3, double y3, double z3, double x4, double y4, double z4, int c0, int c1) {
        vtx(p, vc, x1, y1, z1, c0);
        vtx(p, vc, x2, y2, z2, c0);
        vtx(p, vc, x3, y3, z3, c1);
        vtx(p, vc, x4, y4, z4, c1);
    }

    // ------------------------------------------------------------------ boxes and bars

    /** Axis aligned solid box with a bright top and slightly dimmer sides. */
    public static void box(PoseStack.Pose p, VertexConsumer vc, double x0, double y0, double z0,
                           double x1, double y1, double z1, int argb) {
        if (!visible(argb)) return;
        int side = shade(argb, 0.84f);
        quad(p, vc, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, argb);
        quad(p, vc, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, side);
        quad(p, vc, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, side);
        quad(p, vc, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, side);
        quad(p, vc, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, side);
        quad(p, vc, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, side);
    }

    public static void cube(PoseStack.Pose p, VertexConsumer vc, double cx, double cy, double cz, double half, int argb) {
        box(p, vc, cx - half, cy - half, cz - half, cx + half, cy + half, cz + half, argb);
    }

    /** Fills FRAME with a right/up pair perpendicular to the unit direction d. */
    private static void frame(double dx, double dy, double dz) {
        double rx, ry, rz;
        if (Math.abs(dy) > 0.95) {
            // ref = (1,0,0): d x ref = (0, dz, -dy)
            rx = 0.0; ry = dz; rz = -dy;
        } else {
            // ref = (0,1,0): d x ref = (-dz, 0, dx)
            rx = -dz; ry = 0.0; rz = dx;
        }
        double rl = Math.sqrt(rx * rx + ry * ry + rz * rz);
        rx /= rl; ry /= rl; rz /= rl;
        FRAME[0] = rx; FRAME[1] = ry; FRAME[2] = rz;
        FRAME[3] = ry * dz - rz * dy;
        FRAME[4] = rz * dx - rx * dz;
        FRAME[5] = rx * dy - ry * dx;
    }

    private static void corners(double half) {
        double rx = FRAME[0] * half, ry = FRAME[1] * half, rz = FRAME[2] * half;
        double ux = FRAME[3] * half, uy = FRAME[4] * half, uz = FRAME[5] * half;
        CORNERS[0] = -rx - ux; CORNERS[1] = -ry - uy; CORNERS[2] = -rz - uz;
        CORNERS[3] = rx - ux;  CORNERS[4] = ry - uy;  CORNERS[5] = rz - uz;
        CORNERS[6] = rx + ux;  CORNERS[7] = ry + uy;  CORNERS[8] = rz + uz;
        CORNERS[9] = -rx + ux; CORNERS[10] = -ry + uy; CORNERS[11] = -rz + uz;
    }

    /** Square-section prism along a-b using the current CORNERS, colour c0 at a and c1 at b. */
    private static void prismSides(PoseStack.Pose p, VertexConsumer vc, double ax, double ay, double az,
                                   double bx, double by, double bz, int c0, int c1) {
        for (int k = 0; k < 4; k++) {
            int i = k * 3, j = ((k + 1) & 3) * 3;
            quad2(p, vc,
                    ax + CORNERS[i], ay + CORNERS[i + 1], az + CORNERS[i + 2],
                    ax + CORNERS[j], ay + CORNERS[j + 1], az + CORNERS[j + 2],
                    bx + CORNERS[j], by + CORNERS[j + 1], bz + CORNERS[j + 2],
                    bx + CORNERS[i], by + CORNERS[i + 1], bz + CORNERS[i + 2], c0, c1);
        }
    }

    private static void prismCap(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z, int c) {
        quad(p, vc, x + CORNERS[0], y + CORNERS[1], z + CORNERS[2], x + CORNERS[3], y + CORNERS[4], z + CORNERS[5],
                x + CORNERS[6], y + CORNERS[7], z + CORNERS[8], x + CORNERS[9], y + CORNERS[10], z + CORNERS[11], c);
    }

    /** Solid square bar between two points (thin quad bar, replaces GL lines). */
    public static void bar(PoseStack.Pose p, VertexConsumer vc, double ax, double ay, double az,
                           double bx, double by, double bz, double half, int argb) {
        if (!visible(argb)) return;
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-4) return;
        dx /= len; dy /= len; dz /= len;
        frame(dx, dy, dz);
        corners(half);
        // extend by half so bars meet cleanly at corners
        ax -= dx * half; ay -= dy * half; az -= dz * half;
        bx += dx * half; by += dy * half; bz += dz * half;
        prismSides(p, vc, ax, ay, az, bx, by, bz, argb, argb);
        prismCap(p, vc, ax, ay, az, argb);
        prismCap(p, vc, bx, by, bz, argb);
    }

    /** Short wide block centred on a point and aligned to a direction (beam collars, pips). */
    public static void collar(PoseStack.Pose p, VertexConsumer vc, double cx, double cy, double cz,
                              double dx, double dy, double dz, double halfLen, double halfW, int argb) {
        if (!visible(argb)) return;
        frame(dx, dy, dz);
        corners(halfW);
        double ax = cx - dx * halfLen, ay = cy - dy * halfLen, az = cz - dz * halfLen;
        double bx = cx + dx * halfLen, by = cy + dy * halfLen, bz = cz + dz * halfLen;
        prismSides(p, vc, ax, ay, az, bx, by, bz, argb, argb);
        prismCap(p, vc, ax, ay, az, argb);
        prismCap(p, vc, bx, by, bz, argb);
    }

    /** Wire cube made of solid bars. */
    public static void wireCube(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z,
                                double half, double thick, int argb) {
        if (!visible(argb)) return;
        double x0 = x - half, x1 = x + half, y0 = y - half, y1 = y + half, z0 = z - half, z1 = z + half;
        double t = thick;
        // four vertical posts
        box(p, vc, x0 - t, y0 - t, z0 - t, x0 + t, y1 + t, z0 + t, argb);
        box(p, vc, x1 - t, y0 - t, z0 - t, x1 + t, y1 + t, z0 + t, argb);
        box(p, vc, x0 - t, y0 - t, z1 - t, x0 + t, y1 + t, z1 + t, argb);
        box(p, vc, x1 - t, y0 - t, z1 - t, x1 + t, y1 + t, z1 + t, argb);
        // x rails
        box(p, vc, x0 + t, y0 - t, z0 - t, x1 - t, y0 + t, z0 + t, argb);
        box(p, vc, x0 + t, y1 - t, z0 - t, x1 - t, y1 + t, z0 + t, argb);
        box(p, vc, x0 + t, y0 - t, z1 - t, x1 - t, y0 + t, z1 + t, argb);
        box(p, vc, x0 + t, y1 - t, z1 - t, x1 - t, y1 + t, z1 + t, argb);
        // z rails
        box(p, vc, x0 - t, y0 - t, z0 + t, x0 + t, y0 + t, z1 - t, argb);
        box(p, vc, x1 - t, y0 - t, z0 + t, x1 + t, y0 + t, z1 - t, argb);
        box(p, vc, x0 - t, y1 - t, z0 + t, x0 + t, y1 + t, z1 - t, argb);
        box(p, vc, x1 - t, y1 - t, z0 + t, x1 + t, y1 + t, z1 - t, argb);
    }

    // ------------------------------------------------------------------ beams

    /** Brightness band along a beam: 1 at the band centre, 0 between bands (period one block). */
    private static float band(double s) {
        return (float) (0.5 + 0.5 * Math.cos(TAU * s));
    }

    /**
     * Hardlight beam from a to b: a near-white core, a thin theme sheath with crisp bright edges,
     * scrolling energy bands and square pips every block. {@code startDist} is the distance of
     * {@code a} along the whole path so the pattern runs on smoothly across segments.
     */
    public static void beam(PoseStack.Pose p, VertexConsumer vc, double ax, double ay, double az,
                            double bx, double by, double bz, HardlightTheme theme,
                            float coreHalf, float sheathHalf, float alpha, double scroll, double startDist, boolean pips) {
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.01 || alpha <= 0.02f) return;
        dx /= len; dy /= len; dz /= len;
        frame(dx, dy, dz);

        int glow = theme.glowColor();
        int rim = whiten(glow, 0.45f);
        int core = whiten(theme.coreColor(), 0.55f);

        int n = Math.max(1, (int) Math.ceil(len / 0.2));
        double step = len / n;
        double rx = FRAME[0], ry = FRAME[1], rz = FRAME[2];
        double ux = FRAME[3], uy = FRAME[4], uz = FRAME[5];

        for (int i = 0; i < n; i++) {
            double t0 = i * step, t1 = (i + 1) * step;
            double px0 = ax + dx * t0, py0 = ay + dy * t0, pz0 = az + dz * t0;
            double px1 = ax + dx * t1, py1 = ay + dy * t1, pz1 = az + dz * t1;
            float b0 = band(startDist + t0 - scroll);
            float b1 = band(startDist + t1 - scroll);

            // core
            corners(coreHalf);
            prismSides(p, vc, px0, py0, pz0, px1, py1, pz1,
                    rgba(core, alpha * (0.82f + 0.18f * b0)), rgba(core, alpha * (0.82f + 0.18f * b1)));

            // sheath: each face is rim strip / clear interior / rim strip
            int in0 = rgba(glow, alpha * (0.20f + 0.22f * b0));
            int in1 = rgba(glow, alpha * (0.20f + 0.22f * b1));
            int rim0 = rgba(rim, alpha * (0.80f + 0.20f * b0));
            int rim1 = rgba(rim, alpha * (0.80f + 0.20f * b1));
            double h = sheathHalf;
            double e = sheathHalf * 0.62; // inner edge of the rim strip
            for (int k = 0; k < 4; k++) {
                // face k spans from corner k to corner k+1; express as (normal offset n, tangent t)
                double nx, ny, nz, tx, ty, tz;
                switch (k) {
                    case 0 -> { nx = -ux; ny = -uy; nz = -uz; tx = rx; ty = ry; tz = rz; }
                    case 1 -> { nx = rx; ny = ry; nz = rz; tx = ux; ty = uy; tz = uz; }
                    case 2 -> { nx = ux; ny = uy; nz = uz; tx = -rx; ty = -ry; tz = -rz; }
                    default -> { nx = -rx; ny = -ry; nz = -rz; tx = -ux; ty = -uy; tz = -uz; }
                }
                double cx0 = px0 + nx * h, cy0 = py0 + ny * h, cz0 = pz0 + nz * h;
                double cx1 = px1 + nx * h, cy1 = py1 + ny * h, cz1 = pz1 + nz * h;
                strip(p, vc, cx0, cy0, cz0, cx1, cy1, cz1, tx, ty, tz, -h, -e, rim0, rim1);
                strip(p, vc, cx0, cy0, cz0, cx1, cy1, cz1, tx, ty, tz, -e, e, in0, in1);
                strip(p, vc, cx0, cy0, cz0, cx1, cy1, cz1, tx, ty, tz, e, h, rim0, rim1);
            }
        }

        if (pips) {
            int pip = rgba(whiten(rim, 0.5f), alpha);
            double first = Math.ceil(startDist - scroll) + scroll;
            double end = startDist + len;
            for (double s = first; s < end; s += 1.0) {
                double t = s - startDist;
                if (t < 0.12 || t > len - 0.12) continue;
                collar(p, vc, ax + dx * t, ay + dy * t, az + dz * t, dx, dy, dz, PX * 0.5, sheathHalf + PX * 0.25, pip);
            }
        }
    }

    private static void strip(PoseStack.Pose p, VertexConsumer vc,
                              double cx0, double cy0, double cz0, double cx1, double cy1, double cz1,
                              double tx, double ty, double tz, double w0, double w1, int c0, int c1) {
        if (!visible(c0) && !visible(c1)) return;
        quad2(p, vc,
                cx0 + tx * w0, cy0 + ty * w0, cz0 + tz * w0,
                cx0 + tx * w1, cy0 + ty * w1, cz0 + tz * w1,
                cx1 + tx * w1, cy1 + ty * w1, cz1 + tz * w1,
                cx1 + tx * w0, cy1 + ty * w0, cz1 + tz * w0, c0, c1);
    }

    /** Bright collar where a beam leaves an emitter or a mirror. */
    public static void beamCollar(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z,
                                  double dx, double dy, double dz, float sheathHalf, HardlightTheme theme, float alpha) {
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1.0e-4) return;
        dx /= l; dy /= l; dz /= l;
        collar(p, vc, x, y, z, dx, dy, dz, PX, sheathHalf + PX * 0.6, rgba(whiten(theme.glowColor(), 0.35f), alpha * 0.95f));
        collar(p, vc, x + dx * PX * 1.5, y + dy * PX * 1.5, z + dz * PX * 1.5, dx, dy, dz, PX * 0.5,
                sheathHalf + PX * 0.3, rgba(whiten(theme.coreColor(), 0.6f), alpha));
    }

    /** Arc of hardlight following a quadratic curve, used for assembler links. */
    public static void bezierArc(PoseStack.Pose p, VertexConsumer vc, double ax, double ay, double az,
                                 double bx, double by, double bz, double arcHeight,
                                 HardlightTheme theme, float alpha, double scroll) {
        double mx = (ax + bx) * 0.5, my = (ay + by) * 0.5 + arcHeight, mz = (az + bz) * 0.5;
        int segs = 12;
        double px = ax, py = ay, pz = az, dist = 0.0;
        for (int i = 1; i <= segs; i++) {
            double t = (double) i / segs, u = 1.0 - t;
            double x = ax * u * u + mx * 2 * u * t + bx * t * t;
            double y = ay * u * u + my * 2 * u * t + by * t * t;
            double z = az * u * u + mz * 2 * u * t + bz * t * t;
            beam(p, vc, px, py, pz, x, y, z, theme, 0.012f, 0.03f, alpha, scroll, dist, false);
            dist += Math.sqrt((x - px) * (x - px) + (y - py) * (y - py) + (z - pz) * (z - pz));
            px = x; py = y; pz = z;
        }
    }

    // ------------------------------------------------------------------ paths

    /** Cumulative lengths for a flat xyz point array; returns total length. */
    public static double cumulate(double[] pts, int count, double[] cum) {
        cum[0] = 0.0;
        for (int i = 1; i < count; i++) {
            double dx = pts[i * 3] - pts[i * 3 - 3];
            double dy = pts[i * 3 + 1] - pts[i * 3 - 2];
            double dz = pts[i * 3 + 2] - pts[i * 3 - 1];
            cum[i] = cum[i - 1] + Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        return cum[count - 1];
    }

    /** Point at a distance along a path; the result is written to {@code out} (xyz). */
    public static double[] pointAt(double[] pts, double[] cum, int count, double dist, double[] out) {
        if (out == null) out = POINT;
        if (count < 2 || dist <= 0.0) {
            out[0] = pts[0]; out[1] = pts[1]; out[2] = pts[2];
            return out;
        }
        for (int i = 1; i < count; i++) {
            if (dist <= cum[i] || i == count - 1) {
                double segLen = cum[i] - cum[i - 1];
                double t = segLen > 1.0e-5 ? Math.min(1.0, (dist - cum[i - 1]) / segLen) : 0.0;
                out[0] = pts[i * 3 - 3] + (pts[i * 3] - pts[i * 3 - 3]) * t;
                out[1] = pts[i * 3 - 2] + (pts[i * 3 + 1] - pts[i * 3 - 2]) * t;
                out[2] = pts[i * 3 - 1] + (pts[i * 3 + 2] - pts[i * 3 - 1]) * t;
                return out;
            }
        }
        return out;
    }

    /** Glowing packet: bar cage around the ghost item plus a short pixel trail behind it. */
    public static void packet(PoseStack.Pose p, VertexConsumer vc, double[] pts, double[] cum, int count,
                              double dist, HardlightTheme theme) {
        double[] at = pointAt(pts, cum, count, dist, null);
        double x = at[0], y = at[1], z = at[2];
        wireCube(p, vc, x, y, z, 0.17, PX * 0.35, rgba(whiten(theme.coreColor(), 0.4f), 0.9f));
        int trail = theme.packetTrailColor();
        for (int j = 0; j < 4; j++) {
            double d = dist - 0.15 * (j + 1) - 0.08;
            if (d <= 0.0) break;
            double[] q = pointAt(pts, cum, count, d, null);
            double half = PX * (1.0 - j * 0.18);
            cube(p, vc, q[0], q[1], q[2], half, rgba(whiten(trail, 0.25f - j * 0.05f), 0.9f - j * 0.2f));
        }
    }

    // ------------------------------------------------------------------ rings

    /**
     * Flat halo ring with a square cross-section, built from quads so it keeps its thickness from
     * every angle. {@code segs} segments separated by {@code gapFrac} of a segment; the first
     * {@code fill} fraction of the segments use {@code onColor}, the rest {@code offColor}.
     */
    public static void haloRing(PoseStack.Pose p, VertexConsumer vc, double cx, double cy, double cz,
                                double radius, double width, double height, int segs, float gapFrac,
                                float fill, double rotation, int onColor, int offColor) {
        if (radius <= 0.0) return;
        double ri = Math.max(0.0, radius - width * 0.5), ro = radius + width * 0.5;
        double y0 = cy - height * 0.5, y1 = cy + height * 0.5;
        int lit = Math.round(Math.max(0.0f, Math.min(1.0f, fill)) * segs);
        double segAng = TAU / segs;
        double gap = segAng * gapFrac * 0.5;
        int slicesPer = Math.max(1, (int) Math.ceil(48.0 / segs));
        for (int k = 0; k < segs; k++) {
            int col = k < lit ? onColor : offColor;
            if (!visible(col)) continue;
            int side = shade(col, 0.8f);
            double a0 = rotation + k * segAng + gap;
            double a1 = rotation + (k + 1) * segAng - gap;
            double sl = (a1 - a0) / slicesPer;
            for (int s = 0; s < slicesPer; s++) {
                double b0 = a0 + s * sl, b1 = b0 + sl;
                double c0 = Math.cos(b0), s0 = Math.sin(b0), c1 = Math.cos(b1), s1 = Math.sin(b1);
                double ix0 = cx + c0 * ri, iz0 = cz + s0 * ri, ix1 = cx + c1 * ri, iz1 = cz + s1 * ri;
                double ox0 = cx + c0 * ro, oz0 = cz + s0 * ro, ox1 = cx + c1 * ro, oz1 = cz + s1 * ro;
                quad(p, vc, ix0, y1, iz0, ox0, y1, oz0, ox1, y1, oz1, ix1, y1, iz1, col);
                quad(p, vc, ix0, y0, iz0, ix1, y0, iz1, ox1, y0, oz1, ox0, y0, oz0, side);
                quad(p, vc, ox0, y0, oz0, ox1, y0, oz1, ox1, y1, oz1, ox0, y1, oz0, side);
                quad(p, vc, ix0, y0, iz0, ix0, y1, iz0, ix1, y1, iz1, ix1, y0, iz1, side);
            }
            if (gapFrac > 0.0f) {
                double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
                quad(p, vc, cx + c0 * ri, y0, cz + s0 * ri, cx + c0 * ro, y0, cz + s0 * ro,
                        cx + c0 * ro, y1, cz + s0 * ro, cx + c0 * ri, y1, cz + s0 * ri, side);
                quad(p, vc, cx + c1 * ri, y0, cz + s1 * ri, cx + c1 * ri, y1, cz + s1 * ri,
                        cx + c1 * ro, y1, cz + s1 * ro, cx + c1 * ro, y0, cz + s1 * ro, side);
            }
        }
    }

    /** Solid unbroken halo ring, one pixel wide and one pixel tall. */
    public static void halo(PoseStack.Pose p, VertexConsumer vc, double cx, double cy, double cz,
                            double radius, int argb) {
        haloRing(p, vc, cx, cy, cz, radius, PX, PX, 1, 0.0f, 1.0f, 0.0, argb, 0);
    }

    // ------------------------------------------------------------------ holograms and cones

    /**
     * Hologram shell: an open cylinder cut into one-pixel horizontal bands with alternating
     * strength, a bright band climbing upward, and thin tinted rings at the top and bottom edges.
     */
    public static void scanShell(PoseStack.Pose p, VertexConsumer vc, double cx, double y0, double y1, double cz,
                                 double radius, int sides, double time, float speed, int rgb, float alpha) {
        scanShell(p, vc, cx, y0, y1, cz, radius, sides, time, speed, rgb, alpha, true);
    }

    /** Hologram shell as above; {@code edgeRings} false leaves out the rings at the top and bottom edges. */
    public static void scanShell(PoseStack.Pose p, VertexConsumer vc, double cx, double y0, double y1, double cz,
                                 double radius, int sides, double time, float speed, int rgb, float alpha,
                                 boolean edgeRings) {
        double height = y1 - y0;
        if (height <= 0.0 || alpha <= 0.02f) return;
        int bands = Math.max(2, (int) Math.round(height / PX));
        double bh = height / bands;
        double climb = (time * 0.035 * speed) % 1.0;
        int tint = whiten(rgb, 0.3f);
        for (int i = 0; i < bands; i++) {
            double by0 = y0 + i * bh, by1 = by0 + bh;
            double rel = ((by0 - y0) / height - climb + 1.0) % 1.0;
            float hot = rel < 0.12 ? (float) (1.0 - rel / 0.12) : 0.0f;
            float a = alpha * ((i & 1) == 0 ? 0.55f : 0.25f) + alpha * 0.6f * hot;
            if (a <= 0.02f) continue;
            int col = rgba(hot > 0.0f ? whiten(rgb, 0.5f * hot) : rgb, a);
            for (int s = 0; s < sides; s++) {
                double a0 = TAU * s / sides, a1 = TAU * (s + 1) / sides;
                double x0 = cx + Math.cos(a0) * radius, z0 = cz + Math.sin(a0) * radius;
                double x1 = cx + Math.cos(a1) * radius, z1 = cz + Math.sin(a1) * radius;
                quad(p, vc, x0, by0, z0, x1, by0, z1, x1, by1, z1, x0, by1, z0, col);
            }
        }
        if (!edgeRings) return;
        haloRing(p, vc, cx, y0, cz, radius, PX * 0.5, PX * 0.5, 1, 0.0f, 1.0f, 0.0, rgba(tint, alpha * 1.6f), 0);
        haloRing(p, vc, cx, y1, cz, radius, PX * 0.5, PX * 0.5, 1, 0.0f, 1.0f, 0.0, rgba(tint, alpha * 1.6f), 0);
    }

    /**
     * Projection cone made of stacked bands whose strength falls off toward the top, with a slow
     * drifting variation between bands.
     */
    public static void projectionCone(PoseStack.Pose p, VertexConsumer vc, double cx, double y0, double y1, double cz,
                                      double rBottom, double rTop, int rgb, float alpha, double time) {
        if (y1 <= y0 || alpha <= 0.02f) return;
        int bands = 6;
        int sides = 16;
        double bh = (y1 - y0) / bands;
        for (int j = 0; j < bands; j++) {
            double f0 = (double) j / bands, f1 = (double) (j + 1) / bands;
            double ya = y0 + j * bh, yb = ya + bh - PX * 0.25;
            double ra = rBottom + (rTop - rBottom) * f0, rb = rBottom + (rTop - rBottom) * (f1 - PX * 0.25 / (y1 - y0));
            float drift = 0.85f + 0.15f * (float) Math.sin(j * 1.3 - time * 0.08);
            float fall = 1.0f - 0.7f * (float) f0;
            float a = alpha * fall * drift * ((j & 1) == 0 ? 1.0f : 0.8f);
            if (a <= 0.02f) continue;
            int col = rgba(rgb, a);
            int colTop = rgba(rgb, a * 0.8f);
            for (int s = 0; s < sides; s++) {
                double a0 = TAU * s / sides, a1 = TAU * (s + 1) / sides;
                double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
                quad2(p, vc, cx + c0 * ra, ya, cz + s0 * ra, cx + c1 * ra, ya, cz + s1 * ra,
                        cx + c1 * rb, yb, cz + s1 * rb, cx + c0 * rb, yb, cz + s0 * rb, col, colTop);
            }
        }
    }

    /** Faceted octahedron crystal. */
    public static void octahedron(PoseStack.Pose p, VertexConsumer vc, double cx, double cy, double cz,
                                  double radius, double height, int argb) {
        if (!visible(argb)) return;
        int lower = shade(argb, 0.78f);
        double tx = cx, ty = cy + height, tz = cz;
        double bx = cx, by = cy - height, bz = cz;
        for (int i = 0; i < 4; i++) {
            double a0 = Math.PI * 0.5 * i, a1 = Math.PI * 0.5 * (i + 1);
            double x0 = cx + Math.cos(a0) * radius, z0 = cz + Math.sin(a0) * radius;
            double x1 = cx + Math.cos(a1) * radius, z1 = cz + Math.sin(a1) * radius;
            quad(p, vc, tx, ty, tz, tx, ty, tz, x1, cy, z1, x0, cy, z0, argb);
            quad(p, vc, bx, by, bz, bx, by, bz, x0, cy, z0, x1, cy, z1, lower);
        }
    }

    /** Flat square scan plane with a bright bar rim, used for the print layer. */
    public static void scanPlane(PoseStack.Pose p, VertexConsumer vc, double cx, double y, double cz,
                                 double half, int rgb, float alpha) {
        if (alpha <= 0.02f) return;
        quad(p, vc, cx - half, y, cz - half, cx - half, y, cz + half, cx + half, y, cz + half, cx + half, y, cz - half,
                rgba(rgb, alpha * 0.28f));
        int rim = rgba(whiten(rgb, 0.6f), alpha);
        double t = PX * 0.4;
        box(p, vc, cx - half - t, y - t, cz - half - t, cx + half + t, y + t, cz - half + t, rim);
        box(p, vc, cx - half - t, y - t, cz + half - t, cx + half + t, y + t, cz + half + t, rim);
        box(p, vc, cx - half - t, y - t, cz - half + t, cx - half + t, y + t, cz + half - t, rim);
        box(p, vc, cx + half - t, y - t, cz - half + t, cx + half + t, y + t, cz + half - t, rim);
    }

    public static int fullBright() { return LIGHT; }
    public static int noOverlay() { return OVERLAY; }
}

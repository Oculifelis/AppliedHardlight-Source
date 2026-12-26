package dev.oculifelis.appliedhardlight.client;

import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.jspecify.annotations.Nullable;

/**
 * Soft light beam: camera-facing ribbons along a gently curling spine instead of a hard box. Two see-through
 * strands in the theme glow colour (drawn with {@link HardlightVfx#GLOW}) and one narrow white core drawn
 * additive ({@link #ADD}). Each ribbon fades to nothing at its edges, swells near the source, tapers into the
 * target, and carries a pulse that travels from source to target.
 */
public final class SoftBeam {
    /**
     * The vanilla energy swirl pipeline, except it writes colour only, so water, particles and other beams
     * drawn later still show through the core. Registered in {@link AHClientEvents}.
     */
    public static final RenderPipeline CORE_PIPELINE = energySwirl(null).toBuilder()
            .withLocation(AppliedHardlightMod.id("pipeline/soft_beam_core"))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();

    /** Additive pass for the white core. */
    public static final RenderType ADD = RenderType.create("appliedhardlight_soft_beam_core",
            RenderSetup.builder(stage -> stage == null ? CORE_PIPELINE : energySwirl(stage))
                    .withTexture("Sampler0", AppliedHardlightMod.id("textures/effect/hardlight_white.png"))
                    .setTextureTransform(new TextureTransform.OffsetTextureTransform(0.0f, 0.0f))
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup());

    private static final int SEGS = 14;
    private static final int LIGHT = 0xF000F0;
    private static final double TAU = Math.PI * 2.0;

    private SoftBeam() {}

    /** The vanilla energy swirl pipeline: the plain one for null, else the one for that improved transparency stage. */
    private static RenderPipeline energySwirl(@Nullable OitStage stage) {
        return RenderPipelines.entity(new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.ENERGY_SWIRL, stage));
    }

    /** The see-through glow strands. Call with a {@link HardlightVfx#GLOW} consumer. */
    public static void glow(PoseStack.Pose p, VertexConsumer vc, double ax, double ay, double az,
                            double bx, double by, double bz, double camX, double camY, double camZ,
                            int rgb, float alpha, double time, double seed) {
        // wide faint haze, then a tighter brighter strand on its own curl
        ribbon(p, vc, ax, ay, az, bx, by, bz, camX, camY, camZ, 0.055, 0.030, rgb, alpha * 0.30f, time, seed, false);
        ribbon(p, vc, ax, ay, az, bx, by, bz, camX, camY, camZ, 0.026, 0.022, HardlightVfx.whiten(rgb, 0.15f),
                alpha * 0.62f, time * 1.3, seed + 1.7, false);
    }

    /** The narrow white core. Call with an {@link #ADD} consumer. */
    public static void core(PoseStack.Pose p, VertexConsumer vc, double ax, double ay, double az,
                            double bx, double by, double bz, double camX, double camY, double camZ,
                            int rgb, float alpha, double time, double seed) {
        ribbon(p, vc, ax, ay, az, bx, by, bz, camX, camY, camZ, 0.010, 0.022, HardlightVfx.whiten(rgb, 0.7f),
                alpha * 0.85f, time * 1.3, seed + 1.7, true);
    }

    private static void ribbon(PoseStack.Pose p, VertexConsumer vc, double ax, double ay, double az,
                               double bx, double by, double bz, double camX, double camY, double camZ,
                               double halfWidth, double curl, int rgb, float alpha, double time, double seed,
                               boolean additive) {
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.01 || alpha <= 0.02f) return;
        dx /= len; dy /= len; dz /= len;
        // two directions across the beam for the curl
        double rx, ry, rz;
        if (Math.abs(dy) < 0.95) { rx = dz; ry = 0; rz = -dx; } else { rx = 1; ry = 0; rz = 0; }
        double rl = Math.sqrt(rx * rx + ry * ry + rz * rz);
        rx /= rl; ry /= rl; rz /= rl;
        double ux = dy * rz - dz * ry, uy = dz * rx - dx * rz, uz = dx * ry - dy * rx;

        double[] px = new double[SEGS + 1], py = new double[SEGS + 1], pz = new double[SEGS + 1];
        double[] w = new double[SEGS + 1];
        float[] a = new float[SEGS + 1];
        for (int i = 0; i <= SEGS; i++) {
            double t = (double) i / SEGS;
            double env = Math.sin(Math.PI * t);
            double ph = t * TAU * 1.4 - time * 0.22 + seed;
            double c = curl * env;
            px[i] = ax + dx * len * t + (rx * Math.sin(ph) + ux * Math.cos(ph * 0.8)) * c;
            py[i] = ay + dy * len * t + (ry * Math.sin(ph) + uy * Math.cos(ph * 0.8)) * c;
            pz[i] = az + dz * len * t + (rz * Math.sin(ph) + uz * Math.cos(ph * 0.8)) * c;
            // swells just after the source, tapers into the target
            w[i] = halfWidth * (0.55 + 0.75 * Math.sin(Math.PI * Math.min(1.0, t * 1.6))) * (1.0 - 0.6 * t);
            double pulse = Math.cos(TAU * (t * 1.2 - time * 0.045 + seed * 0.3));
            pulse = Math.max(0.0, pulse);
            float fadeEnds = (float) Math.min(1.0, Math.min(t / 0.12, (1.0 - t) / 0.08 + 0.35));
            a[i] = alpha * fadeEnds * (float) (0.62 + 0.38 * pulse * pulse * pulse);
        }
        for (int i = 0; i < SEGS; i++) {
            emit(p, vc, px, py, pz, w, a, i, camX, camY, camZ, rgb, additive);
        }
    }

    private static void emit(PoseStack.Pose p, VertexConsumer vc, double[] px, double[] py, double[] pz,
                             double[] w, float[] a, int i, double camX, double camY, double camZ, int rgb, boolean additive) {
        double[] s0 = side(px, py, pz, i, camX, camY, camZ);
        double[] s1 = side(px, py, pz, i + 1, camX, camY, camZ);
        int c0 = color(rgb, a[i], additive), c1 = color(rgb, a[i + 1], additive);
        int e0 = color(rgb, 0f, additive), e1 = e0;
        double w0 = w[i], w1 = w[i + 1];
        for (int k = -1; k <= 1; k += 2) {
            vtx(p, vc, px[i], py[i], pz[i], c0);
            vtx(p, vc, px[i] + s0[0] * w0 * k, py[i] + s0[1] * w0 * k, pz[i] + s0[2] * w0 * k, e0);
            vtx(p, vc, px[i + 1] + s1[0] * w1 * k, py[i + 1] + s1[1] * w1 * k, pz[i + 1] + s1[2] * w1 * k, e1);
            vtx(p, vc, px[i + 1], py[i + 1], pz[i + 1], c1);
        }
    }

    /** Unit vector across the ribbon at point i, facing the camera. */
    private static double[] side(double[] px, double[] py, double[] pz, int i, double camX, double camY, double camZ) {
        int i0 = Math.max(0, i - 1), i1 = Math.min(px.length - 1, i + 1);
        double tx = px[i1] - px[i0], ty = py[i1] - py[i0], tz = pz[i1] - pz[i0];
        double vx = camX - px[i], vy = camY - py[i], vz = camZ - pz[i];
        double sx = ty * vz - tz * vy, sy = tz * vx - tx * vz, sz = tx * vy - ty * vx;
        double l = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (l < 1.0e-6) return new double[] {1, 0, 0};
        return new double[] {sx / l, sy / l, sz / l};
    }

    private static int color(int rgb, float alpha, boolean additive) {
        if (!additive) return HardlightVfx.rgba(rgb, alpha);
        // additive: brightness lives in the colour, alpha stays opaque so nothing is cut out
        float k = Math.max(0f, Math.min(1f, alpha));
        int r = (int) (((rgb >> 16) & 0xFF) * k), g = (int) (((rgb >> 8) & 0xFF) * k), b = (int) ((rgb & 0xFF) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static void vtx(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z, int argb) {
        vc.addVertex(p, (float) x, (float) y, (float) z)
                .setColor(argb)
                .setUv(0.5f, 0.5f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LIGHT)
                .setNormal(0.0f, 1.0f, 0.0f);
    }
}

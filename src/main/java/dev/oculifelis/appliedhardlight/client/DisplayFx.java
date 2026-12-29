package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.DisplayEffect;

/**
 * Quiet accents for blocks that show items, plus the switch for the optional halo rings.
 * Shown items stay the focus: by default no rings or crystals float around them.
 */
public final class DisplayFx {
    private static final double TAU = Math.PI * 2.0;
    /** Twinkle offsets around a shown item, as fractions of the spread, with a phase each. */
    private static final double[] SPARKS = {
            0.85, 0.55, 0.45, 0.0,
            -0.75, -0.15, 0.60, 2.1,
            0.20, 0.85, -0.80, 4.2
    };

    private DisplayFx() {}

    /** True when the player turned the floating halo rings and the idle crystal back on. */
    public static boolean rings() {
        return AHConfig.SHOW_HALO_RINGS.get();
    }

    public static DisplayEffect effect() {
        return AHConfig.DISPLAY_EFFECT.get();
    }

    /** Colour for the optional rings: the theme tint itself, never washed toward white. */
    public static int ringColor(int rgb, float alpha) {
        return HardlightVfx.rgba(rgb, alpha * 0.7f);
    }

    /** Optional halo ring, half a pixel thick in the theme tint. */
    public static void ring(PoseStack.Pose p, VertexConsumer vc, double cx, double cy, double cz, double radius,
                            int segs, float gapFrac, float fill, double rotation, int rgb, float alpha) {
        HardlightVfx.haloRing(p, vc, cx, cy, cz, radius, HardlightVfx.PX * 0.5, HardlightVfx.PX * 0.5, segs, gapFrac,
                fill, rotation, ringColor(rgb, alpha), ringColor(rgb, alpha * 0.25f));
    }

    /**
     * Soft round pool of light lying flat at {@code y}, brightest in the middle and gone at the edge.
     * The glow render type draws both faces, so one layer is enough.
     */
    public static void glowPool(PoseStack.Pose p, VertexConsumer vc, double cx, double y, double cz,
                                double radius, int rgb, float alpha, double time) {
        float breath = 0.88f + 0.12f * (float) Math.sin(time * 0.05);
        int core = HardlightVfx.rgba(rgb, alpha * breath);
        int mid = HardlightVfx.rgba(rgb, alpha * 0.45f * breath);
        int edge = rgb & 0xFFFFFF;
        double rm = radius * 0.45;
        int sides = 24;
        for (int s = 0; s < sides; s++) {
            double a0 = TAU * s / sides, a1 = TAU * (s + 1) / sides;
            double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
            HardlightVfx.quad4(p, vc, cx, y, cz, cx, y, cz,
                    cx + c1 * rm, y, cz + s1 * rm, cx + c0 * rm, y, cz + s0 * rm, core, core, mid, mid);
            HardlightVfx.quad4(p, vc, cx + c0 * rm, y, cz + s0 * rm, cx + c1 * rm, y, cz + s1 * rm,
                    cx + c1 * radius, y, cz + s1 * radius, cx + c0 * radius, y, cz + s0 * radius, mid, mid, edge, edge);
        }
    }

    /** One small pixel twinkle: a plus of thin bars with a brighter centre. */
    public static void sparkle(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z,
                               double arm, int rgb, float alpha) {
        double t = HardlightVfx.PX * 0.25;
        int col = HardlightVfx.rgba(rgb, alpha * 0.8f);
        HardlightVfx.box(p, vc, x - arm, y - t, z - t, x + arm, y + t, z + t, col);
        HardlightVfx.box(p, vc, x - t, y - arm, z - t, x + t, y + arm, z + t, col);
        HardlightVfx.box(p, vc, x - t, y - t, z - arm, x + t, y + t, z + arm, col);
        double c = HardlightVfx.PX * 0.4;
        HardlightVfx.box(p, vc, x - c, y - c, z - c, x + c, y + c, z + c,
                HardlightVfx.rgba(HardlightVfx.whiten(rgb, 0.25f), alpha));
    }

    /** Three twinkles around an item centred at the given point, each fading in and out in turn. */
    public static void sparkles(PoseStack.Pose p, VertexConsumer vc, double cx, double cy, double cz,
                                double spread, int rgb, double time) {
        // One of the three with fewer particles, none with the fewest
        int shown = (int) (SPARKS.length / 4 * HardlightSparks.share());
        for (int i = 0; i < shown * 4; i += 4) {
            double w = Math.sin(time * 0.07 + SPARKS[i + 3]);
            if (w <= 0.15) continue;
            float tw = (float) ((w - 0.15) / 0.85);
            tw = tw * tw;
            double arm = HardlightVfx.PX * (0.6 + 1.1 * tw);
            sparkle(p, vc, cx + SPARKS[i] * spread, cy + SPARKS[i + 1] * spread, cz + SPARKS[i + 2] * spread,
                    arm, rgb, 0.25f + 0.7f * tw);
        }
    }
}

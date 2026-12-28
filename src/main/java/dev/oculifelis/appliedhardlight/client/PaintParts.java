package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The painted parts of a Holo Sign and a Holo-Pedestal, drawn just over the block model. Their textures are made from the
 * block's own ones, so any theme color and any resource pack works: dark plates and blue lamps take the paint, the light
 * metal around them stays.
 */
public final class PaintParts {
    /** Made textures by source and color. Render thread only. */
    private static final Map<String, Identifier> MADE = new HashMap<>();
    /** How far the painted faces lie over the model's own. The glow pool of the pedestal lies just over TOP. */
    private static final double SIDE = 0.004, TOP = 0.002;
    /** Foot, lower body, neck and top plate of the pedestal model: from x and z, from y, to x and z, to y. */
    private static final int[][] PEDESTAL = {{2, 0, 14, 2}, {3, 2, 13, 6}, {4, 6, 12, 9}, {3, 9, 13, 11}};

    private static Identifier texture(String source, HardlightTheme theme) {
        int glow = theme.glowColor() & 0xFFFFFF;
        return MADE.computeIfAbsent(source + "/" + Integer.toHexString(glow), name -> {
            Identifier id = AppliedHardlightMod.id("painted/" + name);
            Minecraft.getInstance().getTextureManager().registerProvider(id,
                    new Painted(AppliedHardlightMod.id("textures/block/" + source + ".png"), glow));
            return id;
        });
    }

    /** Makes one texture. The game asks again when resource packs reload. */
    private static final class Painted extends TextureProvider2d {
        private final Identifier from;
        private final int glow;

        Painted(Identifier from, int glow) {
            this.from = from;
            this.glow = glow;
        }

        @Override
        public TextureContents prepareState(ResourceManager resources, Identifier id) {
            try {
                TextureContents made = TextureContents.load(resources, from);
                NativeImage image = made.image();
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) image.setPixel(x, y, paint(image.getPixel(x, y), glow));
                }
                return made;
            } catch (IOException e) {
                AppliedHardlightMod.LOGGER.warn("Could not paint {}", from, e);
                return missingState();
            }
        }

        /** Clear, so the block keeps its own look. */
        @Override
        public TextureContents missingState() {
            return new TextureContents(new NativeImage(1, 1, true), null);
        }
    }

    /** One pixel in the paint, or clear where the block keeps its own look. */
    private static int paint(int argb, int glow) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        float light = 0.299f * r + 0.587f * g + 0.114f * b;
        int out;
        if ((argb >>> 24) == 0) return 0;
        if (b - r > 60) {
            out = light < 175 ? HardlightVfx.mix(0, glow, Math.min(1, light / 165)) : HardlightVfx.whiten(glow, (light - 175) / 100);
        } else if (light < 80) {
            out = HardlightVfx.mix(0, glow, Math.min(1, light / 52 * 0.46f));
        } else {
            return 0;
        }
        return 0xFF000000 | out;
    }

    private static void v(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z, double u, double v, int light, Direction d) {
        vc.addVertex(p, (float) x, (float) y, (float) z).setColor(-1).setUv((float) u, (float) v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(p, d.getStepX(), d.getStepY(), d.getStepZ());
    }

    /** The background of one sign, in the sign's own frame. */
    public static void sign(PoseStack pose, SubmitNodeCollector out, HardlightTheme t, double z, int light) {
        out.submitCustomGeometry(pose, RenderTypes.entityCutout(texture("holo_sign_screen", t)), (p, vc) -> {
            v(p, vc, -0.5, -0.5, z, 0, 1, light, Direction.SOUTH);
            v(p, vc, 0.5, -0.5, z, 1, 1, light, Direction.SOUTH);
            v(p, vc, 0.5, 0.5, z, 1, 0, light, Direction.SOUTH);
            v(p, vc, -0.5, 0.5, z, 0, 0, light, Direction.SOUTH);
        });
    }

    /** The body of a pedestal: its dark neck, its lamps and the pad on top. The pad is lit while the pedestal shows something. */
    public static void pedestal(PoseStack pose, SubmitNodeCollector out, HardlightTheme t, boolean lit, int light) {
        out.submitCustomGeometry(pose, RenderTypes.entityCutout(texture("holo_pedestal_side", t)), (p, vc) -> {
            for (int[] b : PEDESTAL) sides(p, vc, b[0], b[1], b[2], b[3], b[0], 16 - b[3], b[2], 16 - b[1], light);
        });
        out.submitCustomGeometry(pose, RenderTypes.entityCutout(texture("holo_pedestal_top", t)), (p, vc) -> {
            for (int[] b : PEDESTAL) if (b != PEDESTAL[2]) top(p, vc, b[0], b[2], b[3], light);
        });
        int pad = lit ? HardlightVfx.fullBright() : light;
        out.submitCustomGeometry(pose, RenderTypes.entityCutout(texture("hardlight_emitter_lens", t)), (p, vc) -> {
            sides(p, vc, 6, 11, 10, 12, 6, 9, 10, 10, pad);
            top(p, vc, 6, 10, 12, pad);
        });
    }

    private static void top(PoseStack.Pose p, VertexConsumer vc, int a, int b, int h, int light) {
        double y = h / 16.0 + TOP, x0 = a / 16.0, x1 = b / 16.0;
        v(p, vc, x0, y, x0, x0, x0, light, Direction.UP); v(p, vc, x0, y, x1, x0, x1, light, Direction.UP);
        v(p, vc, x1, y, x1, x1, x1, light, Direction.UP); v(p, vc, x1, y, x0, x1, x0, light, Direction.UP);
    }

    private static void sides(PoseStack.Pose p, VertexConsumer vc, int a, int y0, int b, int y1, int u0, int v0, int u1, int v1, int light) {
        double lo = a / 16.0, hi = b / 16.0, l = lo - SIDE, h = hi + SIDE, d = y0 / 16.0, t = y1 / 16.0;
        double ua = u0 / 16.0, ub = u1 / 16.0, va = v0 / 16.0, vb = v1 / 16.0;
        side(p, vc, lo, h, hi, h, d, t, ua, ub, va, vb, light, Direction.SOUTH);
        side(p, vc, hi, l, lo, l, d, t, ua, ub, va, vb, light, Direction.NORTH);
        side(p, vc, h, hi, h, lo, d, t, ua, ub, va, vb, light, Direction.EAST);
        side(p, vc, l, lo, l, hi, d, t, ua, ub, va, vb, light, Direction.WEST);
    }

    private static void side(PoseStack.Pose p, VertexConsumer vc, double x0, double z0, double x1, double z1, double d, double t,
                             double ua, double ub, double va, double vb, int light, Direction n) {
        v(p, vc, x0, d, z0, ua, vb, light, n); v(p, vc, x1, d, z1, ub, vb, light, n);
        v(p, vc, x1, t, z1, ub, va, light, n); v(p, vc, x0, t, z0, ua, va, light, n);
    }

    private PaintParts() {}
}

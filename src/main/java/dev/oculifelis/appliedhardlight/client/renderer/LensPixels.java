package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import dev.oculifelis.appliedhardlight.client.HardlightSparks;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;

/** The pulse of a Flux Conduit Lens: pixels of light fly off the four sides of its collar, white first and then in the pulse color. */
final class LensPixels {
    private static final int COUNT = 28;

    private LensPixels() {}

    /** Sizes are in pixels. The cable runs along y through the middle of the block. */
    static void draw(PoseStack.Pose p, VertexConsumer vc, FluxConduitLensBlockEntity.Pulse pulse, int core) {
        float share = HardlightSparks.share();
        if (share <= 0) return;
        int color = pulse.color() & 0xFFFFFF;
        for (int i = 0; i < COUNT; i++) {
            // Fewer pixels still leave all four sides
            if (share < 1 && ((i >> 2) + i & 1) == 1) continue;
            double t = (pulse.age() - (i * 5 % 7) * 0.45) / (FluxConduitLensBlockEntity.PULSE_TICKS - 3.0);
            if (t < 0 || t >= 1) continue;
            int side = i & 3;
            double go = 1 - (1 - t) * (1 - t), late = Math.max(0, t - 0.6);
            double along = ((i >> 2) - 3) * 1.3 + ((i * 7) % 5 - 2) * 0.25;
            double out = 4.6 + go * (6.5 + i * 11 % 6), spread = along * (1 + 0.8 * go), up = (i * 13 % 9 - 4) * 0.75 * go;
            double x = side == 0 ? out : side == 1 ? -out : spread, z = side == 2 ? out : side == 3 ? -out : spread;
            double half = (i % 3 == 0 ? 1.0 : 0.6) * (1 - late);
            int rgb = HardlightVfx.mix(core, color, (float) Math.max(0, Math.min(1, (t - 0.3) * 2.5)));
            HardlightVfx.cube(p, vc, (8 + x) / 16, (8 + up) / 16, (8 + z) / 16, half / 16, HardlightVfx.rgba(rgb, (float) (1 - late * 2.2)));
        }
    }
}

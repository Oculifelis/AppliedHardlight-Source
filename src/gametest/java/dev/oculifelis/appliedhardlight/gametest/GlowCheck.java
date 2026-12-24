package dev.oculifelis.appliedhardlight.gametest;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Checks how hardlight is lit, without a window. A pipeline with PER_FACE_LIGHTING darkens every quad seen from behind,
 * so beams come out grey. The GameTest server has no client classes, so this runs on its own as the glowCheck task,
 * part of every build.
 */
public final class GlowCheck {
    private static final List<String> FAILS = new ArrayList<>();

    private GlowCheck() {}

    public static void main(String[] args) {
        check("beams and panels", HardlightVfx.GLOW.pipeline());
        check("locked sign marker", HardlightVfx.MONITOR_LOCK.pipeline());
        lit("Improved Transparency depth pass", HardlightGlow.OIT_PIPELINES.depthBoundsPipeline());
        lit("Improved Transparency see-through pass", HardlightGlow.OIT_PIPELINES.transmittancePipeline());
        lit("Improved Transparency color pass", HardlightGlow.OIT_PIPELINES.accumulatePipeline());
        if (!FAILS.isEmpty()) throw new AssertionError(String.join("; ", FAILS));
        System.out.println("glowCheck passed");
    }

    private static void check(String what, RenderPipeline pipeline) {
        lit(what, pipeline);
        if (pipeline.isCull()) FAILS.add(what + ": back faces are culled");
        if (pipeline.getDepthStencilState() == null || pipeline.getDepthStencilState().writeDepth()) FAILS.add(what + ": writes depth");
    }

    private static void lit(String what, RenderPipeline pipeline) {
        Set<String> flags = pipeline.getShaderDefines().flags();
        if (flags.contains("PER_FACE_LIGHTING")) FAILS.add(what + ": lit per face, " + pipeline.getLocation());
        if (!flags.contains("NO_CARDINAL_LIGHTING")) FAILS.add(what + ": takes directional light, " + pipeline.getLocation());
        if (!flags.contains("EMISSIVE")) FAILS.add(what + ": not full bright, " + pipeline.getLocation());
    }
}

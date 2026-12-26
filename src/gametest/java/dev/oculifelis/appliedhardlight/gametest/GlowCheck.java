package dev.oculifelis.appliedhardlight.gametest;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * Checks how hardlight is lit, without a window. A pipeline with PER_FACE_LIGHTING darkens every quad seen from behind,
 * so beams come out grey. The GameTest server has no client classes, so this runs on its own as the glowCheck task,
 * part of every build.
 */
public final class GlowCheck {
    private static final List<String> FAILS = new ArrayList<>();

    private GlowCheck() {}

    public static void main(String[] args) throws ReflectiveOperationException {
        check("beams and panels", plainPipeline(HardlightVfx.GLOW));
        check("locked sign marker", plainPipeline(HardlightVfx.MONITOR_LOCK));
        for (OitStage stage : OitStage.values()) {
            Set<String> flags = HardlightGlow.pipeline(stage).getShaderDefines().flags();
            if (flags.contains("PER_FACE_LIGHTING")) FAILS.add("Improved Transparency " + stage + ": lit per face");
            if (!flags.contains("NO_CARDINAL_LIGHTING")) FAILS.add("Improved Transparency " + stage + ": takes directional light");
        }
        if (!HardlightGlow.pipeline(OitStage.ACCUMULATE).getShaderDefines().flags().contains("EMISSIVE")) {
            FAILS.add("Improved Transparency color pass: not full bright");
        }
        if (!FAILS.isEmpty()) throw new AssertionError(String.join("; ", FAILS));
        System.out.println("glowCheck passed");
    }

    /** The render type keeps the pipeline it draws with when Improved Transparency is off in a private field. */
    private static RenderPipeline plainPipeline(RenderType type) throws ReflectiveOperationException {
        Field field = RenderType.class.getDeclaredField("nonOitPipeline");
        field.setAccessible(true);
        return (RenderPipeline) field.get(type);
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

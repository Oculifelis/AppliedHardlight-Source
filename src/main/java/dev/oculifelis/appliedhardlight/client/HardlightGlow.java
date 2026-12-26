package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import java.lang.reflect.Method;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The see-through full-bright render type of every hardlight shape. The game's own emissive entity type lights the
 * two sides of a quad separately, which leaves every quad seen from behind at 40% brightness. This one skips
 * directional light, so both sides show the colour as given. Registered in {@link AHClientEvents}.
 */
public final class HardlightGlow {
    /** The game's emissive see-through entity variant without its per-side lighting. */
    public static final EntityRenderPipelineVariant VARIANT = new EntityRenderPipelineVariant(
            AppliedHardlightMod.MOD_ID + "_glow",
            new ColorTargetState(BlendFunction.TRANSLUCENT),
            new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false),
            EntityRenderPipelineVariant.Lighting.NONE,
            true,   // Improved Transparency
            true,   // overlay
            true,   // alpha cutout
            false,  // back face culling
            false,  // glint
            true,   // emissive
            false,  // texture matrix
            false,  // dissolve
            false); // additive

    public static final RenderPipeline PIPELINE = pipeline(null);

    private HardlightGlow() {}

    /** The plain pipeline for null, else the one for that improved transparency stage. */
    public static RenderPipeline pipeline(@Nullable OitStage stage) {
        return RenderPipelines.entity(new RenderPipelines.EntityParameters(VARIANT, stage));
    }

    public static RenderType type(Identifier texture) {
        return RenderType.create("appliedhardlight_glow", RenderSetup.builder(HardlightGlow::pipeline)
                .withTexture("Sampler0", texture)
                .useOverlay()
                .affectsCrumbling()
                .sortOnUpload()
                .createRenderSetup());
    }

    /**
     * Tells Iris to draw the mod's own pipelines with a shader pack's glowing entity program, the one it uses for the
     * game's emissive entities. Without this Iris falls back to the plain game shader. Uses Iris's public API by name, so Iris stays optional.
     */
    static void assignShaderPackPrograms() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            assign(api, iris, "assignPipeline", "EMISSIVE_ENTITIES");
            assign(api, iris, "assignPipelineShadow", "SHADOW_ENTITIES");
        } catch (ClassNotFoundException noIris) {
            // Nothing to tell.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            AppliedHardlightMod.LOGGER.warn("Could not register hardlight with Iris; beams may look flat with a shader pack", e);
        }
    }

    private static void assign(Class<?> api, Object iris, String name, String program) throws ReflectiveOperationException {
        for (Method method : api.getMethods()) {
            if (!method.getName().equals(name)) continue;
            Object value = method.getParameterTypes()[1].getField(program).get(null);
            method.invoke(iris, PIPELINE, value);
            method.invoke(iris, SoftBeam.CORE_PIPELINE, value);
            return;
        }
    }
}

package dev.oculifelis.appliedhardlight.client;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * The see-through full-bright render type of every hardlight shape. The game's own emissive entity type lights the
 * two sides of a quad separately, which leaves every quad seen from behind at 40% brightness. This one skips
 * directional light, so both sides show the colour as given. Registered in {@link AHClientEvents}.
 */
public final class HardlightGlow {
    public static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/hardlight_glow"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("NO_CARDINAL_LIGHTING")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();

    /** The same light for the Improved Transparency setting, which draws see-through things in three passes. */
    public static final OitPipelineSet OIT_PIPELINES = OitPipelineSet.builder(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "hardlight_glow"),
                    RenderPipeline.builder(RenderPipelines.OIT_ENTITY_SNIPPET)
                            .withShaderDefine("EMISSIVE")
                            .withShaderDefine("NO_CARDINAL_LIGHTING")
                            .withCull(false))
            .withAccumulateModifier(accumulate -> accumulate.withBindGroupLayout(BindGroupLayouts.SAMPLER1))
            .build();

    /**
     * Depth without color, only where the light is at least about half opaque. Water, ice and stained glass come later in
     * the frame, and without that depth they would cover beams and holograms in front of them. The alpha of these shapes
     * is in their vertices, which the shader's cutout does not look at, so its dissolve step does the cut.
     */
    public static final RenderPipeline DEPTH_PIPELINE = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/hardlight_glow_depth"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("NO_CARDINAL_LIGHTING")
            .withShaderDefine("DISSOLVE")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withBindGroupLayout(BindGroupLayouts.DISSOLVE_MASK_SAMPLER)
            .withColorTargetState(TileLight.NO_COLOR)
            .withCull(false)
            .withDepthStencilState(TileLight.PUSHED_BACK)
            .build();

    private static final RenderType DEPTH = RenderType.create("appliedhardlight_glow_depth", RenderSetup.builder(DEPTH_PIPELINE)
            .withTexture("Sampler0", Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "textures/effect/hardlight_white.png"))
            .withTexture("DissolveMaskSampler", Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "textures/effect/hardlight_half.png"))
            .useOverlay()
            .createRenderSetup());

    /**
     * The same light without see-through parts, for the white rails and sweep of a patterned bridge with Improved Transparency.
     * That setting mixes see-through things by distance, so the pattern would color the rails. Solid ones are drawn before it.
     */
    public static final RenderPipeline SOLID_PIPELINE = PIPELINE.toBuilder()
            .withLocation(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/hardlight_solid"))
            .withVertexShader(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "core/solid_rail"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
            .build();

    public static final RenderType SOLID = RenderType.create("appliedhardlight_solid", RenderSetup.builder(SOLID_PIPELINE)
            .withTexture("Sampler0", Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "textures/effect/hardlight_white.png"))
            .useOverlay()
            .createRenderSetup());

    private HardlightGlow() {}

    /** Sends glowing shapes twice: their color, then the depth of their bright parts. */
    public static void submit(SubmitNodeCollector collector, PoseStack pose, SubmitNodeCollector.CustomGeometryRenderer shapes) {
        submit(collector, 0, pose, shapes);
    }

    /** The same, with the color drawn after everything of a lower order. */
    public static void submit(SubmitNodeCollector collector, int order, PoseStack pose, SubmitNodeCollector.CustomGeometryRenderer shapes) {
        collector.order(order).submitCustomGeometry(pose, HardlightVfx.GLOW, shapes);
        if (TileLight.needsDepth()) collector.order(TileLight.DEPTH_ORDER).submitCustomGeometry(pose, DEPTH, shapes);
    }

    public static RenderType type(Identifier texture) {
        return RenderType.create("appliedhardlight_glow", RenderSetup.builder(PIPELINE)
                .setOitPipelines(OIT_PIPELINES)
                .withTexture("Sampler0", texture)
                .useOverlay()
                .affectsCrumbling()
                .sortOnUpload()
                .createRenderSetup());
    }

    /**
     * Tells Iris to draw the mod's own pipelines with a shader pack's glowing entity program, the one it uses for the
     * game's emissive entities, and the tiles with its see-through entity program. Without this Iris falls back to the plain game shader. Uses Iris's public API by name, so Iris stays optional.
     */
    static void assignShaderPackPrograms() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            assign(api, iris, "assignPipeline", "EMISSIVE_ENTITIES", PIPELINE, SOLID_PIPELINE, SoftBeam.CORE_PIPELINE);
            assign(api, iris, "assignPipeline", "ENTITIES_TRANSLUCENT", TileLight.FIELD_PIPELINE);
            assign(api, iris, "assignPipelineShadow", "SHADOW_ENTITIES", PIPELINE, SOLID_PIPELINE, SoftBeam.CORE_PIPELINE, TileLight.FIELD_PIPELINE);
        } catch (ClassNotFoundException noIris) {
            // Nothing to tell.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            AppliedHardlightMod.LOGGER.warn("Could not register hardlight with Iris; beams may look flat with a shader pack", e);
        }
    }

    private static final BooleanSupplier SHADER_PACK = shaderPackCheck();

    /** Whether Iris is drawing with a shader pack right now. */
    static boolean shaderPackOn() {
        return SHADER_PACK.getAsBoolean();
    }

    private static BooleanSupplier shaderPackCheck() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            Method inUse = api.getMethod("isShaderPackInUse");
            return () -> {
                try {
                    return (boolean) inUse.invoke(iris);
                } catch (ReflectiveOperationException e) {
                    return true;
                }
            };
        } catch (ReflectiveOperationException | RuntimeException | LinkageError noIris) {
            return () -> false;
        }
    }

    private static void assign(Class<?> api, Object iris, String name, String program,
                               RenderPipeline... pipelines) throws ReflectiveOperationException {
        for (Method method : api.getMethods()) {
            if (!method.getName().equals(name)) continue;
            Object value = method.getParameterTypes()[1].getField(program).get(null);
            for (RenderPipeline pipeline : pipelines) method.invoke(iris, pipeline, value);
            return;
        }
    }
}

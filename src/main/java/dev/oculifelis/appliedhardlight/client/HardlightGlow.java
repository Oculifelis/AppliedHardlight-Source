package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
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
            .withSampler("Sampler1")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
            .build();

    private static final Identifier WHITE = Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "textures/effect/hardlight_white.png");

    private static final BooleanSupplier SHADER_PACK = shaderPackCheck();

    private HardlightGlow() {}

    public static RenderType type(Identifier texture) {
        return RenderType.create("appliedhardlight_glow", RenderSetup.builder(PIPELINE)
                .withTexture("Sampler0", texture)
                .useOverlay()
                .affectsCrumbling()
                .sortOnUpload()
                .createRenderSetup());
    }

    /** Draws hardlight shapes: their color at {@code order}, then the depth of their bright parts, so water behind them does not cover them. */
    public static void submit(SubmitNodeCollector collector, int order, PoseStack pose, SubmitNodeCollector.CustomGeometryRenderer shapes) {
        collector.order(order).submitCustomGeometry(pose, HardlightVfx.GLOW, shapes);
        TileLight.depth(collector, pose, WHITE, shapes);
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

    /** Whether Iris is drawing with a shader pack. */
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

    private static void assign(Class<?> api, Object iris, String name, String program) throws ReflectiveOperationException {
        for (Method method : api.getMethods()) {
            if (!method.getName().equals(name)) continue;
            Object value = method.getParameterTypes()[1].getField(program).get(null);
            method.invoke(iris, PIPELINE, value);
            method.invoke(iris, SoftBeam.CORE_PIPELINE, value);
            method.invoke(iris, TileLight.FIELD_PIPELINE, value);
            return;
        }
    }
}

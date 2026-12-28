package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * The two passes of hardlight. Water, ice and stained glass are drawn after it, so the faint field between the lines
 * must not write depth, or whatever is behind it would be missing. The bright lines do write depth, so water behind
 * them does not cover them. Pipelines are registered in {@link AHClientEvents}.
 */
public final class TileLight {
    /** The depth of the lines goes last, after every other light of the frame, so it cuts nothing out of that light. */
    static final int DEPTH_ORDER = 3;

    /** The game's see-through entity pipeline, color only. */
    public static final RenderPipeline FIELD_PIPELINE = RenderPipelines.ENTITY_TRANSLUCENT.toBuilder()
            .withLocation(AppliedHardlightMod.id("pipeline/tile_field"))
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
            .build();

    /**
     * Depth only, for parts at least half opaque. Pushed back a hair, so light drawn later in the same plane does not
     * flicker. The blend function has no effect on the picture; it puts the pass with the see-through ones.
     */
    public static final RenderPipeline DEPTH_PIPELINE = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
            .withLocation(AppliedHardlightMod.id("pipeline/light_depth"))
            .withFragmentShader(AppliedHardlightMod.id("core/light_depth"))
            .withShaderDefine("NO_CARDINAL_LIGHTING")
            .withShaderDefine("NO_OVERLAY")
            .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), ColorTargetState.WRITE_NONE))
            .withCull(false)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true, 1.0f, 10.0f))
            .build();

    /** With improved transparency water has its own layer, and light drawn after it belongs there. Otherwise the main one. */
    private static final OutputTarget WATER_LAYER = new OutputTarget("appliedhardlight_water_layer",
            () -> Minecraft.getInstance().levelRenderer.getTranslucentTarget());

    private static final Function<Identifier, RenderType> FIELD = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_field", RenderSetup.builder(FIELD_PIPELINE)
                    .withTexture("Sampler0", texture)
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup()));

    private static final Function<Identifier, RenderType> LATE_FIELD = Util.memoize(texture ->
            RenderType.create("appliedhardlight_late_field", RenderSetup.builder(FIELD_PIPELINE)
                    .withTexture("Sampler0", texture)
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .setOutputTarget(WATER_LAYER)
                    .createRenderSetup()));

    private static final Function<Identifier, RenderType> LINE_DEPTH = Util.memoize(texture ->
            RenderType.create("appliedhardlight_light_depth", RenderSetup.builder(DEPTH_PIPELINE)
                    .withTexture("Sampler0", texture)
                    .createRenderSetup()));

    private static final Function<Identifier, RenderType> WATER_LINE_DEPTH = Util.memoize(texture ->
            RenderType.create("appliedhardlight_water_light_depth", RenderSetup.builder(DEPTH_PIPELINE)
                    .withTexture("Sampler0", texture)
                    .setOutputTarget(WATER_LAYER)
                    .createRenderSetup()));

    /** The whole tile, color only, for drawing after water. */
    public static RenderType lateField(Identifier texture) {
        return LATE_FIELD.apply(texture);
    }

    /** Draws tiles or panes: their color at {@code order}, then the depth of their lines. */
    public static void submit(SubmitNodeCollector collector, int order, PoseStack pose, Identifier texture,
                              SubmitNodeCollector.CustomGeometryRenderer faces) {
        submitField(collector, order, pose, texture, faces);
        depth(collector, pose, texture, faces);
    }

    /** Only the color of {@code faces}, with no depth. */
    public static void submitField(SubmitNodeCollector collector, int order, PoseStack pose, Identifier texture,
                                   SubmitNodeCollector.CustomGeometryRenderer faces) {
        collector.order(order).submitCustomGeometry(pose, FIELD.apply(texture), faces);
    }

    /**
     * Only the depth of the bright parts of {@code faces}. The water layer of improved transparency takes its depth from
     * the main one before any light is drawn, so it gets the lines too. Without them, water and ice behind a line would
     * cover it whenever more water or glass is in front of it.
     */
    static void depth(SubmitNodeCollector collector, PoseStack pose, Identifier texture, SubmitNodeCollector.CustomGeometryRenderer faces) {
        collector.order(DEPTH_ORDER).submitCustomGeometry(pose, LINE_DEPTH.apply(texture), faces);
        if (Minecraft.getInstance().levelRenderer.getTranslucentTarget() != null) {
            collector.order(DEPTH_ORDER).submitCustomGeometry(pose, WATER_LINE_DEPTH.apply(texture), faces);
        }
    }

    private TileLight() {}
}

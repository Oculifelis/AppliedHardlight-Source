package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * The two passes of a hardlight tile or pane. Water, ice and stained glass are drawn after them, so the faint field
 * between the lines must not write depth, or it would cut a hole in the water behind it. The bright lines do write
 * depth, so water behind the bridge does not cover them. Pipelines are registered in {@link AHClientEvents}.
 */
public final class TileLight {
    /** Color without depth. */
    public static final RenderPipeline FIELD_PIPELINE = RenderPipelines.ENTITY_TRANSLUCENT.toBuilder()
            .withLocation(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/tile_field"))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();

    /** Writes no color. The blend keeps the pass with the see-through ones, in the order it was sent. */
    static final ColorTargetState NO_COLOR = new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_NONE);

    /** Pushes the depth back a hair, so light drawn later in the same plane, like the trail of an item on a beam, does not flicker. */
    static final DepthStencilState PUSHED_BACK = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true, -1.0F, -10.0F);

    /** Depth without color, only where the texture is at least about half opaque. */
    public static final RenderPipeline LINE_DEPTH_PIPELINE = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/tile_line_depth"))
            .withShaderDefine("ALPHA_CUTOUT", 0.49F)
            .withShaderDefine("NO_CARDINAL_LIGHTING")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(NO_COLOR)
            .withCull(false)
            .withDepthStencilState(PUSHED_BACK)
            .build();

    /** Bridge and glow depth follows color. Pane lines have their own earlier pass. */
    static final int DEPTH_ORDER = 100;

    private static final Function<Identifier, RenderType> FIELD = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_field", RenderSetup.builder(FIELD_PIPELINE)
                    .setOitPipelines(RenderPipelines.OIT_ENTITY)
                    .withTexture("Sampler0", texture)
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup()));
    /**
     * The even fill with Improved Transparency. The game weighs every see-through layer by how much of it the layers in
     * front let through, so behind water almost nothing of the faint fill is left. This one stage gives a covered fill
     * more weight. Its other stages, and with them the depth test against solid blocks, are the game's own.
     */
    static final RenderPipeline EVEN_WEIGHT_PIPELINE = RenderPipelines.OIT_ENTITY.accumulatePipeline().toBuilder()
            .withLocation(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/oit_accumulate_tile_even"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "core/tile_even_fill"))
            .build();

    private static final Function<Identifier, RenderType> EVEN_FIELD = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_even_field", RenderSetup.builder(FIELD_PIPELINE)
                    .setOitPipelines(new OitPipelineSet(RenderPipelines.OIT_ENTITY.depthBoundsPipeline(),
                            RenderPipelines.OIT_ENTITY.transmittancePipeline(), EVEN_WEIGHT_PIPELINE))
                    .withTexture("Sampler0", texture)
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup()));

    private static final Function<Identifier, RenderType> LINE_DEPTH = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_line_depth", RenderSetup.builder(LINE_DEPTH_PIPELINE)
                    .withTexture("Sampler0", texture)
                    .useOverlay()
                    .createRenderSetup()));

    private TileLight() {}

    /** The Improved Transparency setting mixes light, water and glass by itself and needs no depth. */
    public static boolean needsDepth() {
        return !Minecraft.getInstance().gameRenderer.useImprovedTransparency();
    }

    /**
     * In normal graphics, protect bright pane pixels before a bridge behind them can paint over them.
     * The gaps stay translucent. Improved Transparency retains its own ordering and depth handling.
     */
    public static void submitPane(SubmitNodeCollector collector, PoseStack pose, Identifier texture,
                                  SubmitNodeCollector.CustomGeometryRenderer faces) {
        if (needsDepth()) {
            collector.order(-2).submitCustomGeometry(pose, FIELD.apply(texture), faces);
            collector.order(-1).submitCustomGeometry(pose, LINE_DEPTH.apply(texture), faces);
        } else {
            submit(collector, pose, texture, faces);
        }
    }

    /** Sends the faces twice: their color, then the depth of their bright lines. */
    public static void submit(SubmitNodeCollector collector, PoseStack pose, Identifier texture,
                              SubmitNodeCollector.CustomGeometryRenderer faces) {
        collector.submitCustomGeometry(pose, FIELD.apply(texture), faces);
        if (needsDepth()) collector.order(DEPTH_ORDER).submitCustomGeometry(pose, LINE_DEPTH.apply(texture), faces);
    }

    /** Faces drawn in a given vertex color. */
    public interface Tinted {
        void draw(PoseStack.Pose pose, VertexConsumer vertices, int color);
    }

    /**
     * Vertex color of each of the two draws of {@link #submitEven}. The fill's alpha is about 0.3, and two layers at this
     * share of it add up to one full layer.
     */
    private static final int HALF = 0x8BFFFFFF;

    /** Vertex color of {@link #WEAKEN}. Its alpha is what the fill leaves of the picture behind it, seen through water or glass. */
    private static final int KEEP = 0xB3FFFFFF;

    /*
     * The passes that show an even fill behind water, ice and stained glass. Depth alone cannot tell whether glass or a
     * wall hides the fill, so they keep a mark in the picture's alpha, which nothing on screen uses: 1 is hidden by
     * something solid, 0 is in sight. Water and glass drawn later raise the 0 but never quite to 1.
     */
    private static final RenderPipeline CLEAR = mark("clear", BlendFactor.ONE, BlendFactor.ZERO, CompareOp.ALWAYS_PASS);
    private static final RenderPipeline IN_SIGHT = mark("in_sight", BlendFactor.ZERO, BlendFactor.ZERO, CompareOp.GREATER_THAN_OR_EQUAL);
    private static final RenderPipeline LENS = mark("lens", BlendFactor.ONE, BlendFactor.ZERO, CompareOp.GREATER_THAN_OR_EQUAL);
    /** Squares the mark, which brings it back toward 0 behind water and glass and leaves 1 alone. */
    private static final RenderPipeline SHARPEN = mark("sharpen", BlendFactor.ZERO, BlendFactor.DST_ALPHA, CompareOp.LESS_THAN);
    private static final RenderPipeline WEAKEN = mark("weaken", BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, CompareOp.LESS_THAN);
    /** The fill in its own color, as strong as the mark allows, only where water or glass is in front of it. */
    private static final RenderPipeline BEHIND = pass("behind", new ColorTargetState(
            Optional.of(new BlendFunction(BlendFactor.ONE_MINUS_DST_ALPHA, BlendFactor.DST_ALPHA)), GpuFormat.RGBA8_UNORM,
            ColorTargetState.WRITE_COLOR), CompareOp.LESS_THAN);

    static final List<RenderPipeline> EVEN_PIPELINES = List.of(CLEAR, IN_SIGHT, LENS, SHARPEN, WEAKEN, BEHIND);

    private static final Identifier BLANK = Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "textures/effect/hardlight_white.png");
    private static final RenderType CLEAR_TYPE = type("clear", CLEAR, BLANK);
    private static final RenderType IN_SIGHT_TYPE = type("in_sight", IN_SIGHT, BLANK);
    private static final RenderType LENS_TYPE = type("lens", LENS, BLANK);
    private static final RenderType SHARPEN_TYPE = type("sharpen", SHARPEN, BLANK);
    private static final RenderType WEAKEN_TYPE = type("weaken", WEAKEN, BLANK);
    private static final Function<Identifier, RenderType> BEHIND_TYPE = Util.memoize(texture -> type("behind", BEHIND, texture));

    private static RenderPipeline mark(String name, BlendFactor source, BlendFactor old, CompareOp depth) {
        return pass(name, new ColorTargetState(Optional.of(new BlendFunction(source, old)), GpuFormat.RGBA8_UNORM,
                ColorTargetState.WRITE_ALPHA), depth);
    }

    private static RenderPipeline pass(String name, ColorTargetState target, CompareOp depth) {
        return RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/tile_even_" + name))
                .withShaderDefine("ALPHA_CUTOUT", 0.1F)
                .withShaderDefine("NO_CARDINAL_LIGHTING")
                .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
                .withColorTargetState(target)
                .withCull(false)
                .withDepthStencilState(new DepthStencilState(depth, false))
                .build();
    }

    private static RenderType type(String name, RenderPipeline pipeline, Identifier texture) {
        return RenderType.create("appliedhardlight_tile_even_" + name, RenderSetup.builder(pipeline)
                .withTexture("Sampler0", texture)
                .useOverlay()
                .createRenderSetup());
    }

    /**
     * Sends the even fill of a painted Classic bridge. It is too faint to write depth, so water behind it would wash the
     * color out. It is drawn twice: before water, ice and stained glass, and again after them. Where they are in front
     * of the fill, the marked passes add its color back.
     */
    public static void submitEven(SubmitNodeCollector collector, PoseStack pose, Identifier texture,
                                  @Nullable Direction projectorFace, Tinted faces) {
        if (!needsDepth() || !(collector.order(0) instanceof SubmitNodeCollection)) {
            Function<Identifier, RenderType> field = HardlightGlow.shaderPackOn() ? FIELD : EVEN_FIELD;
            collector.submitCustomGeometry(pose, field.apply(texture), (p, vc) -> faces.draw(p, vc, BridgeTiles.WHITE));
            return;
        }
        SubmitNodeCollector.CustomGeometryRenderer half = (p, vc) -> faces.draw(p, vc, HALF);
        collector.submitCustomGeometry(pose, FIELD.apply(texture), half);
        late(collector, 0, pose, FIELD.apply(texture), half);
        if (HardlightGlow.shaderPackOn()) return; // a shader pack keeps its own data in the alpha

        SubmitNodeCollector.CustomGeometryRenderer full = (p, vc) -> faces.draw(p, vc, BridgeTiles.WHITE);
        // after the depth of every line, so lines in front of a fill count as solid
        collector.order(DEPTH_ORDER + 1).submitCustomGeometry(pose, CLEAR_TYPE, full);
        collector.order(DEPTH_ORDER + 2).submitCustomGeometry(pose, IN_SIGHT_TYPE, full);
        // The first tile projects across the recessed lens. Keep the ordinary tint there, but exclude
        // the visible face from the extra color behind water. Leftover tiles have no projector.
        if (projectorFace != null) {
            collector.order(DEPTH_ORDER + 3).submitCustomGeometry(pose, LENS_TYPE, (p, vc) -> {
                float[] c = BridgeTiles.corners(projectorFace, 0, 0, 0, 1, 1, 1);
                HardlightVfx.quad(p, vc, c[0], c[1], c[2], c[3], c[4], c[5],
                        c[6], c[7], c[8], c[9], c[10], c[11], 0xFFFFFFFF);
            });
        }
        // Multiple water surfaces near the bank can leave the mark near 1. Eight squarings bring
        // 0.99 down to 0.08, while walls and the lens stay at exactly 1.
        int order = DEPTH_ORDER;
        for (int i = 0; i < 8; i++) late(collector, ++order, pose, SHARPEN_TYPE, full);
        late(collector, ++order, pose, WEAKEN_TYPE, (p, vc) -> faces.draw(p, vc, KEEP));
        late(collector, ++order, pose, BEHIND_TYPE.apply(texture), full);
        late(collector, ++order, pose, CLEAR_TYPE, full);
    }

    /** Draws after water, ice and stained glass. */
    private static void late(SubmitNodeCollector collector, int order, PoseStack pose, RenderType type,
                             SubmitNodeCollector.CustomGeometryRenderer faces) {
        if (collector.order(order) instanceof SubmitNodeCollection nodes) {
            nodes.afterTerrain.submit(new CustomFeatureRenderer.Submit(pose.last().copy(), type, faces));
        }
    }
}

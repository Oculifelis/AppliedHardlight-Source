package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.IntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * The two passes of a hardlight tile or pane. Water, ice and stained glass are drawn after them, so the faint field
 * between the lines must not write depth, or whatever is behind it would be missing. The bright lines do write depth,
 * so water behind the bridge does not cover them. Improved Transparency blends everything by distance on its own and
 * needs only the first pass. Pipelines are registered in {@link AHClientEvents}.
 */
public final class TileLight {
    /** Texture alpha that counts as a line. */
    static final float LINE_ALPHA = 0.49f;
    /** Vertex color of each half of an even fill. The fill's alpha is about 0.3, and two layers at this share of it add up to one full layer. */
    private static final int HALF = 0x8BFFFFFF;
    /** Bridge and glow depth follows color. Pane lines have their own earlier pass. */
    private static final int DEPTH_ORDER = 100;
    /** Depth test and write, a hair behind the light itself. Light lying in the same plane then stays whole. */
    private static final DepthStencilState PUSHED_BACK = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true, -1.0f, -10.0f);

    /** The game's see-through entity variant without its alpha cutout, so the line pass can set its own. */
    private static final EntityRenderPipelineVariant LINES = new EntityRenderPipelineVariant(
            AppliedHardlightMod.MOD_ID + "_tile_lines",
            new ColorTargetState(BlendFunction.TRANSLUCENT),
            PUSHED_BACK,
            EntityRenderPipelineVariant.Lighting.PER_FACE,
            false,  // Improved Transparency
            true,   // overlay
            false,  // alpha cutout
            false,  // back face culling
            false,  // glint
            false,  // emissive
            false,  // texture matrix
            false,  // dissolve
            false); // additive

    public static final RenderPipeline FIELD_PIPELINE = translucent(null).toBuilder()
            .withLocation(net.minecraft.resources.Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/tile_field"))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();

    /** Writes no color. It keeps a blend function because the game sorts passes without one in with solid blocks. */
    public static final RenderPipeline LINE_DEPTH_PIPELINE = RenderPipelines.entity(new RenderPipelines.EntityParameters(LINES, null)).toBuilder()
            .withLocation(net.minecraft.resources.Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/tile_line_depth"))
            .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), ColorTargetState.WRITE_NONE))
            .withShaderDefine("ALPHA_CUTOUT", LINE_ALPHA)
            .build();

    private static final Function<Identifier, RenderType> FIELD = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_field", RenderSetup.builder(stage -> stage == null ? FIELD_PIPELINE : translucent(stage))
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
    static final RenderPipeline EVEN_WEIGHT_PIPELINE = translucent(OitStage.ACCUMULATE).toBuilder()
            .withLocation(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/oit_accumulate_tile_even"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "core/tile_even_fill"))
            .build();

    private static final Function<Identifier, RenderType> EVEN_FIELD = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_even_field", RenderSetup.builder(TileLight::evenField)
                    .withTexture("Sampler0", texture)
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup()));

    private static final Function<Identifier, RenderType> LINE_DEPTH = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_line_depth", RenderSetup.nonOitBuilder(LINE_DEPTH_PIPELINE)
                    .withTexture("Sampler0", texture)
                    .useLightmap()
                    .useOverlay()
                    .createRenderSetup()));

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
            Optional.of(new BlendFunction(BlendFactor.ONE_MINUS_DST_ALPHA, BlendFactor.DST_ALPHA)), ColorTargetState.WRITE_COLOR), CompareOp.LESS_THAN);

    static final List<RenderPipeline> EVEN_PIPELINES = List.of(CLEAR, IN_SIGHT, LENS, SHARPEN, WEAKEN, BEHIND);

    private static final Identifier BLANK = Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "textures/effect/hardlight_white.png");
    private static final RenderType CLEAR_TYPE = type("clear", CLEAR, BLANK);
    private static final RenderType IN_SIGHT_TYPE = type("in_sight", IN_SIGHT, BLANK);
    private static final RenderType LENS_TYPE = type("lens", LENS, BLANK);
    private static final RenderType SHARPEN_TYPE = type("sharpen", SHARPEN, BLANK);
    private static final RenderType WEAKEN_TYPE = type("weaken", WEAKEN, BLANK);
    private static final Function<Identifier, RenderType> BEHIND_TYPE = Util.memoize(texture -> type("behind", BEHIND, texture));

    private static RenderPipeline mark(String name, BlendFactor source, BlendFactor old, CompareOp depth) {
        return pass(name, new ColorTargetState(Optional.of(new BlendFunction(source, old)), ColorTargetState.WRITE_ALPHA), depth);
    }

    private static RenderPipeline pass(String name, ColorTargetState target, CompareOp depth) {
        return HardlightGlow.pipeline(null).toBuilder()
                .withLocation(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/tile_even_" + name))
                .withColorTargetState(target)
                .withDepthStencilState(new DepthStencilState(depth, false))
                .build();
    }

    private static RenderType type(String name, RenderPipeline pipeline, Identifier texture) {
        return RenderType.create("appliedhardlight_tile_even_" + name, RenderSetup.nonOitBuilder(pipeline)
                .withTexture("Sampler0", texture)
                .useOverlay()
                .createRenderSetup());
    }

    /**
     * In normal graphics, protect bright pane pixels before a bridge behind them can paint over them.
     * The gaps stay translucent. Improved Transparency retains its own ordering and depth handling.
     */
    public static void submitPane(SubmitNodeCollector collector, PoseStack pose, Identifier texture,
                                  SubmitNodeCollector.CustomGeometryRenderer faces) {
        if (!sortsByDistance(collector)) {
            collector.order(-2).submitCustomGeometry(pose, FIELD.apply(texture), faces);
            collector.order(-1).submitCustomGeometry(pose, LINE_DEPTH.apply(texture), faces);
        } else {
            submit(collector, pose, texture, faces);
        }
    }

    /** Submits the faces once for color and, where the game needs it, once more for the depth of the lines. */
    public static void submit(SubmitNodeCollector collector, PoseStack pose, Identifier texture, SubmitNodeCollector.CustomGeometryRenderer faces) {
        collector.submitCustomGeometry(pose, FIELD.apply(texture), faces);
        submitDepth(collector, pose, texture, faces);
    }

    /** Submits only the depth of the faces, cut at the texture's lines. Improved Transparency has no use for it. */
    static void submitDepth(SubmitNodeCollector collector, PoseStack pose, Identifier texture, SubmitNodeCollector.CustomGeometryRenderer faces) {
        if (!sortsByDistance(collector)) {
            collector.order(DEPTH_ORDER).submitCustomGeometry(pose, LINE_DEPTH.apply(texture), faces);
        }
    }

    /**
     * Submits an even fill without lines. It is too faint to write depth, so water behind it would wash its color out.
     * Half of it is drawn before water, ice and stained glass and half after. Where they are in front of the fill, the
     * marked passes add its color back. Improved Transparency sorts by distance and needs one full draw.
     */
    public static void submitEven(SubmitNodeCollector collector, PoseStack pose, Identifier texture,
                                  @Nullable Direction projectorFace, IntFunction<SubmitNodeCollector.CustomGeometryRenderer> faces) {
        SubmitNodeCollector.CustomGeometryRenderer full = faces.apply(-1);
        if (sortsByDistance(collector) || !(collector.order(0) instanceof SubmitNodeCollection)) {
            Function<Identifier, RenderType> field = HardlightGlow.shaderPackOn() ? FIELD : EVEN_FIELD;
            collector.submitCustomGeometry(pose, field.apply(texture), full);
            return;
        }
        SubmitNodeCollector.CustomGeometryRenderer half = faces.apply(HALF);
        collector.submitCustomGeometry(pose, FIELD.apply(texture), half);
        late(collector, 0, pose, FIELD.apply(texture), half);
        if (HardlightGlow.shaderPackOn()) return; // a shader pack keeps its own data in the alpha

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
        late(collector, ++order, pose, WEAKEN_TYPE, faces.apply(KEEP));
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

    /** With Improved Transparency a collector keeps everything see-through in one phase. */
    public static boolean sortsByDistance(SubmitNodeCollector collector) {
        if (collector.order(0) instanceof SubmitNodeCollection level) return level.afterTerrain == level.translucentCustomGeometry;
        return Minecraft.getInstance().gameRenderer.useImprovedTransparency();
    }

    private static RenderPipeline evenField(@Nullable OitStage stage) {
        if (stage == null) return FIELD_PIPELINE;
        return stage == OitStage.ACCUMULATE ? EVEN_WEIGHT_PIPELINE : translucent(stage);
    }

    private static RenderPipeline translucent(@Nullable OitStage stage) {
        return RenderPipelines.entity(new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.TRANSLUCENT, stage));
    }

    private TileLight() {}
}

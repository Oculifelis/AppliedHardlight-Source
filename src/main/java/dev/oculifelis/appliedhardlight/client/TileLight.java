package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.client.renderer.rendertype.OutputTarget;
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
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)) // toBuilder() drops the blending
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();

    /** Writes no color. The blend keeps the pass with the see-through ones, in the order it was sent. */
    static final ColorTargetState NO_COLOR = new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 0);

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

    /** Where translucent terrain is drawn: its own target with improved transparency on, the main one otherwise. */
    static final OutputTarget WITH_WATER = new OutputTarget("appliedhardlight_translucent",
            () -> Minecraft.getInstance().levelRenderer.translucentTarget());

    /**
     * Only for the late color pass. Water and glass have already written their depth, so testing against
     * that attachment would reject the submerged part of the floor. Blend into their color but test against
     * the main depth (walls, rims and bright lines). In normal graphics both views come from the main target.
     * Borrow the views at draw time: the frame graph owns both attachments and can replace them on resize.
     */
    private static final RenderTarget FLOOR_VIEW = new RenderTarget("Hardlight floor", true, GpuFormat.RGBA8_UNORM) {
        @Override
        public GpuTextureView getColorTextureView() {
            return WITH_WATER.getRenderTarget().getColorTextureView();
        }

        @Override
        public GpuTextureView getDepthTextureView() {
            return OutputTarget.MAIN_TARGET.getRenderTarget().getDepthTextureView();
        }
    };
    private static final OutputTarget LATE_FLOOR = new OutputTarget("appliedhardlight_late_floor", () -> FLOOR_VIEW);

    private static final Function<Identifier, RenderType> FIELD = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_field", field(texture).createRenderSetup()));
    private static final Function<Identifier, RenderType> LATE_FIELD = Util.memoize(texture ->
            RenderType.create("appliedhardlight_late_tile_field", field(texture).setOutputTarget(LATE_FLOOR).createRenderSetup()));
    private static final Function<Identifier, RenderType> LINE_DEPTH = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_line_depth", lineDepth(texture).createRenderSetup()));
    private static final Function<Identifier, RenderType> WATER_LINE_DEPTH = Util.memoize(texture ->
            RenderType.create("appliedhardlight_water_tile_line_depth", lineDepth(texture).setOutputTarget(WITH_WATER).createRenderSetup()));

    private TileLight() {}

    private static RenderSetup.RenderSetupBuilder field(Identifier texture) {
        return RenderSetup.builder(FIELD_PIPELINE).withTexture("Sampler0", texture).useLightmap().useOverlay().sortOnUpload();
    }

    /** Whether improved transparency is on, so water, ice and stained glass are drawn to their own target. */
    public static boolean waterApart() {
        return Minecraft.getInstance().gameRenderer.gameRenderState().useShaderTransparency();
    }

    private static RenderSetup.RenderSetupBuilder lineDepth(Identifier texture) {
        return RenderSetup.builder(LINE_DEPTH_PIPELINE).withTexture("Sampler0", texture).useOverlay();
    }

    /**
     * In normal graphics, protect bright pane pixels before a bridge behind them can paint over them.
     * The gaps stay translucent. Improved Transparency retains its own ordering and depth handling.
     */
    public static void submitPane(SubmitNodeCollector collector, PoseStack pose, Identifier texture,
                                  SubmitNodeCollector.CustomGeometryRenderer faces) {
        if (!waterApart()) {
            collector.order(-2).submitCustomGeometry(pose, FIELD.apply(texture), faces);
            collector.order(-1).submitCustomGeometry(pose, LINE_DEPTH.apply(texture), faces);
        } else {
            submit(collector, pose, texture, faces);
        }
    }

    /**
     * Sends the faces twice: their color, then the depth of their bright lines. With improved transparency on, water has
     * its own depth, so the lines go there too. Otherwise water under the tiles would be drawn over them.
     */
    public static void submit(SubmitNodeCollector collector, PoseStack pose, Identifier texture,
                              SubmitNodeCollector.CustomGeometryRenderer faces) {
        collector.submitCustomGeometry(pose, FIELD.apply(texture), faces);
        collector.order(DEPTH_ORDER).submitCustomGeometry(pose, LINE_DEPTH.apply(texture), faces);
        keepOverWater(collector, pose, texture, faces);
    }

    /** With improved transparency on, stops water behind these faces from being drawn over them. Does nothing otherwise. */
    public static void keepOverWater(SubmitNodeCollector collector, PoseStack pose, Identifier texture,
                                     SubmitNodeCollector.CustomGeometryRenderer faces) {
        if (waterApart()) {
            collector.order(DEPTH_ORDER).submitCustomGeometry(pose, WATER_LINE_DEPTH.apply(texture), faces);
        }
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
    /** The same with Improved Transparency. The even fill then lies under the water already, so less is added on top. */
    private static final int KEEP_APART = 0xD4FFFFFF;

    /*
     * The passes that show an even fill behind water, ice and stained glass. Depth alone cannot tell whether glass or a
     * wall hides the fill, so they keep a mark in the picture's alpha, which nothing on screen uses: 1 is hidden by
     * something solid, 0 is in sight. Water and glass drawn later raise the 0 but never quite to 1.
     */
    private static final RenderPipeline CLEAR = mark("clear", BlendFactor.ONE, BlendFactor.ZERO, CompareOp.ALWAYS_PASS);
    private static final RenderPipeline IN_SIGHT = mark("in_sight", BlendFactor.ZERO, BlendFactor.ZERO, CompareOp.GREATER_THAN_OR_EQUAL);
    /** Takes the projector's own face out again. The fill of its bridge starts right behind the lens. */
    private static final RenderPipeline LENS = mark("lens", BlendFactor.ONE, BlendFactor.ZERO, CompareOp.GREATER_THAN_OR_EQUAL);
    /** Squares the mark, which brings it back toward 0 behind water and glass and leaves 1 alone. Each water surface on the way pushes it toward 1; eight times over, 0.99 falls to 0.08. */
    private static final RenderPipeline SHARPEN = mark("sharpen", BlendFactor.ZERO, BlendFactor.DST_ALPHA, CompareOp.LESS_THAN);
    private static final RenderPipeline WEAKEN = mark("weaken", BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, CompareOp.LESS_THAN);
    /** The fill in its own color, as strong as the mark allows, only where water or glass is in front of it. */
    private static final RenderPipeline BEHIND = pass("behind", new ColorTargetState(
            Optional.of(new BlendFunction(BlendFactor.ONE_MINUS_DST_ALPHA, BlendFactor.DST_ALPHA)), GpuFormat.RGBA8_UNORM,
            ColorTargetState.WRITE_COLOR), CompareOp.LESS_THAN);

    /*
     * With improved transparency on, water, ice and stained glass are in a layer of their own. The mark stays in the
     * main picture, where they never touch it, and the depth of their layer tells where they are in front of a fill.
     */
    private static final RenderPipeline WEAKEN_APART = apart("weaken_apart", new ColorTargetState(
            Optional.of(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA)), GpuFormat.RGBA8_UNORM,
            ColorTargetState.WRITE_ALPHA)).build();
    /** Same as {@link #BEHIND}, drawn into the layer of the water. */
    private static final RenderPipeline BEHIND_APART = apart("behind_apart", new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withShaderDefine("STRENGTH_FROM_MARK")
            .withBindGroupLayout(BindGroupLayout.builder().withSampler("Mark").build())
            .build();

    static final List<RenderPipeline> EVEN_PIPELINES = List.of(CLEAR, IN_SIGHT, LENS, SHARPEN, WEAKEN, BEHIND, WEAKEN_APART, BEHIND_APART);

    private static final Identifier BLANK = Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "textures/effect/hardlight_white.png");
    private static final RenderType CLEAR_TYPE = type("clear", CLEAR, BLANK);
    private static final RenderType IN_SIGHT_TYPE = type("in_sight", IN_SIGHT, BLANK);
    private static final RenderType LENS_TYPE = type("lens", LENS, BLANK);
    private static final RenderType SHARPEN_TYPE = type("sharpen", SHARPEN, BLANK);
    private static final RenderType WEAKEN_TYPE = type("weaken", WEAKEN, BLANK);
    private static final Function<Identifier, RenderType> BEHIND_TYPE = Util.memoize(texture -> type("behind", BEHIND, texture));

    private static final RenderType WEAKEN_APART_TYPE = RenderType.create("appliedhardlight_tile_even_weaken_apart",
            RenderSetup.builder(WEAKEN_APART)
                    .withTexture("Sampler0", BLANK)
                    .withTexture("WaterDepth", FrameTextures.WATER_DEPTH)
                    .createRenderSetup());
    private static final Function<Identifier, RenderType> BEHIND_APART_TYPE = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_even_behind_apart", RenderSetup.builder(BEHIND_APART)
                    .withTexture("Sampler0", texture)
                    .withTexture("WaterDepth", FrameTextures.WATER_DEPTH)
                    .withTexture("Mark", FrameTextures.MARK)
                    .setOutputTarget(LATE_FLOOR)
                    .createRenderSetup()));

    private static RenderPipeline.Builder apart(String name, ColorTargetState target) {
        return RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "pipeline/tile_even_" + name))
                .withFragmentShader(Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "core/covered_fill"))
                .withShaderDefine("NO_CARDINAL_LIGHTING")
                .withShaderDefine("NO_OVERLAY")
                .withBindGroupLayout(BindGroupLayout.builder().withSampler("WaterDepth").build())
                .withColorTargetState(target)
                .withCull(false)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
    }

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
     * of the fill, the marked passes add its color back. Leftover tiles have no projector and give no face.
     */
    public static void submitEven(SubmitNodeCollector collector, PoseStack pose, Identifier texture,
                                  @Nullable Direction projectorFace, Tinted faces) {
        if (!(collector.order(0) instanceof SubmitNodeCollection)) {
            collector.submitCustomGeometry(pose, FIELD.apply(texture), (p, vc) -> faces.draw(p, vc, BridgeTiles.WHITE));
            return;
        }
        SubmitNodeCollector.CustomGeometryRenderer half = (p, vc) -> faces.draw(p, vc, HALF);
        collector.submitCustomGeometry(pose, FIELD.apply(texture), half);
        late(collector, 0, pose, LATE_FIELD.apply(texture), half);
        if (HardlightGlow.shaderPackOn()) return; // a shader pack keeps its own data in the alpha

        SubmitNodeCollector.CustomGeometryRenderer full = (p, vc) -> faces.draw(p, vc, BridgeTiles.WHITE);
        // after the depth of every line, so lines in front of a fill count as solid
        collector.order(DEPTH_ORDER + 1).submitCustomGeometry(pose, CLEAR_TYPE, full);
        collector.order(DEPTH_ORDER + 2).submitCustomGeometry(pose, IN_SIGHT_TYPE, full);
        if (projectorFace != null) {
            collector.order(DEPTH_ORDER + 3).submitCustomGeometry(pose, LENS_TYPE, (p, vc) -> BridgeTiles.lens(p, vc, projectorFace));
        }
        int order = DEPTH_ORDER;
        SubmitNodeCollector.CustomGeometryRenderer keep = (p, vc) -> faces.draw(p, vc, KEEP);
        if (waterApart()) {
            FrameTextures.ready();
            late(collector, ++order, pose, WEAKEN_APART_TYPE, (p, vc) -> faces.draw(p, vc, KEEP_APART));
            late(collector, ++order, pose, BEHIND_APART_TYPE.apply(texture), full);
        } else {
            for (int i = 0; i < 8; i++) late(collector, ++order, pose, SHARPEN_TYPE, full);
            late(collector, ++order, pose, WEAKEN_TYPE, keep);
            late(collector, ++order, pose, BEHIND_TYPE.apply(texture), full);
        }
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

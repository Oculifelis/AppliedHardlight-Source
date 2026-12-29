package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Floors of painted bridges in the plain look, and of tiles left without a projector. They are one even tint with no
 * bright lines, so water behind them would wash the color out. They are drawn twice: before water, ice and stained
 * glass, and again after them. Where those are in front of a floor, the marked passes add its color back.
 */
public final class LateFloors {
    /** Whose floor it is. A projector can stand on the corner of a chunk section that has leftover tiles. */
    private record Key(BlockPos origin, boolean leftover) {}

    private record Floor(List<BridgeTiles.Tile> tiles, BridgeTiles.Skin skin, double loopTime) {}

    private static final Map<Key, Floor> FLOORS = new HashMap<>();

    /** Vertex color of each of the two draws. The floor's alpha is about 0.3, and two layers at this share of it add up to one full layer. */
    private static final int HALF = 0x8BFFFFFF;

    /** Vertex color of {@link #WEAKEN}. Its alpha is what the floor leaves of the picture behind it, seen through water or glass. */
    private static final int KEEP = 0xB3FFFFFF;
    /** The same with Improved Transparency. The even fill then lies under the water already, so less is added on top. */
    private static final int KEEP_APART = 0xD4FFFFFF;

    /*
     * The passes that show a floor behind water, ice and stained glass. Depth alone cannot tell whether glass or a wall
     * hides the floor, so they keep a mark in the picture's alpha, which nothing on screen uses: 1 is hidden by
     * something solid, 0 is in sight. Water and glass drawn later raise the 0 but never quite to 1.
     */
    private static final RenderPipeline CLEAR = mark("clear", SourceFactor.ONE, DestFactor.ZERO, CompareOp.ALWAYS_PASS);
    private static final RenderPipeline IN_SIGHT = mark("in_sight", SourceFactor.ZERO, DestFactor.ZERO, CompareOp.LESS_THAN_OR_EQUAL);
    /** Takes the projector's own face out again. The fill of its bridge starts right behind the lens. */
    private static final RenderPipeline LENS = mark("lens", SourceFactor.ONE, DestFactor.ZERO, CompareOp.LESS_THAN_OR_EQUAL);
    /** Squares the mark, which brings it back toward 0 behind water and glass and leaves 1 alone. Each water surface on the way pushes it toward 1; eight times over, 0.99 falls to 0.08. */
    private static final RenderPipeline SHARPEN = mark("sharpen", SourceFactor.ZERO, DestFactor.DST_ALPHA, CompareOp.GREATER_THAN);
    private static final RenderPipeline WEAKEN = mark("weaken", SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA, CompareOp.GREATER_THAN);
    /** The floor in its own color, as strong as the mark allows, only where water or glass is in front of it. */
    private static final RenderPipeline BEHIND = pass("behind", new ColorTargetState(
            Optional.of(new BlendFunction(SourceFactor.ONE_MINUS_DST_ALPHA, DestFactor.DST_ALPHA)), ColorTargetState.WRITE_COLOR),
            CompareOp.GREATER_THAN);

    /*
     * With improved transparency on, water, ice and stained glass are in a layer of their own. The mark stays in the
     * main picture, where they never touch it, and the depth of their layer tells where they are in front of a floor.
     */
    private static final RenderPipeline WEAKEN_APART = apart("weaken_apart", new ColorTargetState(
            Optional.of(new BlendFunction(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA)), ColorTargetState.WRITE_ALPHA))
            .build();
    /** Same as {@link #BEHIND}, drawn into the layer of the water. */
    private static final RenderPipeline BEHIND_APART = apart("behind_apart", new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withShaderDefine("STRENGTH_FROM_MARK")
            .withSampler("Mark")
            .build();

    static final List<RenderPipeline> PIPELINES = List.of(CLEAR, IN_SIGHT, LENS, SHARPEN, WEAKEN, BEHIND, WEAKEN_APART, BEHIND_APART);

    private static final Identifier BLANK = AppliedHardlightMod.id("textures/effect/hardlight_white.png");
    private static final RenderType CLEAR_TYPE = type("clear", CLEAR, BLANK);
    private static final RenderType IN_SIGHT_TYPE = type("in_sight", IN_SIGHT, BLANK);
    private static final RenderType LENS_TYPE = type("lens", LENS, BLANK);
    private static final RenderType SHARPEN_TYPE = type("sharpen", SHARPEN, BLANK);
    private static final RenderType WEAKEN_TYPE = type("weaken", WEAKEN, BLANK);
    private static final Function<Identifier, RenderType> BEHIND_TYPE = Util.memoize(texture -> type("behind", BEHIND, texture));


    private static final Identifier WATER_DEPTH = AppliedHardlightMod.id("water_depth");
    private static final Identifier MARK = AppliedHardlightMod.id("floor_mark");
    private static final RenderType WEAKEN_APART_TYPE = RenderType.create("appliedhardlight_tile_even_weaken_apart",
            RenderSetup.builder(WEAKEN_APART)
                    .withTexture("Sampler0", BLANK)
                    .withTexture("WaterDepth", WATER_DEPTH)
                    .createRenderSetup());
    private static final Function<Identifier, RenderType> BEHIND_APART_TYPE = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_even_behind_apart", RenderSetup.builder(BEHIND_APART)
                    .withTexture("Sampler0", texture)
                    .withTexture("WaterDepth", WATER_DEPTH)
                    .withTexture("Mark", MARK)
                    .setOutputTarget(TileLight.LATE_FLOOR)
                    .createRenderSetup()));

    /** A picture of the running frame under a texture name. The game owns it and can replace it on resize, so it is looked up at each draw. */
    private static final class FrameView extends AbstractTexture {
        private final Supplier<GpuTextureView> view;

        FrameView(Supplier<GpuTextureView> view) {
            this.view = view;
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        }

        @Override
        public GpuTextureView getTextureView() {
            return view.get();
        }
    }

    private static boolean viewsReady;

    private LateFloors() {}

    private static RenderPipeline mark(String name, SourceFactor source, DestFactor old, CompareOp depth) {
        return pass(name, new ColorTargetState(Optional.of(new BlendFunction(source, old)), ColorTargetState.WRITE_ALPHA), depth);
    }

    private static RenderPipeline pass(String name, ColorTargetState target, CompareOp depth) {
        return RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
                .withLocation(AppliedHardlightMod.id("pipeline/tile_even_" + name))
                .withShaderDefine("ALPHA_CUTOUT", 0.1F)
                .withShaderDefine("NO_CARDINAL_LIGHTING")
                .withSampler("Sampler1")
                .withColorTargetState(target)
                .withCull(false)
                .withDepthStencilState(new DepthStencilState(depth, false))
                .build();
    }

    private static RenderPipeline.Builder apart(String name, ColorTargetState target) {
        return RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
                .withLocation(AppliedHardlightMod.id("pipeline/tile_even_" + name))
                .withFragmentShader(AppliedHardlightMod.id("core/covered_fill"))
                .withShaderDefine("NO_CARDINAL_LIGHTING")
                .withShaderDefine("NO_OVERLAY")
                .withSampler("WaterDepth")
                .withColorTargetState(target)
                .withCull(false)
                .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false));
    }

    private static RenderType type(String name, RenderPipeline pipeline, Identifier texture) {
        return RenderType.create("appliedhardlight_tile_even_" + name, RenderSetup.builder(pipeline)
                .withTexture("Sampler0", texture)
                .useOverlay()
                .createRenderSetup());
    }

    /** A shader pack keeps its own data in the alpha. */
    private static boolean marks() {
        return !HardlightGlow.shaderPackOn();
    }

    private static void readyViews() {
        if (viewsReady) return;
        viewsReady = true;
        var textures = Minecraft.getInstance().getTextureManager();
        textures.register(WATER_DEPTH, new FrameView(() -> Minecraft.getInstance().levelRenderer.getTranslucentTarget().getDepthTextureView()));
        textures.register(MARK, new FrameView(() -> Minecraft.getInstance().getMainRenderTarget().getColorTextureView()));
    }

    /** Draws the first half of a floor and keeps the floor for {@link #render}. The lens is the front of its projector, or null for leftover tiles. A shader pack's shadow pass asks a second time, which changes nothing. */
    public static void submit(SubmitNodeCollector collector, PoseStack pose, BlockPos origin, @Nullable Direction lens,
                              List<BridgeTiles.Tile> tiles, BridgeTiles.Skin skin, double loopTime, double camX, double camY, double camZ) {
        if (tiles.isEmpty()) return;
        FLOORS.put(new Key(origin.immutable(), lens == null), new Floor(tiles, skin, loopTime));
        TileLight.submitField(collector, 0, pose, skin.floor(),
                (p, vc) -> BridgeTiles.drawFloors(p, vc, tiles, skin, loopTime, camX, camY, camZ, HALF));
        if (!marks()) return;
        SubmitNodeCollector.CustomGeometryRenderer full = (p, vc) -> BridgeTiles.drawFloors(p, vc, tiles, skin, loopTime, camX, camY, camZ);
        // after the depth of every line, so lines in front of a floor count as solid
        collector.order(TileLight.DEPTH_ORDER + 1).submitCustomGeometry(pose, CLEAR_TYPE, full);
        collector.order(TileLight.DEPTH_ORDER + 2).submitCustomGeometry(pose, IN_SIGHT_TYPE, full);
        if (lens != null) {
            collector.order(TileLight.DEPTH_ORDER + 3).submitCustomGeometry(pose, LENS_TYPE, (p, vc) -> BridgeTiles.lens(p, vc, lens));
        }
    }

    /** Everything drawn after water, ice and stained glass. */
    public static void render(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam) {
        if (FLOORS.isEmpty()) return;
        draw(pose, buf, cam, TileLight::lateField, HALF);
        if (marks()) {
            if (Minecraft.getInstance().levelRenderer.getTranslucentTarget() == null) {
                for (int i = 0; i < 8; i++) draw(pose, buf, cam, texture -> SHARPEN_TYPE, BridgeTiles.WHITE);
                draw(pose, buf, cam, texture -> WEAKEN_TYPE, KEEP);
                draw(pose, buf, cam, BEHIND_TYPE, BridgeTiles.WHITE);
            } else {
                readyViews();
                draw(pose, buf, cam, texture -> WEAKEN_APART_TYPE, KEEP_APART);
                draw(pose, buf, cam, BEHIND_APART_TYPE, BridgeTiles.WHITE);
            }
            draw(pose, buf, cam, texture -> CLEAR_TYPE, BridgeTiles.WHITE);
        }
        FLOORS.clear();
    }

    /** One pass over every floor of the frame. */
    private static void draw(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam, Function<Identifier, RenderType> types, int color) {
        RenderType last = null;
        for (var e : FLOORS.entrySet()) {
            BlockPos pos = e.getKey().origin();
            Floor f = e.getValue();
            last = types.apply(f.skin().floor());
            pose.pushPose();
            pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            // asking for another type sends the one before it
            BridgeTiles.drawFloors(pose.last(), buf.getBuffer(last), f.tiles(), f.skin(), f.loopTime(),
                    cam.x - pos.getX(), cam.y - pos.getY(), cam.z - pos.getZ(), color);
            pose.popPose();
        }
        if (last != null) buf.endBatch(last);
    }
}

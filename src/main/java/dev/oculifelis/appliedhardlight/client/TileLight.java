package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The two passes of a hardlight tile or pane. Water, ice and stained glass are drawn after them, so the faint field
 * between the lines must not write depth, or whatever is behind it would be missing. The bright lines do write depth,
 * so water behind the bridge does not cover them.
 */
public final class TileLight {
    /** Vertex color of the depth pass. The field's alpha times this one is under the shader's 0.1 cutoff, the lines' is over it. */
    public static final int LINE_CUTOFF = 0x34FFFFFF;

    /** Pushes the depth back a hair, so light drawn later in the same plane, like the trail of an item on a beam, does not flicker. */
    private static final RenderStateShard.LayeringStateShard PUSHED_BACK = new RenderStateShard.LayeringStateShard("appliedhardlight_pushed_back", () -> {
        RenderSystem.polygonOffset(1.0f, 10.0f);
        RenderSystem.enablePolygonOffset();
    }, () -> {
        RenderSystem.polygonOffset(0.0f, 0.0f);
        RenderSystem.disablePolygonOffset();
    });

    private static final Function<ResourceLocation, RenderType> FIELD = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_field", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setOverlayState(RenderStateShard.OVERLAY)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> LINE_DEPTH = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_line_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
                    RenderType.CompositeState.builder()
                            .setShaderState(RenderStateShard.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setCullState(RenderStateShard.NO_CULL)
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setOverlayState(RenderStateShard.OVERLAY)
                            .setLayeringState(PUSHED_BACK)
                            .setWriteMaskState(RenderStateShard.DEPTH_WRITE)
                            .createCompositeState(false)));

    /** The whole tile, color only. */
    public static RenderType field(ResourceLocation texture) {
        return FIELD.apply(texture);
    }

    /** Only the depth of the lines. Draw the same faces again with {@link #LINE_CUTOFF}. */
    public static RenderType lineDepth(ResourceLocation texture) {
        return LINE_DEPTH.apply(texture);
    }

    /*
     * The passes that show the even fill of a painted Classic bridge behind water, ice and stained glass. Depth alone
     * cannot tell whether glass or a wall hides the fill, so they keep a mark in the picture's alpha, which nothing on
     * screen uses: 1 is hidden by something solid, 0 is in sight. Water and glass drawn later raise the 0 but never quite
     * to 1. See {@link LateFloors} for the order.
     */
    private static final ResourceLocation BLANK = ResourceLocation.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "textures/effect/hardlight_white.png");
    static final RenderType CLEAR = even("clear", BLANK, SourceFactor.ONE, DestFactor.ZERO, GL11.GL_ALWAYS, true);
    static final RenderType IN_SIGHT = even("in_sight", BLANK, SourceFactor.ZERO, DestFactor.ZERO, GL11.GL_LEQUAL, true);
    /** Takes the projector's own face out again. The fill of its bridge starts right behind the lens. */
    static final RenderType LENS = even("lens", BLANK, SourceFactor.ONE, DestFactor.ZERO, GL11.GL_LEQUAL, true);
    /** Squares the mark, which brings it back toward 0 behind water and glass and leaves 1 alone. Each water surface on the way pushes it toward 1; eight times over, 0.99 falls to 0.08. */
    static final RenderType SHARPEN = even("sharpen", BLANK, SourceFactor.ZERO, DestFactor.DST_ALPHA, GL11.GL_GREATER, true);
    /** Raises the mark to the alpha of the vertex color. */
    static final RenderType WEAKEN = even("weaken", BLANK, SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA, GL11.GL_GREATER, true);
    private static final Function<ResourceLocation, RenderType> BEHIND = Util.memoize(texture ->
            even("behind", texture, SourceFactor.ONE_MINUS_DST_ALPHA, DestFactor.DST_ALPHA, GL11.GL_GREATER, false));

    /** The fill in its own color, as strong as the mark allows, only where water or glass is in front of it. */
    static RenderType behind(ResourceLocation texture) {
        return BEHIND.apply(texture);
    }

    /** One pass that changes only the alpha of the picture, or only its color. */
    private static RenderType even(String name, ResourceLocation texture, SourceFactor source, DestFactor old, int depth, boolean mark) {
        return RenderType.create("appliedhardlight_tile_even_" + name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
                RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(new RenderStateShard.TransparencyStateShard("appliedhardlight_even_" + name, () -> {
                            RenderSystem.enableBlend();
                            RenderSystem.blendFunc(source, old);
                        }, () -> {
                            RenderSystem.disableBlend();
                            RenderSystem.defaultBlendFunc();
                        }))
                        .setCullState(RenderStateShard.NO_CULL)
                        .setLightmapState(RenderStateShard.LIGHTMAP)
                        .setOverlayState(RenderStateShard.OVERLAY)
                        .setDepthTestState(new RenderStateShard.DepthTestStateShard("appliedhardlight_even_" + name, depth) {
                            @Override
                            public void setupRenderState() {
                                RenderSystem.enableDepthTest(); // vanilla leaves the last test in place for "always"
                                RenderSystem.depthFunc(depth);
                            }

                            @Override
                            public void clearRenderState() {
                                RenderSystem.disableDepthTest();
                                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                            }
                        })
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setLayeringState(new RenderStateShard.LayeringStateShard("appliedhardlight_even_" + name,
                                () -> RenderSystem.colorMask(!mark, !mark, !mark, mark),
                                () -> RenderSystem.colorMask(true, true, true, true)))
                        .createCompositeState(false));
    }

    /**
     * The even fill in Fabulous graphics. Water and glass have their own picture there, which is laid over everything
     * else at the end. The fill is drawn into that picture after them, tested against the depth of the solid world only.
     */
    private static final RenderStateShard.OutputStateShard OVER_WATER = new RenderStateShard.OutputStateShard("appliedhardlight_over_water", () -> {
        RenderTarget water = Minecraft.getInstance().levelRenderer.getTranslucentTarget();
        water.bindWrite(false);
        attachDepth(water, Minecraft.getInstance().getMainRenderTarget().getDepthTextureId());
    }, () -> {
        RenderTarget water = Minecraft.getInstance().levelRenderer.getTranslucentTarget();
        attachDepth(water, water.getDepthTextureId());
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    });

    private static void attachDepth(RenderTarget bound, int depthTexture) {
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,
                bound.isStencilEnabled() ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTexture, 0);
    }

    private static final Function<ResourceLocation, RenderType> FIELD_OVER_WATER = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_field_over_water", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setLightmapState(RenderStateShard.LIGHTMAP)
                            .setOverlayState(RenderStateShard.OVERLAY)
                            .setOutputState(OVER_WATER)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)));

    static RenderType fieldOverWater(ResourceLocation texture) {
        return FIELD_OVER_WATER.apply(texture);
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

    private TileLight() {}
}

package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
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
public final class TileLight extends RenderStateShard {
    /** Vertex color of the depth pass. The field's alpha times this one is under the shader's 0.1 cutoff, the lines' is over it. */
    public static final int LINE_CUTOFF = 0x34FFFFFF;

    /** Pushes the depth back a hair, so light drawn later in the same plane, like the trail of an item on a beam, does not flicker. */
    private static final LayeringStateShard PUSHED_BACK = new LayeringStateShard("appliedhardlight_pushed_back", () -> {
        RenderSystem.polygonOffset(1.0f, 10.0f);
        RenderSystem.enablePolygonOffset();
    }, () -> {
        RenderSystem.polygonOffset(0.0f, 0.0f);
        RenderSystem.disablePolygonOffset();
    });

    private static final Function<ResourceLocation, RenderType> FIELD = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_field", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> LINE_DEPTH = Util.memoize(texture ->
            RenderType.create("appliedhardlight_tile_line_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setLayeringState(PUSHED_BACK)
                            .setWriteMaskState(DEPTH_WRITE)
                            .createCompositeState(false)));

    /**
     * The even fill in Fabulous graphics. Water and glass have their own picture there, which is laid over everything
     * else at the end. The fill is drawn into that picture after them, tested against the depth of the solid world only.
     */
    private static final OutputStateShard OVER_WATER = new OutputStateShard("appliedhardlight_over_water", () -> {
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
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setOutputState(OVER_WATER)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)));

    static RenderType fieldOverWater(ResourceLocation texture) {
        return FIELD_OVER_WATER.apply(texture);
    }

    /** The whole tile, color only. */
    public static RenderType field(ResourceLocation texture) {
        return FIELD.apply(texture);
    }

    /** Only the depth of the lines. Draw the same faces again with {@link #LINE_CUTOFF}. */
    public static RenderType lineDepth(ResourceLocation texture) {
        return LINE_DEPTH.apply(texture);
    }

    /** Never made. The vanilla shards are only reachable from a subclass. */
    private TileLight() { super("", () -> {}, () -> {}); }
}

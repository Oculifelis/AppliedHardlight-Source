package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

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

    private TileLight() {}
}

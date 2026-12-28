package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

/** The see-through white light pass used around beams. */
public final class SoftBeam {
    /**
     * Additive pass for soft light: the vanilla energy swirl state, except it writes colour only, so
     * water, particles and other beams drawn later still show through it.
     */
    public static final RenderType ADD = RenderType.create("appliedhardlight_soft_beam_core",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENERGY_SWIRL_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(
                            AppliedHardlightMod.id("textures/effect/hardlight_white.png"), false, false))
                    .setTexturingState(new RenderStateShard.OffsetTexturingStateShard(0.0f, 0.0f))
                    .setTransparencyState(RenderStateShard.ADDITIVE_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));

    private SoftBeam() {}
}

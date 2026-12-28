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
    public static final RenderType ADD = Shards.additive();

    /** The vanilla shards are only reachable from a subclass. */
    private static final class Shards extends RenderStateShard {
        private Shards() { super("", () -> {}, () -> {}); }

        static RenderType additive() {
            return RenderType.create("appliedhardlight_soft_beam_core",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENERGY_SWIRL_SHADER)
                        .setTextureState(new TextureStateShard(
                                AppliedHardlightMod.id("textures/effect/hardlight_white.png"), false, false))
                        .setTexturingState(new OffsetTexturingStateShard(0.0f, 0.0f))
                        .setTransparencyState(ADDITIVE_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setLightmapState(LIGHTMAP)
                        .setOverlayState(OVERLAY)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
        }
    }

    private SoftBeam() {}
}

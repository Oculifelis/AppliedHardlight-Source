package dev.oculifelis.appliedhardlight.client;

import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;

/** The additive pass for the soft light around a {@link LightBeam}, drawn over the {@link HardlightVfx#GLOW} geometry. */
public final class SoftBeam {
    /**
     * The vanilla energy swirl pipeline, except it writes colour only, so water, particles and other beams
     * drawn later still show through the core. Registered in {@link AHClientEvents}.
     */
    public static final RenderPipeline CORE_PIPELINE = RenderPipelines.ENERGY_SWIRL.toBuilder()
            .withLocation(AppliedHardlightMod.id("pipeline/soft_beam_core"))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();

    /** Adds its color to what is behind it. */
    public static final RenderType ADD = RenderType.create("appliedhardlight_soft_beam_core",
            RenderSetup.builder(CORE_PIPELINE)
                    .setOitPipelines(RenderPipelines.OIT_ENERGY_SWIRL)
                    .withTexture("Sampler0", AppliedHardlightMod.id("textures/effect/hardlight_white.png"))
                    .setTextureTransform(new TextureTransform.OffsetTextureTransform(0.0f, 0.0f))
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup());

    private SoftBeam() {}
}

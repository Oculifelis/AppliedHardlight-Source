package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;

/** The see-through white light pass used around beams. */
public final class SoftBeam {
    /**
     * The vanilla energy swirl pipeline, except it writes colour only, so water, particles and other beams
     * drawn later still show through it. Registered in {@link AHClientEvents}.
     */
    public static final RenderPipeline CORE_PIPELINE = RenderPipelines.ENERGY_SWIRL.toBuilder()
            .withLocation(AppliedHardlightMod.id("pipeline/soft_beam_core"))
            .withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE)) // toBuilder() drops the blending
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();

    /** Additive pass for soft light. */
    public static final RenderType ADD = RenderType.create("appliedhardlight_soft_beam_core",
            RenderSetup.builder(CORE_PIPELINE)
                    .withTexture("Sampler0", AppliedHardlightMod.id("textures/effect/hardlight_white.png"))
                    .setTextureTransform(new TextureTransform.OffsetTextureTransform(0.0f, 0.0f))
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup());

    private SoftBeam() {}
}

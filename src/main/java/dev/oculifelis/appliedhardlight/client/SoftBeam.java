package dev.oculifelis.appliedhardlight.client;

import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import org.jspecify.annotations.Nullable;

/** The see-through white light pass used around beams. */
public final class SoftBeam {
    /**
     * Additive pass for soft light: the vanilla energy swirl pipeline, except it writes color only, so
     * water, particles and other beams drawn later still show through it. Registered in {@link AHClientEvents}.
     */
    public static final RenderPipeline CORE_PIPELINE = energySwirl(null).toBuilder()
            .withLocation(AppliedHardlightMod.id("pipeline/soft_beam_core"))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();

    /** Additive pass for the white core. */
    public static final RenderType ADD = RenderType.create("appliedhardlight_soft_beam_core",
            RenderSetup.builder(stage -> stage == null ? CORE_PIPELINE : energySwirl(stage))
                    .withTexture("Sampler0", AppliedHardlightMod.id("textures/effect/hardlight_white.png"))
                    .setTextureTransform(new TextureTransform.OffsetTextureTransform(0.0f, 0.0f))
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup());

    private SoftBeam() {}

    /** The vanilla energy swirl pipeline: the plain one for null, else the one for that improved transparency stage. */
    private static RenderPipeline energySwirl(@Nullable OitStage stage) {
        return RenderPipelines.entity(new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.ENERGY_SWIRL, stage));
    }
}

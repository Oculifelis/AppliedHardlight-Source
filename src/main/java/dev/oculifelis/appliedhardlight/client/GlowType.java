package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * The emissive translucent pass, drawn a second time for depth alone where it is at least half opaque. Water, ice and
 * stained glass come later in the frame, and without that depth they would cover beams and holograms in front of them.
 * Fainter light writes no depth, so whatever is behind it still shows.
 */
final class GlowType extends RenderType {
    /** Half opaque times this is the depth shader's 0.1 cutoff. */
    private static final float SOLID_CUTOFF = 0.204f;

    private final RenderType depth;

    private GlowType(RenderType color, RenderType depth) {
        super("appliedhardlight_glow", color.format(), color.mode(), color.bufferSize(), color.affectsCrumbling(), true,
                color::setupRenderState, color::clearRenderState);
        this.depth = depth;
    }

    static RenderType of(ResourceLocation texture) {
        return new GlowType(RenderType.entityTranslucentEmissive(texture, false), TileLight.lineDepth(texture));
    }

    @Override
    public void end(BufferBuilder builder, VertexSorting sorting) {
        // With nothing to draw, the shared vertex buffer still holds somebody else's mesh.
        boolean empty = !builder.building() || builder.isCurrentBatchEmpty();
        super.end(builder, sorting);
        if (empty) return;
        // The mesh is still in the format's shared vertex buffer.
        VertexBuffer uploaded = format().getImmediateDrawVertexBuffer();
        depth.setupRenderState();
        float[] tint = RenderSystem.getShaderColor().clone();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, SOLID_CUTOFF);
        uploaded.bind();
        uploaded.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
        RenderSystem.setShaderColor(tint[0], tint[1], tint[2], tint[3]);
        depth.clearRenderState();
    }
}

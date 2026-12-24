package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.FluxConduitLensBlock;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

public class FluxConduitLensBER implements BlockEntityRenderer<FluxConduitLensBlockEntity> {
    public FluxConduitLensBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(FluxConduitLensBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) return;
        HardlightTheme theme = be.getTheme();
        double time = (be.getLevel().getGameTime() % 24000L) + partialTick;
        float idleBreath = 0.30f + 0.12f * (float) Math.sin(time * 0.15);
        int core = HardlightVfx.whiten(theme.coreColor(), 0.3f);
        int glow = theme.glowColor();
        float pulse = be.getClientPulseStrength(partialTick);
        int c = be.getClientPulseColor() & 0xFFFFFF;
        Direction.Axis axis = be.getBlockState().hasProperty(FluxConduitLensBlock.AXIS)
                ? be.getBlockState().getValue(FluxConduitLensBlock.AXIS) : Direction.Axis.Y;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        switch (axis) {
            case Z -> pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
            case X -> pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-90));
            default -> { }
        }
        pose.translate(-0.5, -0.5, -0.5);
        renderHalos(pose.last(), buf.getBuffer(HardlightVfx.GLOW), time, idleBreath, glow, core, pulse, c);
        pose.popPose();
    }

    private static void renderHalos(PoseStack.Pose p, VertexConsumer vc, double time, float idleBreath, int glow, int core, float pulse, int c) {
        // Idle halos are optional; when on they sit clear of the collar, past the spindle tips, and follow the lens axis
        if (DisplayFx.rings()) {
            DisplayFx.ring(p, vc, 0.5, 0.80, 0.5, 0.30, 16, 0.25f, 1.0f, time * 0.01, glow, idleBreath + 0.3f);
            DisplayFx.ring(p, vc, 0.5, 0.20, 0.5, 0.30, 16, 0.25f, 1.0f, -time * 0.01, glow, idleBreath + 0.2f);
        }
        if (pulse <= 0.01f) return;
        double radius = HoloBounds.LENS_RING_START + (1.0 - pulse) * HoloBounds.LENS_RING_GROWTH;
        DisplayFx.ring(p, vc, 0.5, 0.5, 0.5, radius, 1, 0.0f, 1.0f, 0.0, c, pulse * 0.95f);
        DisplayFx.ring(p, vc, 0.5, 0.80, 0.5, radius * 0.6, 1, 0.0f, 1.0f, 0.0, core, pulse * 0.85f);
        DisplayFx.ring(p, vc, 0.5, 0.20, 0.5, radius * 0.6, 1, 0.0f, 1.0f, 0.0, core, pulse * 0.85f);
    }

    /** The pulse ring spreads past the block. */
    @Override
    public AABB getRenderBoundingBox(FluxConduitLensBlockEntity be) {
        return HoloBounds.lens(be.getBlockPos());
    }
}

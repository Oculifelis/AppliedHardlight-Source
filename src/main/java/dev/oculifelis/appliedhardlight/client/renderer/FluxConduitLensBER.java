package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.FluxConduitLensBlock;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;
import java.util.List;

public class FluxConduitLensBER implements BlockEntityRenderer<FluxConduitLensBlockEntity> {
    public FluxConduitLensBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(FluxConduitLensBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) return;
        List<FluxConduitLensBlockEntity.Pulse> pulses = be.getClientPulses(partialTick);
        if (pulses.isEmpty()) return;
        int core = HardlightVfx.whiten(be.getTheme().coreColor(), 0.3f);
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
        VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
        for (FluxConduitLensBlockEntity.Pulse pulse : pulses) LensPixels.draw(pose.last(), vc, pulse, core);
        pose.popPose();
    }

    /** The pulse flies past the block. */
    @Override
    public AABB getRenderBoundingBox(FluxConduitLensBlockEntity be) {
        return HoloBounds.lens(be.getBlockPos());
    }
}

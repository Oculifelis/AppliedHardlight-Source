package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

public class FluixMirrorBER implements BlockEntityRenderer<FluixMirrorBlockEntity> {
    public FluixMirrorBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(FluixMirrorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) return;
        HardlightTheme theme = be.getTheme();
        double time = (be.getLevel().getGameTime() % 24000L) + partialTick;
        boolean linked = be.getNextTargetPos() != null;

        pose.pushPose();
        pose.translate(0.5, HoloBounds.MIRROR_CRYSTAL_Y + Math.sin(time * 0.08) * HoloBounds.BOB, 0.5);
        if (linked) {
            pose.mulPose(Axis.YP.rotationDegrees(-be.getTargetYaw()));
            pose.mulPose(Axis.XP.rotationDegrees(be.getTargetPitch()));
        } else {
            pose.mulPose(Axis.YP.rotationDegrees((float) (time * 1.8 % 360.0)));
        }
        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
        HardlightVfx.octahedron(p, vc, 0, 0, 0, 0.13, HoloBounds.MIRROR_CRYSTAL_HALF,
                HardlightVfx.rgba(HardlightVfx.whiten(theme.glowColor(), 0.2f), linked ? 0.9f : 0.65f));
        if (DisplayFx.rings()) {
            DisplayFx.ring(p, vc, 0, 0, 0, linked ? HoloBounds.MIRROR_RING : 0.22, 6, 0.18f, 1.0f, 0.0, theme.coreColor(), linked ? 0.92f : 0.55f);
        }
        pose.popPose();
    }

    /** The crystal floats above the mirror. */
    @Override
    public AABB getRenderBoundingBox(FluixMirrorBlockEntity be) {
        return HoloBounds.mirror(be.getBlockPos());
    }
}

package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class FluixMirrorBER implements BlockEntityRenderer<FluixMirrorBlockEntity, FluixMirrorBER.State> {
    public static final class State extends BlockEntityRenderState {
        HardlightTheme theme = HardlightTheme.DEFAULT;
        float time;
        boolean linked;
        float yaw;
        float pitch;
    }

    public FluixMirrorBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FluixMirrorBlockEntity be, State s, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, breakProgress);
        s.theme = be.getTheme();
        s.time = be.getLevel() != null ? (be.getLevel().getGameTime() % 24000L) + partialTick : 0f;
        s.linked = be.getNextTargetPos() != null;
        s.yaw = be.getTargetYaw();
        s.pitch = be.getTargetPitch();
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        HardlightTheme theme = s.theme;
        boolean linked = s.linked;

        pose.pushPose();
        pose.translate(0.5, HoloBounds.MIRROR_CRYSTAL_Y + Math.sin(s.time * 0.08) * HoloBounds.BOB, 0.5);
        if (linked) {
            pose.mulPose(Axis.YP.rotationDegrees(-s.yaw));
            pose.mulPose(Axis.XP.rotationDegrees(s.pitch));
        } else {
            pose.mulPose(Axis.YP.rotationDegrees(s.time * 1.8f % 360.0f));
        }
        HardlightGlow.submit(collector, 0, pose, (p, vc) -> {
            HardlightVfx.octahedron(p, vc, 0, 0, 0, 0.13, HoloBounds.MIRROR_CRYSTAL_HALF,
                    HardlightVfx.rgba(HardlightVfx.whiten(theme.glowColor(), 0.2f), linked ? 0.9f : 0.65f));
            if (DisplayFx.rings()) {
                DisplayFx.ring(p, vc, 0, 0, 0, linked ? HoloBounds.MIRROR_RING : 0.22, 6, 0.18f, 1.0f, 0.0, theme.coreColor(), linked ? 0.92f : 0.55f);
            }
        });
        pose.popPose();
    }

    /** The crystal floats above the mirror. */
    @Override
    public AABB getRenderBoundingBox(FluixMirrorBlockEntity be) {
        return HoloBounds.mirror(be.getBlockPos());
    }
}

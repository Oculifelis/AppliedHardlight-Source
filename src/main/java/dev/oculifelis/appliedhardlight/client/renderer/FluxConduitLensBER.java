package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oculifelis.appliedhardlight.block.FluxConduitLensBlock;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import java.util.List;

public class FluxConduitLensBER implements BlockEntityRenderer<FluxConduitLensBlockEntity, FluxConduitLensBER.State> {
    public static final class State extends BlockEntityRenderState {
        HardlightTheme theme = HardlightTheme.DEFAULT;
        List<FluxConduitLensBlockEntity.Pulse> pulses = List.of();
        Direction.Axis axis = Direction.Axis.Y;
    }

    public FluxConduitLensBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FluxConduitLensBlockEntity be, State s, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, breakProgress);
        s.theme = be.getTheme();
        s.pulses = be.getClientPulses(partialTick);
        s.axis = be.getBlockState().hasProperty(FluxConduitLensBlock.AXIS)
                ? be.getBlockState().getValue(FluxConduitLensBlock.AXIS) : Direction.Axis.Y;
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        List<FluxConduitLensBlockEntity.Pulse> pulses = s.pulses;
        if (pulses.isEmpty()) return;
        int core = HardlightVfx.whiten(s.theme.coreColor(), 0.3f);
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        switch (s.axis) {
            case Z -> pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
            case X -> pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-90));
            default -> { }
        }
        pose.translate(-0.5, -0.5, -0.5);
        HardlightGlow.submit(collector, 0, pose, (p, vc) -> {
            for (FluxConduitLensBlockEntity.Pulse pulse : pulses) LensPixels.draw(p, vc, pulse, core);
        });
        pose.popPose();
    }

    /** The pulse flies past the block. */
    @Override
    public AABB getRenderBoundingBox(FluxConduitLensBlockEntity be) {
        return HoloBounds.lens(be.getBlockPos());
    }
}

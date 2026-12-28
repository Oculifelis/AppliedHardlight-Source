package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oculifelis.appliedhardlight.block.FluxConduitLensBlock;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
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
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class FluxConduitLensBER implements BlockEntityRenderer<FluxConduitLensBlockEntity, FluxConduitLensBER.State> {
    public static final class State extends BlockEntityRenderState {
        HardlightTheme theme = HardlightTheme.DEFAULT;
        float time;
        float pulse;
        int pulseColor;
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
        s.time = be.getLevel() != null ? (be.getLevel().getGameTime() % 24000L) + partialTick : 0f;
        s.pulse = be.getClientPulseStrength(partialTick);
        s.pulseColor = be.getClientPulseColor();
        s.axis = be.getBlockState().hasProperty(FluxConduitLensBlock.AXIS)
                ? be.getBlockState().getValue(FluxConduitLensBlock.AXIS) : Direction.Axis.Y;
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        HardlightTheme theme = s.theme;
        double time = s.time;
        float idleBreath = 0.30f + 0.12f * (float) Math.sin(time * 0.15);
        float pulse = s.pulse;
        int c = s.pulseColor & 0xFFFFFF;
        int core = HardlightVfx.whiten(theme.coreColor(), 0.3f);

        int glow = theme.glowColor();
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        switch (s.axis) {
            case Z -> pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
            case X -> pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-90));
            default -> { }
        }
        pose.translate(-0.5, -0.5, -0.5);
        HardlightGlow.submit(collector, 0, pose, (p, vc) -> {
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
        });
        pose.popPose();
    }

    /** The pulse ring spreads past the block. */
    @Override
    public AABB getRenderBoundingBox(FluxConduitLensBlockEntity be) {
        return HoloBounds.lens(be.getBlockPos());
    }
}

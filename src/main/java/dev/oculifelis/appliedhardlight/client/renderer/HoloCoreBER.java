package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightSparks;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.SoftBeam;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.DisplayEffect;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.CraftOverride;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

public class HoloCoreBER implements BlockEntityRenderer<HoloCoreBlockEntity> {
    private static final double[] PYLON_TIPS = {
            0.14, 0.64, 0.14,
            0.86, 0.64, 0.14,
            0.14, 0.64, 0.86,
            0.86, 0.64, 0.86
    };

    public HoloCoreBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(HoloCoreBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) return;
        long gameTime = be.getLevel().getGameTime();
        double time = (gameTime % 24000L) + partialTick;
        ItemStack active = be.getActiveOutput();
        ItemStack stasis = be.getStasisStack();
        ItemStack showcase = be.getShowcaseStack();

        boolean isPrinting = !active.isEmpty();
        boolean isShowcase = !isPrinting && stasis.isEmpty() && !showcase.isEmpty();
        ItemStack shown = isPrinting ? active : (!stasis.isEmpty() ? stasis : showcase);
        PoseStack.Pose p = pose.last();
        if (shown.isEmpty()) {
            HardlightTheme theme = be.getTheme();
            VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
            double bob = 0.94 + Math.sin(time * 0.07) * 0.04;
            if (DisplayFx.rings()) {
                HardlightVfx.projectionCone(p, vc, 0.5, 0.48, bob + 0.22, 0.5, 0.28, 0.36, theme.glowColor(), 0.22f, time);
                HardlightVfx.octahedron(p, vc, 0.5, bob, 0.5, 0.12, 0.18, HardlightVfx.rgba(theme.coreColor(), 0.7f));
                DisplayFx.ring(p, vc, 0.5, 0.72, 0.5, 0.36, 8, 0.25f, 1.0f, time * 0.01, theme.glowColor(), 0.85f);
            } else if (DisplayFx.effect() == DisplayEffect.GLOW) {
                DisplayFx.glowPool(p, vc, 0.5, 0.52, 0.5, 0.36, theme.glowColor(), 0.30f, time);
            }
            return;
        }

        CraftOverride ov = AHDataReload.getCraftOverride(shown.getItem());
        HardlightTheme theme = ov.themeId() != null ? AHDataReload.getTheme(ov.themeId()) : be.getTheme();
        double ovs = ov.scale();

        // Showcase mode loops the print sweep so the effect can be seen at any time.
        float progress = isPrinting ? be.getProgress()
                : (isShowcase ? (float) ((Math.sin(time * 0.05) + 1.0) * 0.5) : 1.0f);
        double centerY = 1.32 + Math.sin(time * 0.08) * 0.05;
        float scale = (float) (0.66f * ovs * (0.50f + 0.50f * progress));
        int glow = theme.glowColor();
        int bright = HardlightVfx.whiten(glow, 0.35f);
        double scroll = time * 0.03 * theme.scanlineSpeed();

        VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
        boolean rings = DisplayFx.rings();
        DisplayEffect effect = DisplayFx.effect();
        if (effect == DisplayEffect.GLOW) {
            DisplayFx.glowPool(p, vc, 0.5, 0.52, 0.5, 0.40, glow, 0.40f, time);
        } else if (effect == DisplayEffect.SPARKLE) {
            DisplayFx.sparkles(p, vc, 0.5, centerY, 0.5, 0.40 * ovs, glow, time);
        }
        HardlightVfx.projectionCone(p, vc, 0.5, 0.50, centerY + 0.35, 0.5, 0.36, 0.50 * ovs, glow, 0.22f, time);

        // Four pylon beams converging on the rising print layer.
        double scanY = centerY - 0.34 + progress * 0.68;
        float beamAlpha = (isPrinting || isShowcase) ? 0.95f : 0.5f;
        net.minecraft.world.phys.Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        BlockPos bp = be.getBlockPos();
        double camX = cam.x - bp.getX(), camY = cam.y - bp.getY(), camZ = cam.z - bp.getZ();
        double[] beamEnds = new double[8];
        for (int i = 0; i < 4; i++) {
            double ang = time * 0.14 * theme.scanlineSpeed() + (Math.PI * 0.5 * i);
            beamEnds[i * 2] = 0.5 + Math.cos(ang) * 0.26 * ovs;
            beamEnds[i * 2 + 1] = 0.5 + Math.sin(ang) * 0.26 * ovs;
            SoftBeam.glow(p, vc, PYLON_TIPS[i * 3], PYLON_TIPS[i * 3 + 1], PYLON_TIPS[i * 3 + 2],
                    beamEnds[i * 2], scanY, beamEnds[i * 2 + 1], camX, camY, camZ, glow, beamAlpha, time, i * 1.9);
        }

        // Extra arcs for items whose craft override sets extra_beam_arcs.
        if (ov.extraBeamArcs() && (isPrinting || isShowcase)) {
            for (int i = 0; i < 4; i++) {
                double ang = -time * 0.09 * theme.scanlineSpeed() + Math.PI * (0.25 + 0.5 * i);
                HardlightVfx.bezierArc(p, vc, 0.5 + Math.cos(ang) * 0.62, 0.12, 0.5 + Math.sin(ang) * 0.62,
                        0.5, centerY, 0.5, 0.45, theme, 0.7f, scroll);
            }
        }

        // Bar cage, hologram scanlines, crisp print layer and segmented progress ring.
        double cage = 0.34 * ovs;
        HardlightVfx.wireCube(p, vc, 0.5, centerY, 0.5, cage, HardlightVfx.PX * 0.3, HardlightVfx.rgba(glow, 0.6f));
        HardlightVfx.scanShell(p, vc, 0.5, centerY - cage, centerY + cage, 0.5, cage * 0.92, 12, time,
                theme.scanlineSpeed(), glow, 0.22f, rings);
        if (progress < 0.999f) {
            HardlightVfx.scanPlane(p, vc, 0.5, scanY, 0.5, 0.36 * ovs, bright, 0.95f);
        }
        if (rings) {
            DisplayFx.ring(p, vc, 0.5, 0.86, 0.5, 0.56 * ovs, 16, 0.3f, progress, -Math.PI * 0.5, glow, 0.95f);
            if (!isPrinting && !isShowcase) {
                // stasis ring holding a finished print
                DisplayFx.ring(p, vc, 0.5, centerY, 0.5, 0.42 * ovs, 12, 0.35f, 1.0f, time * 0.02, theme.coreColor(), 0.9f);
            }
        }

        // Expanding completion ring.
        float flash = be.getCompletionFlash(partialTick);
        boolean epic = CraftOverride.BURST_EPIC.equals(ov.completionBurst());
        if (flash > 0.01f) {
            if (rings) {
                double burstR = 0.45 + (1.0 - flash) * 1.15;
                DisplayFx.ring(p, vc, 0.5, centerY, 0.5, burstR, 1, 0.0f, 1.0f, 0.0, theme.coreColor(), flash * 0.98f);
                if (epic) {
                    // Larger burst for items whose craft override sets completion_burst to "epic".
                    double wideR = 0.3 + (1.0 - flash) * 2.0;
                    DisplayFx.ring(p, vc, 0.5, centerY - 0.25, 0.5, wideR, 1, 0.0f, 1.0f, 0.0, glow, flash * 0.8f);
                    DisplayFx.ring(p, vc, 0.5, centerY + 0.25, 0.5, wideR * 0.8, 1, 0.0f, 1.0f, 0.0, glow, flash * 0.8f);
                }
            }
            HardlightSparks.Slot slot = HardlightSparks.slot(be);
            if (flash > 0.85f && gameTime - slot.lastBurst > 20) {
                slot.lastBurst = gameTime;
                BlockPos o = be.getBlockPos();
                HardlightSparks.burst(o.getX() + 0.5, o.getY() + centerY, o.getZ() + 0.5, epic ? 28 : 10, epic ? 0.2 : 0.12, glow);
            }
        }

        // Arcs from participating molecular assemblers.
        if (isPrinting && AHConfig.ENABLE_ASSEMBLER_ARCS.get()) {
            BlockPos origin = be.getBlockPos();
            for (BlockPos asmPos : be.getAssemblerArcs()) {
                HardlightVfx.bezierArc(p, vc,
                        asmPos.getX() - origin.getX() + 0.5, asmPos.getY() - origin.getY() + 0.5, asmPos.getZ() - origin.getZ() + 0.5,
                        0.5, centerY, 0.5, 0.85, theme, 0.88f, scroll);
            }
        }

        // White beam cores in the additive pass, after every GLOW write (switching buffers ends that batch).
        VertexConsumer add = buf.getBuffer(SoftBeam.ADD);
        for (int i = 0; i < 4; i++) {
            SoftBeam.core(p, add, PYLON_TIPS[i * 3], PYLON_TIPS[i * 3 + 1], PYLON_TIPS[i * 3 + 2],
                    beamEnds[i * 2], scanY, beamEnds[i * 2 + 1], camX, camY, camZ, glow, beamAlpha, time, i * 1.9);
        }

        // Rotating output item, drawn last because item rendering switches buffers.
        pose.pushPose();
        pose.translate(0.5, centerY, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees((float) (time * 2.5 % 360.0)));
        pose.scale(scale, scale, scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(
                shown, ItemDisplayContext.FIXED, HardlightVfx.fullBright(),
                HardlightVfx.noOverlay(), pose, buf, be.getLevel(), 0);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(HoloCoreBlockEntity be) {
        return AABB.INFINITE;
    }
}

package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.client.HardlightSparks;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.KeyRender;
import dev.oculifelis.appliedhardlight.client.SoftBeam;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.DisplayEffect;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.CraftOverride;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

public class HoloCoreBER implements BlockEntityRenderer<HoloCoreBlockEntity, HoloCoreBER.State> {
    private static final double[] PYLON_TIPS = {
            0.14, 0.64, 0.14,
            0.86, 0.64, 0.14,
            0.14, 0.64, 0.86,
            0.86, 0.64, 0.86
    };
    private static final double[] NO_ARCS = new double[0];

    public static final class State extends BlockEntityRenderState {
        final KeyRender.Slot shownItem = new KeyRender.Slot();
        HardlightTheme theme = HardlightTheme.DEFAULT;
        float ovScale = 1.0f;
        double time;
        float progress;
        float flash;
        boolean printing;
        boolean showcase;
        boolean extraArcs;
        boolean epicBurst;
        double[] arcs = NO_ARCS;
        int[] arcColors = new int[0];
        double camX, camY, camZ;
    }

    public HoloCoreBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(HoloCoreBlockEntity be, State s, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, breakProgress);
        s.shownItem.clear();
        s.arcs = NO_ARCS;
        s.printing = false;
        s.showcase = false;
        s.flash = 0f;
        s.extraArcs = false;
        s.epicBurst = false;
        if (be.getLevel() == null) return;
        BlockPos at = be.getBlockPos();
        s.camX = camera.x - at.getX();
        s.camY = camera.y - at.getY();
        s.camZ = camera.z - at.getZ();

        long gameTime = be.getLevel().getGameTime();
        s.time = (gameTime % 24000L) + partialTick;
        s.theme = be.getTheme();

        ItemStack active = be.getActiveOutput();
        ItemStack stasis = be.getStasisStack();
        ItemStack showcase = be.getShowcaseStack();
        boolean isPrinting = !active.isEmpty();
        boolean isShowcase = !isPrinting && stasis.isEmpty() && !showcase.isEmpty();
        ItemStack shown = isPrinting ? active : (!stasis.isEmpty() ? stasis : showcase);
        if (shown.isEmpty()) return;

        KeyRender.extract(s.shownItem, shown, be.getLevel());
        CraftOverride ov = AHDataReload.getCraftOverride(shown.getItem());
        s.theme = ov.themeId() != null ? AHDataReload.getTheme(ov.themeId()) : be.getTheme();
        s.ovScale = ov.scale();
        s.extraArcs = ov.extraBeamArcs();
        s.epicBurst = CraftOverride.BURST_EPIC.equals(ov.completionBurst());
        // Showcase mode loops the print sweep so the effect can be seen at any time.
        s.progress = isPrinting ? be.getProgress()
                : (isShowcase ? (float) ((Math.sin(s.time * 0.05) + 1.0) * 0.5) : 1.0f);
        s.flash = be.getCompletionFlash(partialTick);
        s.printing = isPrinting;
        s.showcase = isShowcase;

        if (isPrinting && AHConfig.ENABLE_ASSEMBLER_ARCS.get()) {
            BlockPos origin = be.getBlockPos();
            List<BlockPos> list = be.getAssemblerArcs();
            double[] arcs = new double[list.size() * 3];
            int[] colors = new int[list.size()];
            int n = 0;
            for (int i = 0; i < list.size(); i++) {
                BlockPos asmPos = list.get(i);
                arcs[n++] = asmPos.getX() - origin.getX() + 0.5;
                arcs[n++] = asmPos.getY() - origin.getY() + 0.5;
                arcs[n++] = asmPos.getZ() - origin.getZ() + 0.5;
                colors[i] = be.getArcColor(i);
            }
            s.arcs = arcs;
            s.arcColors = colors;
        }

        // Spark burst when a print completes.
        if (s.flash > 0.85f) {
            HardlightSparks.Slot slot = HardlightSparks.slot(be);
            if (gameTime - slot.lastBurst > 20) {
                slot.lastBurst = gameTime;
                double centerY = 1.32 + Math.sin(s.time * 0.08) * 0.05;
                BlockPos o = be.getBlockPos();
                HardlightSparks.burst(o.getX() + 0.5, o.getY() + centerY, o.getZ() + 0.5,
                        s.epicBurst ? 28 : 10, s.epicBurst ? 0.2 : 0.12, s.theme.glowColor());
            }
        }
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        HardlightTheme theme = s.theme;
        double time = s.time;
        boolean rings = DisplayFx.rings();
        DisplayEffect effect = DisplayFx.effect();
        if (s.shownItem.isEmpty()) {
            double bob = 0.94 + Math.sin(time * 0.07) * 0.04;
            collector.submitCustomGeometry(pose, HardlightVfx.GLOW, (p, vc) -> {
                if (rings) {
                    HardlightVfx.projectionCone(p, vc, 0.5, 0.48, bob + 0.22, 0.5, 0.28, 0.36, theme.glowColor(), 0.22f, time);
                    HardlightVfx.octahedron(p, vc, 0.5, bob, 0.5, 0.12, 0.18, HardlightVfx.rgba(theme.coreColor(), 0.7f));
                    DisplayFx.ring(p, vc, 0.5, 0.72, 0.5, 0.36, 8, 0.25f, 1.0f, time * 0.01, theme.glowColor(), 0.85f);
                } else if (effect == DisplayEffect.GLOW) {
                    DisplayFx.glowPool(p, vc, 0.5, 0.52, 0.5, 0.36, theme.glowColor(), 0.30f, time);
                }
            });
            return;
        }

        double ovs = s.ovScale;
        float progress = s.progress;
        boolean isPrinting = s.printing;
        boolean isShowcase = s.showcase;
        float flash = s.flash;
        boolean extraArcs = s.extraArcs;
        boolean epic = s.epicBurst;
        double[] arcs = s.arcs;
        int[] arcColors = s.arcColors;
        double centerY = 1.32 + Math.sin(time * 0.08) * 0.05;
        float scale = (float) (0.66f * ovs * (0.50f + 0.50f * progress));
        int glow = theme.glowColor();
        int bright = HardlightVfx.whiten(glow, 0.35f);
        double scroll = time * 0.03 * theme.scanlineSpeed();

        // Pylon beam ends circle the rising print layer.
        double scanY = centerY - 0.34 + progress * 0.68;
        float beamAlpha = (isPrinting || isShowcase) ? 0.95f : 0.5f;
        double[] beamEnds = new double[8];
        for (int i = 0; i < 4; i++) {
            double ang = time * 0.14 * theme.scanlineSpeed() + (Math.PI * 0.5 * i);
            beamEnds[i * 2] = 0.5 + Math.cos(ang) * 0.26 * ovs;
            beamEnds[i * 2 + 1] = 0.5 + Math.sin(ang) * 0.26 * ovs;
        }

        collector.submitCustomGeometry(pose, HardlightVfx.GLOW, (p, vc) -> {
            if (effect == DisplayEffect.GLOW) {
                DisplayFx.glowPool(p, vc, 0.5, 0.52, 0.5, 0.40, glow, 0.40f, time);
            } else if (effect == DisplayEffect.SPARKLE) {
                DisplayFx.sparkles(p, vc, 0.5, centerY, 0.5, 0.40 * ovs, glow, time);
            }
            HardlightVfx.projectionCone(p, vc, 0.5, 0.50, centerY + 0.35, 0.5, 0.36, 0.50 * ovs, glow, 0.22f, time);

            // Four soft pylon beams converging on the rising print layer.
            for (int i = 0; i < 4; i++) {
                SoftBeam.glow(p, vc, PYLON_TIPS[i * 3], PYLON_TIPS[i * 3 + 1], PYLON_TIPS[i * 3 + 2],
                        beamEnds[i * 2], scanY, beamEnds[i * 2 + 1], s.camX, s.camY, s.camZ, glow, beamAlpha, time, i * 1.9);
            }

            // Extra arcs for items whose craft override sets extra_beam_arcs.
            if (extraArcs && (isPrinting || isShowcase)) {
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
            if (rings && flash > 0.01f) {
                double burstR = 0.45 + (1.0 - flash) * 1.15;
                DisplayFx.ring(p, vc, 0.5, centerY, 0.5, burstR, 1, 0.0f, 1.0f, 0.0, theme.coreColor(), flash * 0.98f);
                if (epic) {
                    // Larger burst for items whose craft override sets completion_burst to "epic".
                    double wideR = 0.3 + (1.0 - flash) * 2.0;
                    DisplayFx.ring(p, vc, 0.5, centerY - 0.25, 0.5, wideR, 1, 0.0f, 1.0f, 0.0, glow, flash * 0.8f);
                    DisplayFx.ring(p, vc, 0.5, centerY + 0.25, 0.5, wideR * 0.8, 1, 0.0f, 1.0f, 0.0, glow, flash * 0.8f);
                }
            }

            // Arcs from participating assemblers; arcane and infusion machines arc in their aspect color.
            for (int i = 0; i + 2 < arcs.length; i += 3) {
                int c = i / 3 < arcColors.length ? arcColors[i / 3] : -1;
                HardlightVfx.bezierArc(p, vc, arcs[i], arcs[i + 1], arcs[i + 2],
                        0.5, centerY, 0.5, 0.85, theme.tinted(c), 0.88f, scroll);
            }
        });

        // White beam cores, drawn additive.
        collector.submitCustomGeometry(pose, SoftBeam.ADD, (p, vc) -> {
            for (int i = 0; i < 4; i++) {
                SoftBeam.core(p, vc, PYLON_TIPS[i * 3], PYLON_TIPS[i * 3 + 1], PYLON_TIPS[i * 3 + 2],
                        beamEnds[i * 2], scanY, beamEnds[i * 2 + 1], s.camX, s.camY, s.camZ, glow, beamAlpha, time, i * 1.9);
            }
        });

        pose.pushPose();
        pose.translate(0.5, centerY, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees((float) (time * 2.5 % 360.0)));
        pose.scale(scale, scale, scale);
        KeyRender.submit(s.shownItem, pose, collector);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(HoloCoreBlockEntity be) {
        return AABB.INFINITE;
    }
}

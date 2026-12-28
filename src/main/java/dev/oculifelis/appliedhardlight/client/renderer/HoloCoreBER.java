package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.client.CraftPixels;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
import dev.oculifelis.appliedhardlight.client.HardlightSparks;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.KeyRender;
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

public class HoloCoreBER implements BlockEntityRenderer<HoloCoreBlockEntity, HoloCoreBER.State> {
    /** How long the ring of a finished item takes to spread. */
    private static final double FLASH_TICKS = 16.0;

    public static final class State extends BlockEntityRenderState {
        final KeyRender.Slot shownItem = new KeyRender.Slot();
        HardlightTheme theme = HardlightTheme.DEFAULT;
        CraftPixels.@Nullable Frame build;
        double time;
        double ovScale;
        double centerY;
        /** Ticks since the item came together, or -1 while it is built. */
        double done;
        float progress;
        boolean holding;
        boolean epicBurst;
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
        s.build = null;
        if (be.getLevel() == null) return;
        s.time = (be.getLevel().getGameTime() % 24000L) + partialTick;
        s.theme = be.getTheme();
        ItemStack shown = be.getShownStack();
        if (shown.isEmpty()) return;

        KeyRender.extract(s.shownItem, shown, be.getLevel());
        CraftOverride ov = AHDataReload.getCraftOverride(shown.getItem());
        if (ov.themeId() != null) s.theme = AHDataReload.getTheme(ov.themeId());
        s.ovScale = ov.scale();
        s.epicBurst = CraftOverride.BURST_EPIC.equals(ov.completionBurst());

        BlockPos at = be.getBlockPos();
        double now = CraftPixels.clock(be.getLevel(), partialTick);
        CraftPixels.Build build = HardlightSparks.slot(be).build;
        s.build = CraftPixels.extract(build, be, shown, ov, s.theme, now,
                camera.x - at.getX(), camera.y - at.getY(), camera.z - at.getZ());
        s.centerY = CraftPixels.centerY(now);
        s.done = build.sinceDone(now);
        s.holding = be.isHoldingFinished();
        s.progress = s.done >= 0 ? 1 : be.getActiveOutput().isEmpty() ? 0 : be.getProgress();
        if (build.takeBurst()) {
            HardlightSparks.burst(at.getX() + 0.5, at.getY() + s.centerY, at.getZ() + 0.5,
                    s.epicBurst ? 28 : 10, s.epicBurst ? 0.2 : 0.12, s.theme.glowColor());
        }
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        HardlightTheme theme = s.theme;
        double time = s.time;
        boolean rings = DisplayFx.rings();
        DisplayEffect effect = DisplayFx.effect();
        CraftPixels.Frame build = s.build;
        if (build == null) {
            double bob = 0.94 + Math.sin(time * 0.07) * 0.04;
            HardlightGlow.submit(collector, pose, (p, vc) -> {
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

        CraftPixels.submit(build, s.shownItem, pose, collector);

        // The display effects belong to a finished item; while it is built the pixels are the light.
        double done = s.done, ovs = s.ovScale, centerY = s.centerY;
        if (done < 0 && !rings) return;
        boolean finished = done >= 0 && s.holding, epic = s.epicBurst;
        float progress = s.progress;
        int glow = theme.glowColor();
        HardlightGlow.submit(collector, pose, (p, vc) -> {
            if (finished && effect == DisplayEffect.GLOW) {
                DisplayFx.glowPool(p, vc, 0.5, 0.52, 0.5, 0.40, glow, 0.40f * (float) Math.min(1, done / 10), time);
            } else if (finished && effect == DisplayEffect.SPARKLE) {
                DisplayFx.sparkles(p, vc, 0.5, centerY, 0.5, 0.40 * ovs, glow, time);
            }
            if (!rings) return;
            DisplayFx.ring(p, vc, 0.5, 0.86, 0.5, 0.56 * ovs, 16, 0.3f, progress, -Math.PI * 0.5, glow, 0.95f);
            if (!finished) return;
            // stasis ring holding a finished print
            DisplayFx.ring(p, vc, 0.5, centerY, 0.5, 0.42 * ovs, 12, 0.35f, 1.0f, time * 0.02, theme.coreColor(), 0.9f);
            float flash = (float) (1 - done / FLASH_TICKS);
            if (flash <= 0.01f) return;
            DisplayFx.ring(p, vc, 0.5, centerY, 0.5, 0.45 + (1.0 - flash) * 1.15, 1, 0.0f, 1.0f, 0.0, theme.coreColor(), flash * 0.98f);
            if (epic) {
                // Larger burst for items whose craft override sets completion_burst to "epic".
                double wideR = 0.3 + (1.0 - flash) * 2.0;
                DisplayFx.ring(p, vc, 0.5, centerY - 0.25, 0.5, wideR, 1, 0.0f, 1.0f, 0.0, glow, flash * 0.8f);
                DisplayFx.ring(p, vc, 0.5, centerY + 0.25, 0.5, wideR * 0.8, 1, 0.0f, 1.0f, 0.0, glow, flash * 0.8f);
            }
        });
    }

    @Override
    public AABB getRenderBoundingBox(HoloCoreBlockEntity be) {
        return AABB.INFINITE;
    }
}

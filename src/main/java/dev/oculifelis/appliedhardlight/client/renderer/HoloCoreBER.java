package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.client.CraftPixels;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightSparks;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.config.DisplayEffect;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.CraftOverride;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

public class HoloCoreBER implements BlockEntityRenderer<HoloCoreBlockEntity> {
    private static final double FLASH_TICKS = 16;

    public HoloCoreBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(HoloCoreBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) return;
        long gameTime = be.getLevel().getGameTime();
        double time = (gameTime % 24000L) + partialTick;
        ItemStack shown = be.getShownStack();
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
        double now = CraftPixels.clock(be.getLevel(), partialTick);
        CraftPixels.Build build = HardlightSparks.slot(be).build;
        CraftPixels.render(build, be, shown, ov, theme, now, pose, buf);

        double centerY = CraftPixels.centerY(now), ovs = ov.scale();
        int glow = theme.glowColor();
        boolean epic = CraftOverride.BURST_EPIC.equals(ov.completionBurst());
        if (build.takeBurst()) {
            BlockPos o = be.getBlockPos();
            HardlightSparks.burst(o.getX() + 0.5, o.getY() + centerY, o.getZ() + 0.5, epic ? 28 : 10, epic ? 0.2 : 0.12, glow);
        }
        // The display effects belong to a finished item; while it is built the pixels are the light.
        double done = build.sinceDone(now);
        boolean rings = DisplayFx.rings();
        if (done < 0 && !rings) return;
        VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
        if (done >= 0 && be.isHoldingFinished()) {
            DisplayEffect effect = DisplayFx.effect();
            float a = (float) Math.min(1, done / 10);
            if (effect == DisplayEffect.GLOW) {
                DisplayFx.glowPool(p, vc, 0.5, 0.52, 0.5, 0.40, glow, 0.40f * a, time);
            } else if (effect == DisplayEffect.SPARKLE) {
                DisplayFx.sparkles(p, vc, 0.5, centerY, 0.5, 0.40 * ovs, glow, time);
            }
        }
        if (rings) {
            float progress = done >= 0 ? 1 : be.getActiveOutput().isEmpty() ? 0 : be.getProgress();
            DisplayFx.ring(p, vc, 0.5, 0.86, 0.5, 0.56 * ovs, 16, 0.3f, progress, -Math.PI * 0.5, glow, 0.95f);
            if (done >= 0 && be.isHoldingFinished()) {
                // stasis ring holding a finished print
                DisplayFx.ring(p, vc, 0.5, centerY, 0.5, 0.42 * ovs, 12, 0.35f, 1.0f, time * 0.02, theme.coreColor(), 0.9f);
                float flash = (float) (1 - done / FLASH_TICKS);
                if (flash > 0.01f) {
                    DisplayFx.ring(p, vc, 0.5, centerY, 0.5, 0.45 + (1.0 - flash) * 1.15, 1, 0.0f, 1.0f, 0.0, theme.coreColor(), flash * 0.98f);
                    if (epic) {
                        // Larger burst for items whose craft override sets completion_burst to "epic".
                        double wideR = 0.3 + (1.0 - flash) * 2.0;
                        DisplayFx.ring(p, vc, 0.5, centerY - 0.25, 0.5, wideR, 1, 0.0f, 1.0f, 0.0, glow, flash * 0.8f);
                        DisplayFx.ring(p, vc, 0.5, centerY + 0.25, 0.5, wideR * 0.8, 1, 0.0f, 1.0f, 0.0, glow, flash * 0.8f);
                    }
                }
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox(HoloCoreBlockEntity be) {
        return AABB.INFINITE;
    }
}

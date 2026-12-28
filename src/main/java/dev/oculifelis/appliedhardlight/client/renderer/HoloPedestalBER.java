package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloStock;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.HoloPanels;
import dev.oculifelis.appliedhardlight.client.KeyRender;
import dev.oculifelis.appliedhardlight.client.PaintParts;
import dev.oculifelis.appliedhardlight.compat.KeyDisplay;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.DisplayEffect;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

public class HoloPedestalBER implements BlockEntityRenderer<HoloPedestalBlockEntity> {
    private final Font font;

    public HoloPedestalBER(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(HoloPedestalBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) return;
        HardlightTheme theme = be.getTheme();
        boolean painted = HoloPanels.painted(theme);
        if (painted) PaintParts.pedestal(pose.last(), buf, theme, be.isShowing(), packedLight);
        if (!be.isShowing()) return;
        ItemStack displayItem = be.getDisplayItem();
        Fluid fluid = be.getDisplayFluid();
        // Any shown stack that is not an item gets a glowing column: fluids and other add-on types.
        boolean hasFluid = be.getDisplayKey() != null;

        double time = (be.getLevel().getGameTime() % 24000L) + partialTick;
        double bob = Math.sin(time * 0.08) * HoloBounds.BOB;
        int glow = painted ? HoloPanels.paint(theme) : theme.glowColor();
        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);

        boolean rings = DisplayFx.rings();
        DisplayEffect effect = DisplayFx.effect();
        if (rings) {
            // Banded projection cone and segmented emitter halo
            HardlightVfx.projectionCone(p, vc, 0.5, 0.70, 1.38 + bob, 0.5, 0.22, 0.34, glow, 0.24f, time);
            DisplayFx.ring(p, vc, 0.5, 0.72, 0.5, 0.28, 12, 0.22f, 1.0f, time * 0.012, glow, 0.9f);
        } else if (effect == DisplayEffect.GLOW) {
            DisplayFx.glowPool(p, vc, 0.5, 0.755, 0.5, painted ? 0.42 : 0.34, glow, painted ? 1.0f : 0.42f, time);
        }

        if (hasFluid) {
            int fc = glow;
            if (fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA) fc = 0xFF6B1A;
            else if (fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER) fc = 0x339EFF;
            HardlightVfx.scanShell(p, vc, 0.5, 0.78, 1.44 + bob, 0.5, 0.16, 12, time, theme.scanlineSpeed(), fc, 0.7f, rings);
            if (rings) {
                double ringY = 0.80 + ((time * 0.025) % 0.60);
                DisplayFx.ring(p, vc, 0.5, ringY, 0.5, 0.19, 1, 0.0f, 1.0f, 0.0, fc, 0.9f);
            }
            // The stack's own icon floats inside the column.
            pose.pushPose();
            pose.translate(0.5, 1.12 + bob, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees((float) (time * 1.9 % 360.0)));
            pose.scale(0.40f, 0.40f, 0.40f);
            KeyRender.render(KeyDisplay.displayStack(be.getDisplayKey()), pose, buf, be.getLevel());
            pose.popPose();
        } else {
            if (rings) {
                HardlightVfx.scanShell(p, vc, 0.5, 0.92 + bob, 1.44 + bob, 0.5, 0.25, 12, time, theme.scanlineSpeed(), glow, 0.2f);
            }
            if (effect == DisplayEffect.SPARKLE) {
                DisplayFx.sparkles(p, vc, 0.5, 1.18 + bob, 0.5, 0.26, glow, time);
            }
            pose.pushPose();
            pose.translate(0.5, 1.18 + bob, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees((float) (time * 1.9 % 360.0)));
            pose.scale(0.56f, 0.56f, 0.56f);
            KeyRender.render(displayItem, pose, buf, be.getLevel());
            pose.popPose();
        }

        // Stock readout and craft badge
        String label = HoloStock.format(be.getConfiguredKey(), be.getCachedAmount());
        if (be.isCraftable()) {
            label = (be.getCachedAmount() == 0 ? Component.translatable("gui.appliedhardlight.hologram.craft_only")
                    : Component.translatable("gui.appliedhardlight.hologram.stock_craftable", label)).getString();
        }
        pose.pushPose();
        pose.translate(0.5, HoloBounds.PEDESTAL_LABEL_Y + bob, 0.5);
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        float s = HoloBounds.PEDESTAL_LABEL_SCALE * AHConfig.PEDESTAL_TEXT_SCALE.get().floatValue();
        pose.scale(s, -s, s);
        float xOff = -font.width(label) / 2.0f;
        int color = 0xFF000000 | HoloPanels.text(theme);
        // Backing plate first, then the text again with polygon offset so it never z-fights the plate.
        font.drawInBatch(label, xOff, 0, color, false, pose.last().pose(), buf, Font.DisplayMode.NORMAL, 0x66000000, HardlightVfx.fullBright());
        font.drawInBatch(label, xOff, 0, color, false, pose.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, HardlightVfx.fullBright());
        pose.popPose();
    }

    /** The item and the stock label float above the block. */
    @Override
    public AABB getRenderBoundingBox(HoloPedestalBlockEntity be) {
        return HoloBounds.pedestal(be.getBlockPos());
    }
}

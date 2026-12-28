package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloStock;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.HoloPanels;
import dev.oculifelis.appliedhardlight.client.KeyRender;
import dev.oculifelis.appliedhardlight.client.PaintParts;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.DisplayEffect;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class HoloPedestalBER implements BlockEntityRenderer<HoloPedestalBlockEntity, HoloPedestalBER.State> {
    private final Font font;

    public static final class State extends BlockEntityRenderState {
        final ItemStackRenderState displayItem = new ItemStackRenderState();
        // Icon of a shown stack that is not an item (fluid, essentia, any add-on type), drawn inside its column.
        final KeyRender.Slot keyIcon = new KeyRender.Slot();
        boolean hasFluid;
        boolean painted, showing;
        int fluidColor;
        HardlightTheme theme = HardlightTheme.DEFAULT;
        float time;
        String label = "";
        float textScale = 1.0f;
    }

    public HoloPedestalBER(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.font();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(HoloPedestalBlockEntity be, State s, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, breakProgress);
        s.displayItem.clear();
        s.keyIcon.clear();
        s.hasFluid = false;
        s.label = "";
        s.painted = false;
        if (be.getLevel() == null) return;
        s.theme = be.getTheme();
        s.painted = HoloPanels.painted(s.theme);
        s.showing = be.isShowing();
        if (!s.showing) return;

        ItemStack item = be.getDisplayItem();
        Fluid fluid = be.getDisplayFluid();
        // Any shown stack that is not an item gets a glowing column: fluids, essentia, other add-on types.
        boolean hasFluid = be.getDisplayKey() != null;
        if (item.isEmpty() && !hasFluid) return;

        s.time =(be.getLevel().getGameTime() % 24000L) + partialTick;
        s.textScale = AHConfig.PEDESTAL_TEXT_SCALE.get().floatValue();
        s.hasFluid = hasFluid;

        if (hasFluid) {
            s.fluidColor = s.painted ? HoloPanels.paint(s.theme) : s.theme.glowColor();
            if (be.getDisplayTint() >= 0) s.fluidColor = be.getDisplayTint();
            else if (fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA) s.fluidColor = 0xFF6B1A;
            else if (fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER) s.fluidColor = 0x339EFF;
            KeyRender.extractKey(s.keyIcon, be.getDisplayKey(), be.getLevel());
        } else {
            Minecraft.getInstance().getItemModelResolver()
                    .updateForTopItem(s.displayItem, item, ItemDisplayContext.FIXED, be.getLevel(), null, 0);
        }

        String label = HoloStock.format(be.getConfiguredKey(), be.getCachedAmount());
        if (be.isCraftable()) {
            label = (be.getCachedAmount() == 0 ? Component.translatable("gui.appliedhardlight.hologram.craft_only")
                    : Component.translatable("gui.appliedhardlight.hologram.stock_craftable", label)).getString();
        }
        s.label = label;
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        HardlightTheme theme = s.theme;
        boolean painted = s.painted;
        if (painted) PaintParts.pedestal(pose, collector, theme, s.showing, s.lightCoords);
        if (s.displayItem.isEmpty() && !s.hasFluid) return;

        double time = s.time;
        double bob = Math.sin(time * 0.08) * HoloBounds.BOB;
        boolean hasFluid = s.hasFluid;
        boolean hasItem = !s.displayItem.isEmpty();
        int fc = s.fluidColor;
        int glow = painted ? HoloPanels.paint(theme) : theme.glowColor();
        float scanSpeed = theme.scanlineSpeed();

        boolean rings = DisplayFx.rings();
        DisplayEffect effect = DisplayFx.effect();
        HardlightGlow.submit(collector, 0, pose, (p, vc) -> {
            if (rings) {
                // Banded projection cone and segmented emitter halo
                HardlightVfx.projectionCone(p, vc, 0.5, 0.70, 1.38 + bob, 0.5, 0.22, 0.34, glow, 0.24f, time);
                DisplayFx.ring(p, vc, 0.5, 0.72, 0.5, 0.28, 12, 0.22f, 1.0f, time * 0.012, glow, 0.9f);
            } else if (effect == DisplayEffect.GLOW) {
                DisplayFx.glowPool(p, vc, 0.5, 0.755, 0.5, painted ? 0.42 : 0.34, glow, painted ? 1.0f : 0.42f, time);
            }
            if (hasFluid) {
                HardlightVfx.scanShell(p, vc, 0.5, 0.78, 1.44 + bob, 0.5, 0.16, 12, time, scanSpeed, fc, 0.7f, rings);
                if (rings) {
                    double ringY = 0.80 + ((time * 0.025) % 0.60);
                    DisplayFx.ring(p, vc, 0.5, ringY, 0.5, 0.19, 1, 0.0f, 1.0f, 0.0, fc, 0.9f);
                }
            } else if (hasItem) {
                if (rings) {
                    HardlightVfx.scanShell(p, vc, 0.5, 0.92 + bob, 1.44 + bob, 0.5, 0.25, 12, time, scanSpeed, glow, 0.2f);
                }
                if (effect == DisplayEffect.SPARKLE) {
                    DisplayFx.sparkles(p, vc, 0.5, 1.18 + bob, 0.5, 0.26, glow, time);
                }
            }
        });

        if (hasFluid && !s.keyIcon.isEmpty()) {
            pose.pushPose();
            pose.translate(0.5, 1.12 + bob, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees((float) (time * 1.9 % 360.0)));
            pose.scale(0.40f, 0.40f, 0.40f);
            KeyRender.submit(s.keyIcon, pose, collector);
            pose.popPose();
        }

        if (!hasFluid && !s.displayItem.isEmpty()) {
            pose.pushPose();
            pose.translate(0.5, 1.18 + bob, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees((float) (time * 1.9 % 360.0)));
            pose.scale(0.56f, 0.56f, 0.56f);
            s.displayItem.submit(pose, collector, HardlightVfx.fullBright(), HardlightVfx.noOverlay(), 0);
            pose.popPose();
        }

        if (!s.label.isEmpty()) {
            pose.pushPose();
            pose.translate(0.5, HoloBounds.PEDESTAL_LABEL_Y + bob, 0.5);
            pose.mulPose(camera.orientation);
            float sc = HoloBounds.PEDESTAL_LABEL_SCALE * s.textScale;
            pose.scale(sc, -sc, sc);
            float xOff = -font.width(s.label) / 2.0f;
            int color = 0xFF000000 | HoloPanels.text(theme);
            collector.submitText(pose, xOff, 0, Component.literal(s.label).getVisualOrderText(),
                    false, Font.DisplayMode.NORMAL, HardlightVfx.fullBright(), color, 0x66000000, 0);
            pose.popPose();
        }
    }

    /** The item and the stock label float above the block. */
    @Override
    public AABB getRenderBoundingBox(HoloPedestalBlockEntity be) {
        return HoloBounds.pedestal(be.getBlockPos());
    }
}

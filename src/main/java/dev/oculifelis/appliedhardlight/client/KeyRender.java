package dev.oculifelis.appliedhardlight.client;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AEKey;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.compat.KeyDisplay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Draws a display stack in the world: items as their 3D model, every other ME stack type (fluids, an add-on's own
 * type) by the icon its mod registers with AE2, shown on both faces of a flat card.
 */
public final class KeyRender {
    private KeyRender() {}

    /** Draws at the current pose, about one block across at scale 1. */
    public static void render(ItemStack display, PoseStack pose, MultiBufferSource buf, Level level) {
        if (display.isEmpty()) return;
        AEKey key = KeyDisplay.wrappedKey(display);
        if (key == null) {
            Minecraft.getInstance().getItemRenderer().renderStatic(display, ItemDisplayContext.FIXED,
                    HardlightVfx.fullBright(), HardlightVfx.noOverlay(), pose, buf, level, 0);
            return;
        }
        for (int side = 0; side < 2; side++) {
            pose.pushPose();
            try {
                if (side == 1) pose.mulPose(Axis.YP.rotationDegrees(180f));
                pose.translate(0.0, 0.0, 0.01);
                AEKeyRendering.drawOnBlockFace(pose, buf, key, 0.8f, HardlightVfx.fullBright(), level);
            } catch (RuntimeException noRenderer) {
                // A stack type without a registered renderer stays hidden instead of breaking the frame.
                side = 2;
            } finally {
                pose.popPose();
            }
        }
    }
}

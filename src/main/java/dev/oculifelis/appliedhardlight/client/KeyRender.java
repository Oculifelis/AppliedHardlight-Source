package dev.oculifelis.appliedhardlight.client;

import appeng.api.stacks.AEKey;
import appeng.client.api.AEKeyRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.compat.KeyDisplay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Draws a display stack in the world: items as their 3D model, every other ME stack type (fluids, essentia, an
 * add-on's own type) by the icon its mod registers with AE2, shown on both faces of a flat card.
 */
public final class KeyRender {
    private KeyRender() {}

    public static final class Slot {
        final ItemStackRenderState item = new ItemStackRenderState();
        final AEKeyRenderState key = new AEKeyRenderState();
        boolean isKey;

        public void clear() {
            item.clear();
            key.clear();
            isKey = false;
        }

        public boolean isEmpty() {
            return isKey ? key.isEmpty() : item.isEmpty();
        }
    }

    public static void extract(Slot slot, ItemStack display, @Nullable Level level) {
        slot.clear();
        if (display.isEmpty() || level == null) return;
        AEKey key = KeyDisplay.wrappedKey(display);
        if (key != null) {
            slot.isKey = true;
            try {
                slot.key.extract(key, level, 0);
            } catch (RuntimeException noRenderer) {
                // A stack type without a registered renderer stays hidden instead of breaking the frame.
                slot.key.clear();
            }
        } else {
            Minecraft.getInstance().getItemModelResolver()
                    .updateForTopItem(slot.item, display, ItemDisplayContext.FIXED, level, null, 0);
        }
    }

    public static void extractKey(Slot slot, @Nullable AEKey key, @Nullable Level level) {
        extract(slot, KeyDisplay.displayStack(key), level);
    }

    /** Draws at the current pose, about one block across at scale 1. */
    public static void submit(Slot slot, PoseStack pose, SubmitNodeCollector collector) {
        if (slot.isEmpty()) return;
        if (!slot.isKey) {
            slot.item.submit(pose, collector, HardlightVfx.fullBright(), HardlightVfx.noOverlay(), 0);
            return;
        }
        for (int side = 0; side < 2; side++) {
            pose.pushPose();
            if (side == 1) pose.mulPose(Axis.YP.rotationDegrees(180f));
            pose.translate(0.0, 0.0, 0.01);
            pose.scale(0.8f, 0.8f, 0.8f);
            slot.key.submit(pose, collector, HardlightVfx.fullBright());
            pose.popPose();
        }
    }
}

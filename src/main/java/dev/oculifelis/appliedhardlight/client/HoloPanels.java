package dev.oculifelis.appliedhardlight.client;

import appeng.api.stacks.AEKey;
import appeng.client.api.AEKeyRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.entity.HoloStock;
import dev.oculifelis.appliedhardlight.compat.KeyDisplay;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Flat stock readouts for Holo Signs and the Holo Grid Projector, drawn in a frame where +z faces the reader,
 * +x is the reader's right and +y is up. Icons and numbers are full bright, like the rest of the hardlight.
 */
public final class HoloPanels {
    /** Rising, falling and steady arrow colors. */
    public static final int RISING = 0x6BE38A, FALLING = 0xF0646A, STEADY = 0x9AA6B4;

    private HoloPanels() {}

    /** One extracted icon: an item drawn as its inventory icon, or another stack type by its AE2 renderer. */
    public static final class Icon {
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

    /** One stock line ready to draw. */
    public static final class Cell {
        public final Icon icon = new Icon();
        public String label = "";
    }

    public static void extract(Icon icon, @Nullable AEKey key, @Nullable Level level) {
        icon.clear();
        if (key == null || level == null) return;
        ItemStack stack = KeyDisplay.displayStack(key);
        if (stack.isEmpty()) return;
        AEKey wrapped = KeyDisplay.wrappedKey(stack);
        if (wrapped != null) {
            icon.isKey = true;
            try {
                icon.key.extract(wrapped, level, 0);
            } catch (RuntimeException noRenderer) {
                // a stack type without a registered renderer stays blank
                icon.key.clear();
            }
        } else {
            Minecraft.getInstance().getItemModelResolver()
                    .updateForTopItem(icon.item, stack, ItemDisplayContext.GUI, level, null, 0);
        }
    }

    /** How light a paint is made at least, out of 255. */
    private static final float MIN_LIGHT = 95;

    /** Whether a block has a paint of its own. Fluix, the default, counts as unpainted. */
    public static boolean painted(HardlightTheme theme) {
        return !theme.id().equals(HardlightTheme.DEFAULT_ID);
    }

    /** Color of a pedestal's text: the paint itself, lifted where it is too dark to read. Fluix keeps its pale text. */
    public static int text(HardlightTheme theme) {
        return painted(theme) ? paint(theme) : theme.coreColor();
    }

    /** Color of a sign's text: a pale tint of the paint, which reads well on the painted background. */
    public static int signText(HardlightTheme theme) {
        return painted(theme) ? HardlightVfx.whiten(paint(theme), 0.5f) : theme.coreColor();
    }

    /** The paint of a block, never darker than text on a dark screen can be. */
    public static int paint(HardlightTheme theme) {
        int c = theme.glowColor();
        float light = 0.299f * ((c >> 16) & 0xFF) + 0.587f * ((c >> 8) & 0xFF) + 0.114f * (c & 0xFF);
        return light >= MIN_LIGHT ? c : HardlightVfx.whiten(c, (MIN_LIGHT - light) / (255 - light));
    }

    /** A flat icon {@code size} blocks across, centred on (x, y) just in front of z. */
    public static void icon(Icon icon, double x, double y, double z, float size, PoseStack pose, SubmitNodeCollector collector) {
        if (icon.isEmpty()) return;
        pose.pushPose();
        pose.translate(x, y, z);
        if (icon.isKey) {
            pose.scale(size, size, size);
            icon.key.submit(pose, collector, HardlightVfx.fullBright());
        } else {
            pose.scale(size, size, 0.02f);
            icon.item.submit(pose, collector, HardlightVfx.fullBright(), HardlightVfx.noOverlay(), 0);
        }
        pose.popPose();
    }

    /** A count centred on (x, y), {@code height} blocks tall. */
    public static void count(Font font, String label, double x, double y, double z, float height, int rgb,
                             PoseStack pose, SubmitNodeCollector collector) {
        if (label.isEmpty()) return;
        float s = height / 9.0f;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale(s, -s, s);
        collector.submitText(pose, -font.width(label) / 2.0f, -4.0f, Component.literal(label).getVisualOrderText(),
                false, Font.DisplayMode.POLYGON_OFFSET, HardlightVfx.fullBright(), 0xFF000000 | rgb, 0, 0);
        pose.popPose();
    }

    /** Small rising/falling triangle or a steady dash, centred on (x, y). */
    public static void trend(PoseStack.Pose p, VertexConsumer vc, int trend, double x, double y, double z, double r) {
        if (trend > 0) {
            int c = HardlightVfx.rgba(RISING, 0.95f);
            HardlightVfx.quad(p, vc, x - r, y - r * 0.6, z, x + r, y - r * 0.6, z, x, y + r * 0.7, z, x, y + r * 0.7, z, c);
        } else if (trend < 0) {
            int c = HardlightVfx.rgba(FALLING, 0.95f);
            HardlightVfx.quad(p, vc, x, y - r * 0.7, z, x, y - r * 0.7, z, x + r, y + r * 0.6, z, x - r, y + r * 0.6, z, c);
        } else {
            int c = HardlightVfx.rgba(STEADY, 0.8f);
            HardlightVfx.quad(p, vc, x - r, y - r * 0.15, z, x + r, y - r * 0.15, z, x + r, y + r * 0.15, z, x - r, y + r * 0.15, z, c);
        }
    }

    /**
     * AE2's locked monitor marker around a panel centred on (x, y), for {@link HardlightVfx#MONITOR_LOCK}: the four bars
     * of AE2's texture at their own size, moved out to clear a sign's bigger icon and count.
     */
    public static void lock(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z, int argb) {
        double in = 6 * HardlightVfx.PX, out = 7 * HardlightVfx.PX, half = 2 * HardlightVfx.PX;
        lockBar(p, vc, x - half, y + in, x + half, y + out, z, 6, 3, 10, 4, argb);
        lockBar(p, vc, x - half, y - out, x + half, y - in, z, 6, 12, 10, 13, argb);
        lockBar(p, vc, x - out, y - half, x - in, y + half, z, 3, 6, 4, 10, argb);
        lockBar(p, vc, x + in, y - half, x + out, y + half, z, 12, 6, 13, 10, argb);
    }

    /** One bar, from texture pixels (u0, v0) to (u1, v1) of the 16 pixel texture. */
    private static void lockBar(PoseStack.Pose p, VertexConsumer vc, double x0, double y0, double x1, double y1, double z,
                                int u0, int v0, int u1, int v1, int argb) {
        HardlightVfx.texturedQuad(p, vc, x0, y0, x1, y1, z, u0 / 16f, v0 / 16f, u1 / 16f, v1 / 16f, argb);
    }

    /** Flat rectangle facing +z, corners counter-clockwise from the bottom left. */
    public static void rect(PoseStack.Pose p, VertexConsumer vc, double x0, double y0, double x1, double y1, double z, int argb) {
        HardlightVfx.quad(p, vc, x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z, argb);
    }

    /** Rectangle outline of the given line width. */
    public static void frame(PoseStack.Pose p, VertexConsumer vc, double x0, double y0, double x1, double y1, double z, double t, int argb) {
        rect(p, vc, x0, y0, x1, y0 + t, z, argb);
        rect(p, vc, x0, y1 - t, x1, y1, z, argb);
        rect(p, vc, x0, y0 + t, x0 + t, y1 - t, z, argb);
        rect(p, vc, x1 - t, y0 + t, x1, y1 - t, z, argb);
    }
}

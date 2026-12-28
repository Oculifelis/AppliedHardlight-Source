package dev.oculifelis.appliedhardlight.data;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.resources.Identifier;

/**
 * One color of hardlight. The shades of every color the mod ships are in one table,
 * {@code data/appliedhardlight/appliedhardlight/themes/colors.json}. From dark to light they are
 * {@link #darkColor}, {@link #glowColor}, {@link #packetTrailColor} and {@link #coreColor}.
 */
public record HardlightTheme(
        Identifier id,
        int coreColor,
        int glowColor,
        float scanlineSpeed,
        int packetTrailColor,
        int darkColor
) {
    public static final Identifier DEFAULT_ID = AppliedHardlightMod.id("fluix");
    /** Used until the color table has loaded, and when a pack takes Fluix out of it. */
    public static final HardlightTheme FLUIX = new HardlightTheme(
            DEFAULT_ID, 0xE6FFFF, 0x7A5CFF, 1.0f, 0xB388FF, 0x5A479E);
    public static final HardlightTheme DEFAULT = FLUIX;

    /** This theme recolored to one stack color (an aspect, say), keeping its scanline speed. Negative keeps it as is. */
    public HardlightTheme tinted(int rgb) {
        if (rgb < 0) return this;
        int c = rgb & 0xFFFFFF;
        return new HardlightTheme(id, blend(c, 0xFFFFFF, 0.7f), c, scanlineSpeed, blend(c, 0xFFFFFF, 0.3f), blend(c, 0x000000, 0.35f));
    }

    private static int blend(int a, int b, float t) {
        int r = (int) (((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) (((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }

    public float coreR() { return ((coreColor >> 16) & 0xFF) / 255.0f; }
    public float coreG() { return ((coreColor >> 8) & 0xFF) / 255.0f; }
    public float coreB() { return (coreColor & 0xFF) / 255.0f; }
    public float glowR() { return ((glowColor >> 16) & 0xFF) / 255.0f; }
    public float glowG() { return ((glowColor >> 8) & 0xFF) / 255.0f; }
    public float glowB() { return (glowColor & 0xFF) / 255.0f; }
}

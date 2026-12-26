package dev.oculifelis.appliedhardlight.data;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.resources.Identifier;

public record HardlightTheme(
        Identifier id,
        int coreColor,
        int glowColor,
        float scanlineSpeed,
        int packetTrailColor
) {
    public static final Identifier DEFAULT_ID = AppliedHardlightMod.id("fluix");
    public static final HardlightTheme FLUIX = new HardlightTheme(DEFAULT_ID, 0xE6FFFF, 0x7A5CFF, 1.0f, 0xB388FF);
    public static final HardlightTheme DEFAULT = FLUIX;
    public static final HardlightTheme CERTUS = new HardlightTheme(AppliedHardlightMod.id("certus"), 0xF0FFFF, 0x38C6FF, 1.1f, 0x82E4FF);
    public static final HardlightTheme EMERALD = new HardlightTheme(AppliedHardlightMod.id("emerald"), 0xE8FFF0, 0x2CE07F, 0.95f, 0x7AFFB2);
    public static final HardlightTheme AMBER = new HardlightTheme(AppliedHardlightMod.id("amber"), 0xFFF7E0, 0xFFB02E, 1.05f, 0xFFD478);
    public static final HardlightTheme CRIMSON = new HardlightTheme(AppliedHardlightMod.id("crimson"), 0xFFE8EC, 0xF03258, 1.25f, 0xFF7A94);
    public static final HardlightTheme PEARL = new HardlightTheme(AppliedHardlightMod.id("pearl"), 0xFFFFFF, 0xC8DCFF, 0.85f, 0xE8F2FF);

    /** This theme recolored to one stack color (an aspect, say), keeping its scanline speed. Negative keeps it as is. */
    public HardlightTheme tinted(int rgb) {
        if (rgb < 0) return this;
        int c = rgb & 0xFFFFFF;
        return new HardlightTheme(id, blend(c, 0xFFFFFF, 0.7f), c, scanlineSpeed, blend(c, 0xFFFFFF, 0.3f));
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

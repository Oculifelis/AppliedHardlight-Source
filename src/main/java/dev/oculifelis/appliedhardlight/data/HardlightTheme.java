package dev.oculifelis.appliedhardlight.data;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.resources.ResourceLocation;

public record HardlightTheme(
        ResourceLocation id,
        int coreColor,
        int glowColor,
        float scanlineSpeed,
        int packetTrailColor
) {
    public static final ResourceLocation DEFAULT_ID = AppliedHardlightMod.id("fluix");
    public static final HardlightTheme FLUIX = new HardlightTheme(
            DEFAULT_ID, 0xE6FFFF, 0x7A5CFF, 1.0f, 0xB388FF);
    public static final HardlightTheme CERTUS = new HardlightTheme(
            AppliedHardlightMod.id("certus"), 0xF0FFFF, 0x38C6FF, 1.1f, 0x82E4FF);
    public static final HardlightTheme EMERALD = new HardlightTheme(
            AppliedHardlightMod.id("emerald"), 0xE8FFF0, 0x2CE07F, 0.95f, 0x7AFFB2);
    public static final HardlightTheme AMBER = new HardlightTheme(
            AppliedHardlightMod.id("amber"), 0xFFF7E0, 0xFFB02E, 1.05f, 0xFFD478);
    public static final HardlightTheme CRIMSON = new HardlightTheme(
            AppliedHardlightMod.id("crimson"), 0xFFE8EC, 0xF03258, 1.25f, 0xFF7A94);
    public static final HardlightTheme PEARL = new HardlightTheme(
            AppliedHardlightMod.id("pearl"), 0xFFFFFF, 0xC8DCFF, 0.85f, 0xE8F2FF);

    public float coreR() { return ((coreColor >> 16) & 0xFF) / 255.0f; }
    public float coreG() { return ((coreColor >> 8) & 0xFF) / 255.0f; }
    public float coreB() { return (coreColor & 0xFF) / 255.0f; }

    public float glowR() { return ((glowColor >> 16) & 0xFF) / 255.0f; }
    public float glowG() { return ((glowColor >> 8) & 0xFF) / 255.0f; }
    public float glowB() { return (glowColor & 0xFF) / 255.0f; }
}

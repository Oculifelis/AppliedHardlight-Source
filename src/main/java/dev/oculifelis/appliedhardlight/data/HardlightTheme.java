package dev.oculifelis.appliedhardlight.data;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.resources.ResourceLocation;

/**
 * One color of hardlight. The shades of every color the mod ships are in one table,
 * {@code data/appliedhardlight/appliedhardlight/themes/colors.json}. From dark to light they are
 * {@link #darkColor}, {@link #glowColor}, {@link #packetTrailColor} and {@link #coreColor}.
 */
public record HardlightTheme(
        ResourceLocation id,
        int coreColor,
        int glowColor,
        float scanlineSpeed,
        int packetTrailColor,
        int darkColor
) {
    public static final ResourceLocation DEFAULT_ID = AppliedHardlightMod.id("fluix");
    /** Used until the color table has loaded, and when a pack takes Fluix out of it. */
    public static final HardlightTheme FLUIX = new HardlightTheme(
            DEFAULT_ID, 0xE6FFFF, 0x7A5CFF, 1.0f, 0xB388FF, 0x5A479E);

    public float coreR() { return ((coreColor >> 16) & 0xFF) / 255.0f; }
    public float coreG() { return ((coreColor >> 8) & 0xFF) / 255.0f; }
    public float coreB() { return (coreColor & 0xFF) / 255.0f; }

    public float glowR() { return ((glowColor >> 16) & 0xFF) / 255.0f; }
    public float glowG() { return ((glowColor >> 8) & 0xFF) / 255.0f; }
    public float glowB() { return (glowColor & 0xFF) / 255.0f; }
}

package dev.oculifelis.appliedhardlight.data;

import appeng.api.util.AEColor;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.resources.ResourceLocation;

/** Ties hardlight themes to AE2's colors: each AE2 color has a theme of the same name, and Fluix is AE2's uncolored one. */
public final class ThemeColors {
    public static ResourceLocation themeOf(AEColor color) {
        return AppliedHardlightMod.id(color.registryPrefix);
    }

    /**
     * The AE2 color of a theme. A theme that is not an AE2 color gives the closest dye color and never Fluix, because
     * AE2's Color Applicator only cleans blocks that are not Fluix already.
     */
    public static AEColor colorOf(ResourceLocation themeId) {
        if (AppliedHardlightMod.MOD_ID.equals(themeId.getNamespace())) {
            for (AEColor color : AEColor.values()) {
                if (color.registryPrefix.equals(themeId.getPath())) return color;
            }
        }
        int glow = AHDataReload.getTheme(themeId).glowColor();
        AEColor best = AEColor.WHITE;
        int bestDistance = Integer.MAX_VALUE;
        for (AEColor color : AEColor.values()) {
            if (color == AEColor.TRANSPARENT) continue;
            int distance = distance(glow, color.mediumVariant);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = color;
            }
        }
        return best;
    }

    private static int distance(int a, int b) {
        int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF);
        int dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF);
        int db = (a & 0xFF) - (b & 0xFF);
        return dr * dr + dg * dg + db * db;
    }

    private ThemeColors() {}
}

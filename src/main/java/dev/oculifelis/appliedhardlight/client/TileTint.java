package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Makes bridge tile textures for colors that have no picture of their own. The Fluix picture keeps its pattern and
 * transparency, and its brightness is mapped onto the four shades of the color.
 */
final class TileTint {
    /** Brightness of the four shades the shipped Fluix pictures are drawn in. */
    static final float[] FLUIX_STEPS = {
            brightness(HardlightTheme.FLUIX.darkColor()), brightness(HardlightTheme.FLUIX.glowColor()),
            brightness(HardlightTheme.FLUIX.packetTrailColor()), brightness(HardlightTheme.FLUIX.coreColor())};

    /**
     * Classic floor brightnesses are 110.173 and 183.832, and the rim is 218.973. Keep each at its
     * original fraction between shades so painted tiles retain the same RGB, including the lighter rim.
     */
    static final float[] CLASSIC_STEPS = {96.0f, 110.01933f, 183.4213f, 232.89767f};

    /**
     * Recolors one texture and registers the result. The same name replaces the texture made before.
     * {@code steps} is the brightness of the four shades in the source picture.
     */
    static ResourceLocation recolored(ResourceLocation source, String name, HardlightTheme theme, float[] steps) throws IOException {
        int[] shades = {theme.darkColor(), theme.glowColor(), theme.packetTrailColor(), theme.coreColor()};
        Minecraft mc = Minecraft.getInstance();
        NativeImage image;
        try (InputStream in = mc.getResourceManager().open(source)) {
            image = NativeImage.read(in);
        }
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                // stored as alpha, blue, green, red
                int abgr = image.getPixelRGBA(x, y);
                int rgb = shade(swapRedBlue(abgr) & 0xFFFFFF, shades, steps);
                image.setPixelRGBA(x, y, (abgr & 0xFF000000) | swapRedBlue(rgb));
            }
        }
        ResourceLocation id = AppliedHardlightMod.id("recolored_tile/" + name);
        mc.getTextureManager().register(id, new DynamicTexture(image));
        return id;
    }

    private static int swapRedBlue(int color) {
        return (color & 0x00FF00) | ((color >> 16) & 0xFF) | ((color & 0xFF) << 16);
    }

    private static int shade(int rgb, int[] shades, float[] steps) {
        float light = brightness(rgb);
        if (light <= steps[0]) return AHDataReload.mix(0x000000, shades[0], light / steps[0]);
        for (int i = 1; i < shades.length; i++) {
            if (light <= steps[i]) {
                float part = (light - steps[i - 1]) / (steps[i] - steps[i - 1]);
                return AHDataReload.mix(shades[i - 1], shades[i], part);
            }
        }
        return shades[shades.length - 1];
    }

    private static float brightness(int rgb) {
        return 0.299f * ((rgb >> 16) & 0xFF) + 0.587f * ((rgb >> 8) & 0xFF) + 0.114f * (rgb & 0xFF);
    }

    private TileTint() {}
}

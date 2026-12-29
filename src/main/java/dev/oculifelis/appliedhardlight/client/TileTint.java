package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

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
     * Registers a recolored copy of one texture. The same name replaces the texture made before.
     * {@code steps} is the brightness of the four shades in the source picture.
     */
    static Identifier recolored(Identifier source, String name, HardlightTheme theme, float[] steps) {
        int[] shades = {theme.darkColor(), theme.glowColor(), theme.packetTrailColor(), theme.coreColor()};
        Identifier id = AppliedHardlightMod.id("recolored_tile/" + name);
        Minecraft.getInstance().getTextureManager().registerProvider(id, new Provider(source, shades, steps));
        return id;
    }

    /** Loads the source picture in place of a file of its own, and again on every resource reload. */
    private static final class Provider extends TextureProvider2d {
        private final Identifier source;
        private final int[] shades;
        private final float[] steps;

        Provider(Identifier source, int[] shades, float[] steps) {
            this.source = source;
            this.shades = shades;
            this.steps = steps;
        }

        @Override
        public TextureContents prepareState(ResourceManager resourceManager, Identifier identifier) throws IOException {
            TextureContents contents = super.prepareState(resourceManager, source);
            NativeImage image = contents.image();
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int argb = image.getPixel(x, y);
                    image.setPixel(x, y, (argb & 0xFF000000) | shade(argb & 0xFFFFFF, shades, steps));
                }
            }
            return contents;
        }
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

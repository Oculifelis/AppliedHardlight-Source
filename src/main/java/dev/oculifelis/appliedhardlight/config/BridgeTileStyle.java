package dev.oculifelis.appliedhardlight.config;

import java.util.Locale;

/**
 * Pattern drawn on hardlight bridge tiles, picked per Bridge Projector. CLASSIC uses the block model's textures; the others are read
 * by the Bridge Projector renderer from {@code assets/<theme namespace>/textures/bridge_tile/<style>/<theme>.png}
 * (and {@code <theme>_rim.png}), so resource packs can retexture any style or add one for a datapack theme.
 */
public enum BridgeTileStyle {
    /** The original striped field in the theme color. Fluix keeps its own cyan. */
    CLASSIC,
    /** Hex cells in the theme color. */
    HEX,
    /** Scan panels in the theme color. */
    SCAN,
    /** Circuit plate in the theme color. */
    CIRCUIT,
    /** Caution chevrons in the theme color. */
    CHEVRONS,
    /** Starfield in the theme color. */
    STARFIELD,
    /** Woven lattice in the theme color. */
    WEAVE,
    /** Data rain in the theme color. */
    DATA_RAIN,
    /** Light streaks in the theme color. */
    LIGHT_STREAKS,
    /** Pulse pads in the theme color. */
    PULSE_PADS,
    /** Crystal facets in the theme color. */
    CRYSTAL_FACETS,
    /** Rune glyphs in the theme color. */
    RUNE_GLYPHS,
    /** Herringbone parquet in the theme color. */
    HERRINGBONE,
    /** Waveform in the theme color. */
    WAVEFORM,
    /** Braided energy in the theme color. */
    BRAIDED_ENERGY;

    /** Texture folder name under {@code textures/bridge_tile/}. */
    public String folder() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Whether a saved name is one of these patterns. */
    public static boolean isName(String name) {
        for (BridgeTileStyle style : values()) if (style.name().equals(name)) return true;
        return false;
    }
}

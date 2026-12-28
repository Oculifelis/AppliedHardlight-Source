package dev.oculifelis.appliedhardlight.config;

/** How hardlight beams are drawn. Every style takes its colors from the theme of the block that sends the beam. */
public enum BeamStyle {
    /** Two channel lines side by side on a dark strip, with lit runs moving along them. */
    CHANNEL_LINES,
    /** One clean bright ray. */
    CLEAN_RAY,
    /** A solid square rod of light. */
    HARDLIGHT_BLADE
}

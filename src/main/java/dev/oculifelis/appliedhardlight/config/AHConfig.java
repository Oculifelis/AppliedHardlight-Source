package dev.oculifelis.appliedhardlight.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class AHConfig {
    public static final ModConfigSpec SERVER_SPEC;
    public static final ModConfigSpec CLIENT_SPEC;

    public static final ModConfigSpec.IntValue MAX_BEAM_RANGE;
    public static final ModConfigSpec.IntValue MAX_MIRROR_HOPS;
    public static final ModConfigSpec.IntValue MAX_BRIDGE_SPAN;
    public static final ModConfigSpec.IntValue HOLOTABLE_SCAN_RADIUS;
    public static final ModConfigSpec.DoubleValue EMITTER_BASE_POWER;
    public static final ModConfigSpec.DoubleValue EMITTER_POWER_PER_BLOCK;
    public static final ModConfigSpec.DoubleValue BRIDGE_TILE_POWER;
    public static final ModConfigSpec.DoubleValue CRADLE_SPEED_MULTIPLIER;

    public static final ModConfigSpec.IntValue MAX_VISIBLE_PACKETS_PER_BEAM;
    public static final ModConfigSpec.DoubleValue BEAM_BLOOM_INTENSITY;
    public static final ModConfigSpec.BooleanValue ENABLE_ASSEMBLER_ARCS;
    public static final ModConfigSpec.DoubleValue PEDESTAL_TEXT_SCALE;
    public static final ModConfigSpec.EnumValue<DisplayEffect> DISPLAY_EFFECT;
    public static final ModConfigSpec.BooleanValue SHOW_HALO_RINGS;
    public static final ModConfigSpec.BooleanValue SHOW_LINKER_PREVIEW;
    public static final ModConfigSpec.EnumValue<BridgeTileStyle> BRIDGE_TILE_STYLE;

    static {
        ModConfigSpec.Builder server = new ModConfigSpec.Builder();
        server.push("optical_network");
        MAX_BEAM_RANGE = server.comment("Maximum blocks per direct optical beam hop.")
                .defineInRange("maxBeamRange", 32, 4, 128);
        MAX_MIRROR_HOPS = server.comment("Maximum Fluix Mirror bounces per emitter link.")
                .defineInRange("maxMirrorHops", 4, 0, 12);
        EMITTER_BASE_POWER = server.comment("Base idle AE/t for a Hardlight Emitter.")
                .defineInRange("emitterBasePower", 4.0, 0.0, 500.0);
        EMITTER_POWER_PER_BLOCK = server.comment("Extra AE/t per block of active optical beam.")
                .defineInRange("emitterPowerPerBlock", 0.25, 0.0, 50.0);
        server.pop();

        server.push("hardlight_devices");
        MAX_BRIDGE_SPAN = server.comment("Maximum length of a projected Hardlight Bridge or Force-Door.")
                .defineInRange("maxBridgeSpan", 24, 1, 64);
        BRIDGE_TILE_POWER = server.comment("AE/t drawn per active projected Hardlight Tile.")
                .defineInRange("bridgeTilePower", 2.0, 0.0, 100.0);
        HOLOTABLE_SCAN_RADIUS = server.comment("Block radius scanned by the ME Grid Holotable.")
                .defineInRange("holotableScanRadius", 16, 4, 48);
        server.pop();

        server.push("holo_core");
        CRADLE_SPEED_MULTIPLIER = server.comment("Holo-Core crafting speed for adjacent Pattern Providers, compared with a",
                        "Molecular Assembler that holds the same number of Acceleration Cards.")
                .defineInRange("cradleSpeedMultiplier", 1.25, 0.1, 10.0);
        server.pop();
        SERVER_SPEC = server.build();

        ModConfigSpec.Builder client = new ModConfigSpec.Builder();
        client.push("visuals");
        MAX_VISIBLE_PACKETS_PER_BEAM = client.defineInRange("maxVisiblePacketsPerBeam", 6, 1, 24);
        BEAM_BLOOM_INTENSITY = client.defineInRange("beamBloomIntensity", 1.0, 0.1, 2.0);
        ENABLE_ASSEMBLER_ARCS = client.define("enableAssemblerArcs", true);
        PEDESTAL_TEXT_SCALE = client.defineInRange("pedestalTextScale", 1.0, 0.5, 2.0);
        DISPLAY_EFFECT = client.comment("Effect around items shown on the Holo-Pedestal and Holo-Core.",
                        "GLOW: soft light under the item. SPARKLE: small twinkles beside it. NONE: the item alone.")
                .defineEnum("displayEffect", DisplayEffect.GLOW);
        SHOW_HALO_RINGS = client.comment("Show the floating halo rings around hardlight blocks and the crystal above an idle Holo-Core.")
                .define("showHaloRings", false);
        SHOW_LINKER_PREVIEW = client.comment("While a bound Optic Linker is held, show a line to the targeted block",
                        "with its distance and whether a link there would work.")
                .define("showLinkerPreview", true);
        BRIDGE_TILE_STYLE = client.comment("Pattern on hardlight bridge tiles.",
                        "CLASSIC: the original striped field. HEX: hex cells. SCAN: scan panels. CIRCUIT: circuit plate.",
                        "CHEVRONS: caution chevrons. STARFIELD: a field of stars. WEAVE: woven lattice.",
                        "DATA_RAIN: falling data. LIGHT_STREAKS: streaks of light. PULSE_PADS: pulsing pads.",
                        "CRYSTAL_FACETS: crystal facets. RUNE_GLYPHS: rune glyphs. HERRINGBONE: herringbone parquet.",
                        "WAVEFORM: a moving waveform. BRAIDED_ENERGY: braided energy.",
                        "Every pattern except CLASSIC takes the theme color of the Bridge Projector.")
                .defineEnum("bridgeTileStyle", BridgeTileStyle.CLASSIC);
        client.pop();
        CLIENT_SPEC = client.build();
    }

    private AHConfig() {}
}

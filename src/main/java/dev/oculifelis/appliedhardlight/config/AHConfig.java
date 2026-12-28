package dev.oculifelis.appliedhardlight.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.ParsingException;
import com.electronwill.nightconfig.core.io.WritingMode;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Predicate;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.loading.FMLConfig;
import net.minecraftforge.fml.loading.FMLPaths;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;

public final class AHConfig {
    /** Forge's own on/off entries also accept "true" in quotes, then crash when one is read. Here it is a wrong value. */
    private static final Predicate<Object> ON_OFF = value -> value instanceof Boolean;

    public static final ForgeConfigSpec SERVER_SPEC;
    public static final ForgeConfigSpec CLIENT_SPEC;

    /** Feature switches, read once at game start (file appliedhardlight-common.toml). */
    public static final ForgeConfigSpec FEATURES_SPEC;
    public static final String FEATURES_FILE = "appliedhardlight-common.toml";
    public static final ForgeConfigSpec.ConfigValue<Boolean> OPTICAL_NETWORK;
    public static final ForgeConfigSpec.ConfigValue<Boolean> HOLO_CRAFTING;
    public static final ForgeConfigSpec.ConfigValue<Boolean> HARDLIGHT_BRIDGES;
    public static final ForgeConfigSpec.ConfigValue<Boolean> GRID_HOLOTABLE;
    public static final ForgeConfigSpec.ConfigValue<Boolean> PRISM_DYE_CARD;
    public static final ForgeConfigSpec.ConfigValue<Boolean> HOLO_SIGNS;

    public static final ForgeConfigSpec.IntValue MAX_BEAM_RANGE;
    public static final ForgeConfigSpec.IntValue MAX_MIRROR_HOPS;
    public static final ForgeConfigSpec.IntValue MAX_BRIDGE_SPAN;
    public static final ForgeConfigSpec.IntValue HOLOTABLE_SCAN_RADIUS;
    public static final ForgeConfigSpec.DoubleValue EMITTER_BASE_POWER;
    public static final ForgeConfigSpec.DoubleValue EMITTER_POWER_PER_BLOCK;
    public static final ForgeConfigSpec.DoubleValue BRIDGE_TILE_POWER;
    public static final ForgeConfigSpec.DoubleValue CRADLE_SPEED_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue FIELD_CELL_POWER;
    public static final ForgeConfigSpec.IntValue ROOM_SEAL_RANGE;
    public static final ForgeConfigSpec.IntValue ROOM_SEAL_MAX_OPENINGS;

    public static final ForgeConfigSpec.IntValue MAX_VISIBLE_PACKETS_PER_BEAM;
    public static final ForgeConfigSpec.DoubleValue BEAM_BLOOM_INTENSITY;
    public static final ForgeConfigSpec.ConfigValue<Boolean> ENABLE_ASSEMBLER_ARCS;
    public static final ForgeConfigSpec.DoubleValue PEDESTAL_TEXT_SCALE;
    public static final ForgeConfigSpec.EnumValue<DisplayEffect> DISPLAY_EFFECT;
    public static final ForgeConfigSpec.ConfigValue<Boolean> SHOW_HALO_RINGS;
    public static final ForgeConfigSpec.ConfigValue<Boolean> SHOW_LINKER_PREVIEW;
    public static final ForgeConfigSpec.EnumValue<BridgeTileStyle> DEFAULT_BRIDGE_PATTERN;
    public static final ForgeConfigSpec.EnumValue<BeamStyle> BEAM_STYLE;

    static {
        ForgeConfigSpec.Builder features = new ForgeConfigSpec.Builder();
        features.comment("Feature groups. Read once when the game starts, so a change needs a restart.",
                "A switched-off group registers no blocks, items or block entities and runs none of its code.",
                "Its recipes, advancements, loot tables and guide pages are left out too.",
                "A server and every player joining it need the same switches.",
                "The Optic Linker has no switch: it links beams and copies colors for every group.",
                "Color themes, craft overrides and the bridge and beam block tags are datapack JSON,",
                "so datapacks control those and they have no switch here.")
                .push("features");
        OPTICAL_NETWORK = features.comment("Hardlight Optical Emitters, Fluix Relay Mirrors and the ME Flux Conduit Lens.")
                .define("opticalNetwork", true, ON_OFF);
        HOLO_CRAFTING = features.comment("The ME Holo-Core (crafting for Pattern Providers and the job display) and the ME Holo-Pedestal.")
                .define("holoCrafting", true, ON_OFF);
        HARDLIGHT_BRIDGES = features.comment("The ME Hardlight Bridge Projector, its bridge and wall tiles, barrier and room seal modes, wall climbing and wrench turning.")
                .define("hardlightBridges", true, ON_OFF);
        GRID_HOLOTABLE = features.comment("The ME Grid Holotable and its live network map.")
                .define("gridHolotable", true, ON_OFF);
        PRISM_DYE_CARD = features.comment("The Prism Theme Card, which sets the color theme of hardlight blocks.",
                        "With it off, the Optic Linker still copies colors between blocks.")
                .define("prismDyeCard", true, ON_OFF);
        HOLO_SIGNS = features.comment("Holo Signs (single-item signs and joined stock screens) and the Holo Grid Projector.")
                .define("holoSigns", true, ON_OFF);
        features.pop();
        FEATURES_SPEC = features.build();

        ForgeConfigSpec.Builder server = new ForgeConfigSpec.Builder();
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
        MAX_BRIDGE_SPAN = server.comment("Maximum length of a projected Hardlight Bridge.")
                .defineInRange("maxBridgeSpan", 24, 1, 64);
        BRIDGE_TILE_POWER = server.comment("AE/t drawn per active projected Hardlight Tile.")
                .defineInRange("bridgeTilePower", 2.0, 0.0, 100.0);
        HOLOTABLE_SCAN_RADIUS = server.comment("Block radius scanned by the ME Grid Holotable.")
                .defineInRange("holotableScanRadius", 16, 4, HoloBounds.MAX_MAP_RADIUS);
        server.pop();

        server.push("hardlight_barrier");
        FIELD_CELL_POWER = server.comment("AE/t drawn per active barrier or room seal field cell of a Bridge Projector.")
                .defineInRange("fieldCellPower", 1.0, 0.0, 100.0);
        ROOM_SEAL_RANGE = server.comment("How far a Bridge Projector in room seal mode searches for openings, in blocks.")
                .defineInRange("roomSealRange", 64, 4, 64);
        ROOM_SEAL_MAX_OPENINGS = server.comment("Most field cells one room seal fills.")
                .defineInRange("roomSealMaxOpenings", 256, 1, 1024);
        server.pop();

        server.push("holo_core");
        CRADLE_SPEED_MULTIPLIER = server.comment("Holo-Core crafting speed for adjacent Pattern Providers, compared with a",
                        "Molecular Assembler that holds the same number of Acceleration Cards.")
                .defineInRange("cradleSpeedMultiplier", 1.25, 0.1, 10.0);
        server.pop();

        server.push("bridge");
        DEFAULT_BRIDGE_PATTERN = server.comment("Pattern a newly placed Bridge Projector starts with. Each projector's window changes its own.",
                        "CLASSIC: the original striped field. HEX: hex cells. SCAN: scan panels. CIRCUIT: circuit plate.",
                        "CHEVRONS: caution chevrons. STARFIELD: a field of stars. WEAVE: woven lattice.",
                        "DATA_RAIN: falling data. LIGHT_STREAKS: streaks of light. PULSE_PADS: pulsing pads.",
                        "CRYSTAL_FACETS: crystal facets. RUNE_GLYPHS: rune glyphs. HERRINGBONE: herringbone parquet.",
                        "WAVEFORM: a moving waveform. BRAIDED_ENERGY: braided energy.",
                        "Every pattern takes the theme color of the Bridge Projector.")
                .defineEnum("defaultBridgePattern", BridgeTileStyle.CLASSIC);
        server.pop();

        server.push("beams");
        BEAM_STYLE = server.comment("Look of optical beams and of the beams around a Holo-Core, the same for every player.",
                        "CHANNEL_LINES: two channel lines with light running along them. CLEAN_RAY: one bright ray.",
                        "HARDLIGHT_BLADE: a square rod of light. Every look takes its colors from the color theme.")
                .defineEnum("beamStyle", BeamStyle.CHANNEL_LINES);
        server.pop();
        SERVER_SPEC = server.build();

        ForgeConfigSpec.Builder client = new ForgeConfigSpec.Builder();
        client.push("visuals");
        MAX_VISIBLE_PACKETS_PER_BEAM = client.comment("Most item packets drawn flying along one optical beam at a time.")
                .defineInRange("maxVisiblePacketsPerBeam", 6, 1, 24);
        BEAM_BLOOM_INTENSITY = client.comment("How bright optical beams glow and how many sparks hardlight blocks give off.")
                .defineInRange("beamBloomIntensity", 1.0, 0.1, 2.0);
        ENABLE_ASSEMBLER_ARCS = client.comment("Draw light pixels flying from Molecular Assemblers to a Holo-Core while it shows a job.")
                .define("enableAssemblerArcs", true, ON_OFF);
        PEDESTAL_TEXT_SCALE = client.comment("Size of the stock count text above a Holo-Pedestal.")
                .defineInRange("pedestalTextScale", 1.0, 0.5, HoloBounds.MAX_PEDESTAL_TEXT);
        DISPLAY_EFFECT = client.comment("Effect around items shown on the Holo-Pedestal and Holo-Core.",
                        "GLOW: soft light under the item. SPARKLE: small twinkles beside it. NONE: the item alone.")
                .defineEnum("displayEffect", DisplayEffect.GLOW);
        SHOW_HALO_RINGS = client.comment("Show the floating halo rings around hardlight blocks and the crystal above an idle Holo-Core.")
                .define("showHaloRings", false, ON_OFF);
        SHOW_LINKER_PREVIEW = client.comment("While a bound Optic Linker is held, show a line to the targeted block",
                        "with its distance and whether a link there would work.")
                .define("showLinkerPreview", true, ON_OFF);
        client.pop();
        CLIENT_SPEC = client.build();
    }

    /** Reads appliedhardlight-common.toml. */
    public static void loadFeatures() {
        load(FEATURES_SPEC, FMLPaths.CONFIGDIR.get().resolve(FEATURES_FILE),
                FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath()).resolve(FEATURES_FILE));
    }

    /**
     * Reads a config the way Forge does its own: a missing file is copied from the pack's default configs or written with
     * the defaults, missing or wrong entries are put right, and a file that cannot be read is kept as .bak and written anew.
     */
    public static void load(ForgeConfigSpec spec, Path path, Path packDefault) {
        try {
            if (Files.notExists(path) && Files.exists(packDefault)) Files.copy(packDefault, path);
            try {
                read(spec, path);
            } catch (ParsingException e) {
                Path backup = path.resolveSibling(path.getFileName() + ".bak");
                AppliedHardlightMod.LOGGER.error("{} cannot be read. It is kept as {} and written anew with the defaults",
                        path, backup.getFileName(), e);
                Files.move(path, backup, StandardCopyOption.REPLACE_EXISTING);
                read(spec, path);
            }
        } catch (IOException | RuntimeException e) {
            AppliedHardlightMod.LOGGER.error("Could not read or write {}", path, e);
        }
    }

    private static void read(ForgeConfigSpec spec, Path path) {
        try (CommentedFileConfig file = CommentedFileConfig.builder(path)
                .sync().preserveInsertionOrder().writingMode(WritingMode.REPLACE).build()) {
            file.load();
            spec.setConfig(file);
        }
    }

    private AHConfig() {}
}

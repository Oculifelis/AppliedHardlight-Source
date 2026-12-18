package dev.oculifelis.appliedhardlight.config;

import java.util.Locale;
import java.util.Optional;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The feature groups from appliedhardlight-common.toml. The file is a startup config, so it is read before any
 * registration and every switch is fixed for the whole run.
 */
public enum AHFeatures {
    OPTICAL_NETWORK("optical_network", AHConfig.OPTICAL_NETWORK),
    HOLO_CRAFTING("holo_crafting", AHConfig.HOLO_CRAFTING),
    HARDLIGHT_BRIDGES("hardlight_bridges", AHConfig.HARDLIGHT_BRIDGES),
    GRID_HOLOTABLE("grid_holotable", AHConfig.GRID_HOLOTABLE),
    PRISM_DYE_CARD("prism_dye_card", AHConfig.PRISM_DYE_CARD),
    HARDLIGHT_BARRIERS("hardlight_barriers", AHConfig.HARDLIGHT_BARRIERS),
    HOLO_SIGNS("holo_signs", AHConfig.HOLO_SIGNS);

    private final String key;
    private final ModConfigSpec.BooleanValue value;

    AHFeatures(String key, ModConfigSpec.BooleanValue value) {
        this.key = key;
        this.value = value;
    }

    /** The name used by the {@code appliedhardlight:feature} data condition. */
    public String key() {
        return this.key;
    }

    /** Whether the group is on. Falls back to the default if the file has not been read (never off by accident). */
    public boolean on() {
        try {
            return this.value.get();
        } catch (IllegalStateException notLoaded) {
            return this.value.getDefault();
        }
    }

    public static boolean allOn() {
        for (AHFeatures f : values()) if (!f.on()) return false;
        return true;
    }

    public static Optional<AHFeatures> byKey(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        for (AHFeatures f : values()) if (f.key.equals(k)) return Optional.of(f);
        return Optional.empty();
    }
}

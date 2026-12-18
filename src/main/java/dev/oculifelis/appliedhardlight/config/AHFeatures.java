package dev.oculifelis.appliedhardlight.config;

import java.util.Locale;
import java.util.Optional;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

/**
 * The feature groups from appliedhardlight-common.toml. The file is a startup config, so it is read before any
 * registration and every switch is fixed for the whole run.
 */
public enum AHFeatures {
    OPTICAL_NETWORK("optical_network", AHConfig.OPTICAL_NETWORK, null, true),
    HOLO_CRAFTING("holo_crafting", AHConfig.HOLO_CRAFTING, null, true),
    HARDLIGHT_BRIDGES("hardlight_bridges", AHConfig.HARDLIGHT_BRIDGES, null, true),
    GRID_HOLOTABLE("grid_holotable", AHConfig.GRID_HOLOTABLE, null, true),
    PRISM_DYE_CARD("prism_dye_card", AHConfig.PRISM_DYE_CARD, null, true),
    HARDLIGHT_BARRIERS("hardlight_barriers", AHConfig.HARDLIGHT_BARRIERS, null, true),
    HOLO_SIGNS("holo_signs", AHConfig.HOLO_SIGNS, null, true),
    /** Compat group: on only while its switch is on and Applied Thaumaturge is installed. Adds no blocks or guide pages. */
    APPLIED_THAUMATURGE_COMPAT("applied_thaumaturge_compat", AHConfig.APPLIED_THAUMATURGE_COMPAT, "appliedthaumaturge", false);

    private final String key;
    private final ModConfigSpec.BooleanValue value;
    @Nullable private final String requiredMod;
    private final boolean guidePack;

    AHFeatures(String key, ModConfigSpec.BooleanValue value, @Nullable String requiredMod, boolean guidePack) {
        this.key = key;
        this.value = value;
        this.requiredMod = requiredMod;
        this.guidePack = guidePack;
    }

    /** The name used by the {@code appliedhardlight:feature} data condition. */
    public String key() {
        return this.key;
    }

    /** Whether the group has a built-in pack that hides its guide pages while it is off. */
    public boolean hasGuidePack() {
        return this.guidePack;
    }

    /** The switch alone, without the installed-mod check. */
    public boolean switchedOn() {
        try {
            return this.value.get();
        } catch (IllegalStateException notLoaded) {
            return this.value.getDefault();
        }
    }

    /**
     * Whether the group is on. Falls back to the default if the file has not been read (never off by accident).
     * A compat group is also off while the mod it supports is missing.
     */
    public boolean on() {
        if (this.requiredMod != null) {
            ModList mods = ModList.get();
            if (mods == null || !mods.isLoaded(this.requiredMod)) return false;
        }
        return switchedOn();
    }

    public static boolean allOn() {
        for (AHFeatures f : values()) if (f.requiredMod == null && !f.on()) return false;
        return true;
    }

    public static Optional<AHFeatures> byKey(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        for (AHFeatures f : values()) if (f.key.equals(k)) return Optional.of(f);
        return Optional.empty();
    }
}

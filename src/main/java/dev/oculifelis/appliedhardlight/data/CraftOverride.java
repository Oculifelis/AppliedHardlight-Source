package dev.oculifelis.appliedhardlight.data;

import net.minecraft.resources.Identifier;

public record CraftOverride(
        Identifier itemId,
        float scale,
        Identifier themeId,
        boolean extraBeamArcs,
        String completionBurst
) {
    /** completion_burst value that draws the larger completion burst; anything else draws the normal one. */
    public static final String BURST_EPIC = "epic";

    public static final CraftOverride DEFAULT = new CraftOverride(
            Identifier.withDefaultNamespace("air"), 1.0f, null, false, "normal");
}

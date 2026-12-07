package dev.oculifelis.appliedhardlight.data;

import net.minecraft.resources.ResourceLocation;

public record CraftOverride(
        ResourceLocation itemId,
        float scale,
        ResourceLocation themeId,
        boolean extraBeamArcs,
        String completionBurst
) {
    /** completion_burst value that draws the larger completion burst; anything else draws the normal one. */
    public static final String BURST_EPIC = "epic";

    public static final CraftOverride DEFAULT = new CraftOverride(
            ResourceLocation.withDefaultNamespace("air"), 1.0f, null, false, "normal");
}

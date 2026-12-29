package dev.oculifelis.appliedhardlight.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AHDataReload {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    // Swapped whole on reload or sync so render-thread readers never see a half-filled map.
    private static volatile Map<ResourceLocation, HardlightTheme> THEME_MAP = builtInThemes();
    private static volatile Map<ResourceLocation, CraftOverride> OVERRIDE_MAP = Map.of();

    private static Map<ResourceLocation, HardlightTheme> builtInThemes() {
        Map<ResourceLocation, HardlightTheme> map = new LinkedHashMap<>();
        map.put(HardlightTheme.DEFAULT_ID, HardlightTheme.FLUIX);
        return map;
    }

    /**
     * Reads the color tables first, in the order of their entries, then the single theme files. A single file with the
     * same id replaces the shades from a table and keeps its place in the order.
     */
    static Map<ResourceLocation, HardlightTheme> readThemes(Map<ResourceLocation, JsonElement> objects) {
        Map<ResourceLocation, HardlightTheme> themes = new LinkedHashMap<>();
        List<ResourceLocation> files = new ArrayList<>(objects.keySet());
        Collections.sort(files);
        List<ResourceLocation> singles = new ArrayList<>();
        for (ResourceLocation file : files) {
            if (!(objects.get(file) instanceof JsonObject obj) || !obj.has("colors")) {
                singles.add(file);
                continue;
            }
            try {
                for (var color : GsonHelper.getAsJsonObject(obj, "colors").entrySet()) {
                    readTheme(themes, file.withPath(color.getKey()), color.getValue());
                }
            } catch (Exception e) {
                AppliedHardlightMod.LOGGER.warn("Skipping the rest of the Applied Hardlight color table {}: {}", file, e.getMessage());
            }
        }
        for (ResourceLocation file : singles) readTheme(themes, file, objects.get(file));
        themes.putIfAbsent(HardlightTheme.DEFAULT_ID, HardlightTheme.FLUIX);
        return themes;
    }

    private static void readTheme(Map<ResourceLocation, HardlightTheme> themes, ResourceLocation id, JsonElement json) {
        try {
            JsonObject obj = GsonHelper.convertToJsonObject(json, "theme");
            int glow = parseHex(GsonHelper.getAsString(obj, "glow_color", "#7A5CFF"), 0x7A5CFF);
            int trail = parseHex(GsonHelper.getAsString(obj, "packet_trail_color", "#B388FF"), glow);
            float speed = GsonHelper.getAsFloat(obj, "scanline_speed", 1.0f);
            boolean shades = obj.has("dark_color");
            int dark = shades ? parseHex(GsonHelper.getAsString(obj, "dark_color"), mix(glow, 0x000000, 0.35f)) : mix(glow, 0x000000, 0.35f);
            int coreFallback = shades ? mix(trail, 0xFFFFFF, 0.75f) : 0xE6FFFF;
            int core = obj.has("core_color") ? parseHex(GsonHelper.getAsString(obj, "core_color"), coreFallback) : coreFallback;
            themes.put(id, new HardlightTheme(id, core, glow, speed, trail, dark));
        } catch (Exception e) {
            AppliedHardlightMod.LOGGER.warn("Skipping invalid Applied Hardlight theme {}: {}", id, e.getMessage());
        }
    }

    /** Moves each channel of {@code from} the given part of the way to {@code to}. */
    public static int mix(int from, int to, float part) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = (from >> shift) & 0xFF;
            int b = (to >> shift) & 0xFF;
            out |= Math.round(a + (b - a) * part) << shift;
        }
        return out;
    }

    public static final SimpleJsonResourceReloadListener THEMES = new SimpleJsonResourceReloadListener(GSON, "appliedhardlight/themes") {
        @Override
        protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager manager, ProfilerFiller profiler) {
            THEME_MAP = readThemes(objects);
        }
    };

    public static final SimpleJsonResourceReloadListener CRAFT_OVERRIDES = new SimpleJsonResourceReloadListener(GSON, "appliedhardlight/craft_overrides") {
        @Override
        protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager manager, ProfilerFiller profiler) {
            Map<ResourceLocation, CraftOverride> overrides = new LinkedHashMap<>();
            for (var entry : objects.entrySet()) {
                try {
                    JsonObject obj = GsonHelper.convertToJsonObject(entry.getValue(), "craft_override");
                    ResourceLocation itemId = ResourceLocation.parse(GsonHelper.getAsString(obj, "item"));
                    float scale = GsonHelper.getAsFloat(obj, "scale", 1.0f);
                    ResourceLocation themeId = obj.has("theme")
                            ? parseThemeId(GsonHelper.getAsString(obj, "theme"))
                            : null;
                    boolean extraArcs = GsonHelper.getAsBoolean(obj, "extra_beam_arcs", false);
                    String burst = GsonHelper.getAsString(obj, "completion_burst", "normal");
                    overrides.put(itemId, new CraftOverride(itemId, scale, themeId, extraArcs, burst));
                } catch (Exception e) {
                    AppliedHardlightMod.LOGGER.warn("Skipping invalid craft override {}: {}", entry.getKey(), e.getMessage());
                }
            }
            OVERRIDE_MAP = overrides;
        }
    };

    private static ResourceLocation parseThemeId(String raw) {
        return raw.contains(":") ? ResourceLocation.parse(raw) : AppliedHardlightMod.id(raw);
    }

    private static int parseHex(String hex, int fallback) {
        try {
            String clean = hex.startsWith("#") ? hex.substring(1) : hex;
            return Integer.parseInt(clean, 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Migrate only retired built-ins. A pack can still supply a theme under its original id. */
    public static ResourceLocation savedThemeId(ResourceLocation id) {
        if (id == null || !AppliedHardlightMod.MOD_ID.equals(id.getNamespace()) || THEME_MAP.containsKey(id)) return id;
        return switch (id.getPath()) {
            case "certus" -> AppliedHardlightMod.id("light_blue");
            case "emerald" -> AppliedHardlightMod.id("green");
            case "amber" -> AppliedHardlightMod.id("orange");
            case "crimson" -> AppliedHardlightMod.id("red");
            case "pearl" -> AppliedHardlightMod.id("white");
            default -> id;
        };
    }

    public static HardlightTheme getTheme(ResourceLocation id) {
        if (id == null) return HardlightTheme.FLUIX;
        return THEME_MAP.getOrDefault(id, HardlightTheme.FLUIX);
    }

    public static List<ResourceLocation> getAllThemeIds() {
        return Collections.unmodifiableList(new ArrayList<>(THEME_MAP.keySet()));
    }

    /** Steps through the loaded themes, forwards or backwards, wrapping round. */
    public static ResourceLocation stepTheme(ResourceLocation current, int step) {
        List<ResourceLocation> ids = getAllThemeIds();
        if (ids.isEmpty()) return HardlightTheme.DEFAULT_ID;
        int idx = ids.indexOf(current);
        if (idx < 0) idx = step > 0 ? -1 : 0;
        return ids.get(Math.floorMod(idx + step, ids.size()));
    }

    public static ResourceLocation nextTheme(ResourceLocation current) {
        List<ResourceLocation> ids = getAllThemeIds();
        if (ids.isEmpty()) return HardlightTheme.DEFAULT_ID;
        int idx = ids.indexOf(current);
        return ids.get((idx + 1) % ids.size());
    }

    public static CraftOverride getCraftOverride(Item item) {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        return OVERRIDE_MAP.getOrDefault(key, CraftOverride.DEFAULT);
    }

    /** Every loaded theme in cycle order, which is also the order in the Prism Theme Card's window. Sent to clients on join and reload. */
    public static List<HardlightTheme> allThemes() {
        return List.copyOf(THEME_MAP.values());
    }

    public static List<CraftOverride> allCraftOverrides() {
        return List.copyOf(OVERRIDE_MAP.values());
    }

    /** Replaces the client copy with the server's data. A client on a remote server never runs the server reload listeners. */
    public static void applySynced(List<HardlightTheme> themes, List<CraftOverride> overrides) {
        Map<ResourceLocation, HardlightTheme> t = new LinkedHashMap<>();
        for (HardlightTheme theme : themes) t.put(theme.id(), theme);
        if (t.isEmpty()) t = builtInThemes();
        Map<ResourceLocation, CraftOverride> o = new LinkedHashMap<>();
        for (CraftOverride ov : overrides) o.put(ov.itemId(), ov);
        THEME_MAP = t;
        OVERRIDE_MAP = o;
    }

    private AHDataReload() {}
}

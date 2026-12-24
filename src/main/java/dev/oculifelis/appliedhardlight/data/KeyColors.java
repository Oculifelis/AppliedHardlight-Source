package dev.oculifelis.appliedhardlight.data;

import appeng.api.stacks.AEKey;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * Datapack colors for ME stack types that are not items, from {@code data/<ns>/appliedhardlight/key_colors/*.json}:
 * {@code {"key_type": "appliedthaumaturge:essentia", "feature": "applied_thaumaturge_compat", "colors": {"thaumaturge:ignis": "#FF5A01"}}}.
 * Each entry tints beam packets, Holo-Pedestal columns, Flux Conduit Lens pulses and Holo-Core arcs for that key.
 * A file naming a feature group loads only while that group is on. Later packs add to or replace earlier entries.
 */
public final class KeyColors {
    public static final int NONE = -1;
    private static final String FOLDER = "appliedhardlight/key_colors";

    // key type id -> key id -> rgb; swapped whole on reload.
    private static volatile Map<Identifier, Map<Identifier, Integer>> COLORS = Map.of();

    private KeyColors() {}

    static void reload(ResourceManager manager) {
        Map<Identifier, Map<Identifier, Integer>> out = new HashMap<>();
        manager.listResources(FOLDER, id -> id.getPath().endsWith(".json")).forEach((file, res) -> {
            try (Reader in = res.openAsReader()) {
                JsonObject obj = JsonParser.parseReader(in).getAsJsonObject();
                if (obj.has("feature")) {
                    String feature = GsonHelper.getAsString(obj, "feature");
                    if (!AHFeatures.byKey(feature).map(AHFeatures::on).orElse(false)) return;
                }
                Identifier type = Identifier.parse(GsonHelper.getAsString(obj, "key_type"));
                Map<Identifier, Integer> table = out.computeIfAbsent(type, t -> new HashMap<>());
                for (Map.Entry<String, JsonElement> e : GsonHelper.getAsJsonObject(obj, "colors").entrySet()) {
                    int rgb = parseHex(e.getValue().getAsString());
                    if (rgb != NONE) table.put(Identifier.parse(e.getKey()), rgb);
                }
            } catch (Exception e) {
                AppliedHardlightMod.LOGGER.warn("Skipping invalid key color table {}: {}", file, e.getMessage());
            }
        });
        Map<Identifier, Map<Identifier, Integer>> frozen = new HashMap<>();
        out.forEach((k, v) -> frozen.put(k, Map.copyOf(v)));
        COLORS = Map.copyOf(frozen);
    }

    /** The datapack color for this key as 0xRRGGBB, or {@link #NONE}. */
    public static int tint(@Nullable AEKey key) {
        if (key == null) return NONE;
        Map<Identifier, Integer> table = COLORS.get(key.getType().getId());
        if (table == null) return NONE;
        Integer rgb = table.get(key.getId());
        return rgb == null ? NONE : rgb;
    }

    /** The datapack color for a key id of a given type, or {@link #NONE}. */
    public static int tint(Identifier keyType, Identifier keyId) {
        Map<Identifier, Integer> table = COLORS.get(keyType);
        if (table == null) return NONE;
        Integer rgb = table.get(keyId);
        return rgb == null ? NONE : rgb;
    }

    public static int size(Identifier keyType) {
        Map<Identifier, Integer> table = COLORS.get(keyType);
        return table == null ? 0 : table.size();
    }

    private static int parseHex(String hex) {
        try {
            String clean = hex.startsWith("#") ? hex.substring(1) : hex;
            return Integer.parseInt(clean, 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return NONE;
        }
    }
}

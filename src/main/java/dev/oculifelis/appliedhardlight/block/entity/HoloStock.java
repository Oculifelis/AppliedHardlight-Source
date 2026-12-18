package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.networking.IGrid;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Stock lines shown by Holo Signs and the Holo Grid Projector: a stack type and how much the network holds. */
public final class HoloStock {
    private HoloStock() {}

    public record Line(AEKey key, long amount) {}

    /** The most-stocked stack types in the network, largest first, ties by id so the order holds still. */
    public static List<Line> top(IGrid grid, int max) {
        KeyCounter inv = grid.getStorageService().getCachedInventory();
        List<Line> all = new ArrayList<>();
        for (var e : inv) {
            if (e.getLongValue() > 0) all.add(new Line(e.getKey(), e.getLongValue()));
        }
        all.sort(Comparator.comparingLong(Line::amount).reversed().thenComparing(l -> l.key().getId().toString()));
        return all.size() > max ? new ArrayList<>(all.subList(0, max)) : all;
    }

    /** Current amounts of the given stack types, in the given order. */
    public static List<Line> amounts(IGrid grid, List<AEKey> keys) {
        KeyCounter inv = grid.getStorageService().getCachedInventory();
        List<Line> out = new ArrayList<>(keys.size());
        for (AEKey k : keys) out.add(new Line(k, inv.get(k)));
        return out;
    }

    public static boolean same(List<Line> a, List<Line> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).amount() != b.get(i).amount() || !Objects.equals(a.get(i).key(), b.get(i).key())) return false;
        }
        return true;
    }

    private static final Codec<Line> LINE_CODEC = RecordCodecBuilder.create(i -> i.group(
            AEKey.CODEC.fieldOf("Key").forGetter(Line::key),
            Codec.LONG.fieldOf("Amount").forGetter(Line::amount)).apply(i, Line::new));

    public static void save(ValueOutput output, String name, List<Line> lines) {
        output.store(name, LINE_CODEC.listOf(), lines);
    }

    public static List<Line> load(ValueInput input, String name) {
        return new ArrayList<>(input.read(name, LINE_CODEC.listOf()).orElse(List.of()));
    }

    public static String format(long v) {
        if (v >= 1_000_000_000L) return String.format("%.1fG", v / 1_000_000_000.0);
        if (v >= 1_000_000) return String.format("%.1fM", v / 1_000_000.0);
        if (v >= 10_000) return String.format("%.1fk", v / 1_000.0);
        return Long.toString(v);
    }
}

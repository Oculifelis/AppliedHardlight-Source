package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.networking.IGrid;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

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

    public static ListTag save(List<Line> lines, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Line l : lines) {
            CompoundTag t = new CompoundTag();
            t.put("Key", l.key().toTagGeneric(registries));
            t.putLong("Amount", l.amount());
            list.add(t);
        }
        return list;
    }

    public static List<Line> load(CompoundTag tag, String name, HolderLookup.Provider registries) {
        List<Line> out = new ArrayList<>();
        ListTag list = tag.getList(name, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            AEKey key = AEKey.fromTagGeneric(registries, t.getCompound("Key"));
            if (key != null) out.add(new Line(key, t.getLong("Amount")));
        }
        return out;
    }

    public static String format(long v) {
        if (v >= 1_000_000_000L) return String.format("%.1fG", v / 1_000_000_000.0);
        if (v >= 1_000_000) return String.format("%.1fM", v / 1_000_000.0);
        if (v >= 10_000) return String.format("%.1fk", v / 1_000.0);
        return Long.toString(v);
    }
}

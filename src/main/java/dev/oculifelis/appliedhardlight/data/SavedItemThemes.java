package dev.oculifelis.appliedhardlight.data;

import appeng.api.implementations.items.IMemoryCard;
import appeng.api.stacks.AEKeyType;
import appeng.api.storage.cells.IBasicCellItem;
import appeng.crafting.pattern.EncodedPatternItem;
import appeng.items.misc.WrappedGenericStack;
import dev.oculifelis.appliedhardlight.item.OpticLinkerItem;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** Only follow item slots in known saved formats. AE2 may own the input, so copy only on change. */
public final class SavedItemThemes {
    private static final List<String> PATTERN_SLOTS = List.of("in", "out", "template", "base", "addition");

    private SavedItemThemes() {}

    /** Vanilla stacks, AE2 item keys and generic item stacks all store the item id beside its tag. */
    public static CompoundTag readKey(CompoundTag key) {
        if (key == null || !(key.get("tag") instanceof CompoundTag tag)) return key;
        if (key.contains("#c") && !AEKeyType.items().getId().toString().equals(key.getString("#c"))) return key;
        ResourceLocation id = ResourceLocation.tryParse(key.getString("id"));
        if (id == null) return key;
        return replace(key, "tag", readTag(BuiltInRegistries.ITEM.get(id), tag));
    }

    public static CompoundTag readTag(Item item, CompoundTag tag) {
        if (item instanceof PrismDyeCardItem || item instanceof OpticLinkerItem) {
            return AHDataComponents.migrateTheme(tag, AHDataComponents.THEME_ID);
        }
        if (item instanceof IMemoryCard && tag.get("Data") instanceof CompoundTag data) {
            var settings = AHDataComponents.migrateTheme(data, AHDataComponents.EXPORTED_THEME);
            return replace(tag, "Data", readSlot(settings, "config"));
        }
        if (item instanceof WrappedGenericStack) return readKey(tag);
        if (item instanceof EncodedPatternItem) {
            // Crafting and processing store lists. Stonecutting and smithing store single keys.
            for (String slot : PATTERN_SLOTS) tag = readSlot(tag, slot);
        }
        if (item instanceof IBasicCellItem) {
            tag = readSlot(tag, "list");
            var cell = readSlot(tag, "keys");
            if (cell != tag) mergeCellAmounts(cell);
            return cell;
        }
        return tag;
    }

    private static CompoundTag readSlot(CompoundTag parent, String name) {
        Tag slot = parent.get(name);
        if (slot instanceof CompoundTag key) return replace(parent, name, readKey(key));
        if (!(slot instanceof ListTag keys) || keys.getElementType() != Tag.TAG_COMPOUND) return parent;
        ListTag result = keys;
        for (int i = 0; i < keys.size(); i++) {
            var key = keys.getCompound(i);
            var migrated = readKey(key);
            if (migrated != key) {
                if (result == keys) result = keys.copy();
                result.set(i, migrated);
            }
        }
        return replace(parent, name, result);
    }

    private static CompoundTag replace(CompoundTag parent, String name, Tag value) {
        if (parent.get(name) == value) return parent;
        var copy = parent.copy();
        copy.put(name, value);
        return copy;
    }

    /** BasicCellInventory loads keys with put, so a cell holding both colors would lose one count. */
    private static void mergeCellAmounts(CompoundTag cell) {
        ListTag keys = cell.getList("keys", Tag.TAG_COMPOUND);
        long[] amounts = cell.getLongArray("amts");
        if (keys.size() != amounts.length) return;
        for (int i = keys.size() - 1; i > 0; i--) {
            int first = keys.indexOf(keys.get(i));
            if (first == i) continue;
            amounts[first] += amounts[i];
            keys.remove(i);
            System.arraycopy(amounts, i + 1, amounts, i, keys.size() - i);
        }
        if (keys.size() != amounts.length) cell.putLongArray("amts", Arrays.copyOf(amounts, keys.size()));
    }
}

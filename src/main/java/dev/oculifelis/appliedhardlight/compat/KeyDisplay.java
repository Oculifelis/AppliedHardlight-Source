package dev.oculifelis.appliedhardlight.compat;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.items.misc.WrappedGenericStack;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Any ME stack type (items, fluids, or an add-on's own type such as essentia) as one display stack. Items stay
 * themselves; every other key rides in AE2's wrapped generic stack, which saves and syncs like an item.
 */
public final class KeyDisplay {
    private KeyDisplay() {}

    public static ItemStack displayStack(@Nullable AEKey key) {
        if (key == null) return ItemStack.EMPTY;
        if (key instanceof AEItemKey item) return item.toStack(1);
        return WrappedGenericStack.wrap(key, 1);
    }

    @Nullable
    public static AEKey keyOf(ItemStack display) {
        if (display.isEmpty()) return null;
        if (display.getItem() instanceof WrappedGenericStack wrapped) return wrapped.unwrapWhat(display);
        return AEItemKey.of(display);
    }

    /** The key inside a wrapped display stack, or null for a plain item. */
    @Nullable
    public static AEKey wrappedKey(ItemStack display) {
        if (!display.isEmpty() && display.getItem() instanceof WrappedGenericStack wrapped) return wrapped.unwrapWhat(display);
        return null;
    }
}

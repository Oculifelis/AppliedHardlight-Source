package dev.oculifelis.appliedhardlight.mixin;

import dev.oculifelis.appliedhardlight.data.SavedItemThemes;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Both ItemStack.of and the stack codec load saved items, including AE2's own cards and patterns. */
@Mixin(value = ItemStack.class, remap = false)
public class ItemStackMixin {
    @Inject(method = {"<init>(Lnet/minecraft/nbt/CompoundTag;)V",
            "<init>(Lnet/minecraft/world/level/ItemLike;ILjava/util/Optional;)V"},
            at = @At("RETURN"), require = 0, remap = false)
    private void appliedhardlight$readStack(CallbackInfo ci) {
        ItemStack stack = (ItemStack) (Object) this;
        var tag = stack.getTag();
        if (tag == null) return;
        var migrated = SavedItemThemes.readTag(stack.getItem(), tag);
        if (migrated != tag) stack.setTag(migrated);
    }
}

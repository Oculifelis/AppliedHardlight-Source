package dev.oculifelis.appliedhardlight.mixin;

import appeng.api.stacks.AEItemKey;
import dev.oculifelis.appliedhardlight.data.SavedItemThemes;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** AE2 loads the tag directly and interns it before it ever creates an ItemStack. */
@Mixin(value = AEItemKey.class, remap = false)
public class AEItemKeyMixin {
    @ModifyVariable(method = "fromTag", at = @At("HEAD"), argsOnly = true, require = 0, remap = false)
    private static CompoundTag appliedhardlight$readKey(CompoundTag saved) {
        return SavedItemThemes.readKey(saved);
    }
}

package dev.oculifelis.appliedhardlight.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How many crafts of one pattern a running crafting job has left. */
@Mixin(targets = "appeng.crafting.execution.ExecutingCraftingJob$TaskProgress", remap = false)
public interface TaskProgressAccessor {
    @Accessor(value = "value", remap = false)
    long appliedhardlight$getLeft();

    @Accessor(value = "value", remap = false)
    void appliedhardlight$setLeft(long left);
}

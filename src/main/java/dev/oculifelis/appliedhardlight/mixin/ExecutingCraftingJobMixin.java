package dev.oculifelis.appliedhardlight.mixin;

import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Two patterns saved in a running job can read as the same pattern once their card colors are replaced.
 * AE2 keeps only the last one, so carry the crafts of the earlier one over. Only the loading constructor calls put.
 */
@Mixin(targets = "appeng.crafting.execution.ExecutingCraftingJob", remap = false)
public class ExecutingCraftingJobMixin {
    @Shadow(remap = false) @Final private Map<?, ?> tasks;

    @ModifyArg(method = "<init>*", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", remap = false),
            index = 1, require = 0, remap = false)
    private Object appliedhardlight$addEqualPatterns(Object pattern, Object progress) {
        if (tasks.get(pattern) instanceof TaskProgressAccessor earlier && progress instanceof TaskProgressAccessor loaded) {
            loaded.appliedhardlight$setLeft(loaded.appliedhardlight$getLeft() + earlier.appliedhardlight$getLeft());
        }
        return progress;
    }
}

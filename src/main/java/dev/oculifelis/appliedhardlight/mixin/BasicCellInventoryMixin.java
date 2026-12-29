package dev.oculifelis.appliedhardlight.mixin;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.me.cells.BasicCellInventory;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A saved cell can list a removed card color and the color that replaced it, which now read as the same key.
 * AE2 keeps the last amount it sees for a key, so add them up before it counts or loads the list.
 */
@Mixin(value = BasicCellInventory.class, remap = false)
public class BasicCellInventoryMixin {
    @ModifyReturnValue(method = "getStoredStacks", at = @At("RETURN"), require = 0)
    private List<GenericStack> appliedhardlight$addEqualKeys(List<GenericStack> saved) {
        Map<AEKey, Long> amounts = new LinkedHashMap<>();
        for (GenericStack stack : saved) amounts.merge(stack.what(), stack.amount(), Long::sum);
        if (amounts.size() == saved.size()) return saved;
        List<GenericStack> merged = new ArrayList<>(amounts.size());
        amounts.forEach((what, amount) -> merged.add(new GenericStack(what, amount)));
        return merged;
    }
}

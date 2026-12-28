package dev.oculifelis.appliedhardlight.mixin;

import appeng.api.util.AEColor;
import appeng.items.tools.powered.ColorApplicatorItem;
import dev.oculifelis.appliedhardlight.block.entity.AbstractHardlightGridBE;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * AE2 spends dye and power on a colorable block even when the block turns the color down. With the Prism Theme Card
 * group off, Hardlight blocks are not paintable, so the applicator has to see them as plain blocks. A click event can't
 * do this: dispensers use the applicator too and fire none.
 */
@Mixin(value = ColorApplicatorItem.class, remap = false)
public class ColorApplicatorItemMixin {
    @Inject(method = "recolourBlock", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void appliedhardlight$noPaintWhenOff(Block block, Direction side, Level level, BlockPos pos, AEColor color, Player player,
                                                 CallbackInfoReturnable<Boolean> cir) {
        if (AHFeatures.PRISM_DYE_CARD.on()) return;
        var be = level.getBlockEntity(pos);
        if (be instanceof AbstractHardlightGridBE || be instanceof FluixMirrorBlockEntity) cir.setReturnValue(false);
    }
}

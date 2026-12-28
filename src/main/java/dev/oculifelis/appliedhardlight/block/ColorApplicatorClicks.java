package dev.oculifelis.appliedhardlight.block;

import appeng.core.definitions.AEItems;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.data.BridgeClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * AE2's Color Applicator on a bridge. A bridge cell holds no color of its own, so a click on one goes to the projector
 * that decides it, and the whole bridge changes color. AE2's item does the painting, with its own dye, power and
 * permission checks. Every other Hardlight block takes the applicator with no help: a window opens on a plain click and
 * a sneaking click paints, as on AE2's own blocks.
 */
public final class ColorApplicatorClicks {
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        if (event.getUseItem().isFalse() || player.isSpectator()) return;
        if (!AEItems.COLOR_APPLICATOR.is(stack)) return;
        BlockPos pos = event.getPos();
        if (!BridgeClaims.isProjectedCell(event.getLevel().getBlockState(pos))) return;
        if (!(event.getLevel() instanceof ServerLevel level)) {
            // Only the server knows whose cell this is. The click still reaches it.
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        BlockPos owner = BridgeClaims.get(level).decider(pos);
        if (owner == null || !level.isLoaded(owner)
                || !(level.getBlockEntity(owner) instanceof BridgeProjectorBlockEntity projector)) return;
        var before = projector.getThemeId();
        BlockHitResult hit = event.getHitVec();
        InteractionResult result = stack.useOn(new UseOnContext(level, player, event.getHand(), stack,
                new BlockHitResult(hit.getLocation(), hit.getDirection(), owner, hit.isInside())));
        if (!before.equals(projector.getThemeId())) player.swing(event.getHand(), SwingAnimation.DEFAULT, true);
        event.setCanceled(true);
        event.setCancellationResult(result);
    }

    private ColorApplicatorClicks() {}
}

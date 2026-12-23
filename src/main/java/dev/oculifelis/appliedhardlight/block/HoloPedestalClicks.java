package dev.oculifelis.appliedhardlight.block;

import appeng.api.stacks.AEItemKey;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.client.SignAttackDelay;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * In creative mode one left-click breaks a block, so a click on a pedestal that shows an item only takes the item out,
 * as AE2 does it for a monitor. A pedestal that shows nothing breaks like any block, and so does every pedestal in survival.
 */
public final class HoloPedestalClicks {
    private HoloPedestalClicks() {}

    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getUseBlock() == Event.Result.DENY) return;
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        Player player = event.getEntity();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!player.isCreative() || !(level.getBlockEntity(pos) instanceof HoloPedestalBlockEntity pedestal)
                || !pedestal.isShowing() || !(pedestal.getConfiguredKey() instanceof AEItemKey)) return;
        event.setCanceled(true);
        if (level.isClientSide) {
            SignAttackDelay.apply();
        } else if (player.canReach(pos, 1.5)) {
            pedestal.handleLeftClick(player);
        }
    }
}

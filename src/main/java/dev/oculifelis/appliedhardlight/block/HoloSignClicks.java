package dev.oculifelis.appliedhardlight.block;

import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.client.SignAttackDelay;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * Left-clicks on a Holo Sign's screen take items out and never mine the sign, in creative mode too, as AE2's
 * BlockAttackHook does for a monitor on a cable. A sneaking wrench click takes the sign off the wall, and its thin edges
 * still mine like any block, the way the cable behind an AE2 monitor does.
 */
public final class HoloSignClicks {
    private HoloSignClicks() {}

    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        // Another mod (a land claim) refused the click on the block.
        if (event.getUseBlock() == Event.Result.DENY) return;
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof HoloSignBlock) || event.getFace() != state.getValue(HoloSignBlock.FACING)
                || !(level.getBlockEntity(pos) instanceof HoloSignBlockEntity sign)) return;
        // The client still sends the click, so the server sees this event as well.
        event.setCanceled(true);
        Player player = event.getEntity();
        if (level.isClientSide) {
            SignAttackDelay.apply();
        } else if (!player.isSpectator() && player.canReach(pos, 1.5)) {
            sign.onClicked(player);
        }
    }
}

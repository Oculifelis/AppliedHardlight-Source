package dev.oculifelis.appliedhardlight.block.entity;

import appeng.util.Platform;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

/**
 * Puts projected cells into the world as AE2's planes do it: in the name of the machine's owner, so spawn protection,
 * the world border and land claims can refuse a cell the way they refuse that player.
 */
final class CellPlacing {
    private CellPlacing() {}

    /** Places a cell if the owner may build there. Nothing is changed when it is refused. */
    static boolean place(ServerLevel level, BlockPos pos, BlockState cell, @Nullable UUID owner) {
        Player player = Platform.getFakePlayer(level, owner);
        if (!level.mayInteract(player, pos)) return false;
        BlockSnapshot before = BlockSnapshot.create(level.dimension(), level, pos, Block.UPDATE_ALL);
        // The block event sees the cell in place, as with a player's block; neighbours only hear of it once it stays.
        boolean capturing = level.captureBlockSnapshots;
        int captured = level.capturedBlockSnapshots.size();
        level.captureBlockSnapshots = true;
        boolean set;
        try {
            set = level.setBlock(pos, cell, Block.UPDATE_ALL);
        } finally {
            level.captureBlockSnapshots = capturing;
            while (level.capturedBlockSnapshots.size() > captured) level.capturedBlockSnapshots.remove(level.capturedBlockSnapshots.size() - 1);
        }
        if (!set) return false;
        if (EventHooks.onBlockPlace(player, before, Direction.UP)) {
            level.restoringBlockSnapshots = true;
            try {
                before.restore(Block.UPDATE_CLIENTS);
            } finally {
                level.restoringBlockSnapshots = false;
            }
            return false;
        }
        level.markAndNotifyBlock(pos, level.getChunkAt(pos), before.getState(), level.getBlockState(pos), Block.UPDATE_ALL, 512);
        return true;
    }

    /** Whether the owner may have the cell that already stands at {@code pos}. */
    static boolean mayKeep(ServerLevel level, BlockPos pos, @Nullable UUID owner) {
        Player player = Platform.getFakePlayer(level, owner);
        return level.mayInteract(player, pos)
                && !EventHooks.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos, Block.UPDATE_ALL), Direction.UP);
    }
}

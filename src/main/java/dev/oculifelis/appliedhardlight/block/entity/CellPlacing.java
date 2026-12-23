package dev.oculifelis.appliedhardlight.block.entity;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.Nullable;

/**
 * Puts projected cells into the world as AE2's planes do it: in the name of the machine's owner, so spawn protection,
 * the world border and land claims can refuse a cell the way they refuse that player.
 */
final class CellPlacing {
    private CellPlacing() {}

    /**
     * The owner as a player the claims can judge. AE2's own stand-in keeps the first owner's id for the whole level
     * in this version, so one is kept per owner here.
     */
    private static Player builder(ServerLevel level, @Nullable UUID owner) {
        return FakePlayerFactory.get(level, new GameProfile(owner == null ? appeng.util.FakePlayer.DEFAULT_UUID : owner, "[AE2]"));
    }

    /** Places a cell if the owner may build there. Nothing is changed when it is refused. */
    static boolean place(ServerLevel level, BlockPos pos, BlockState cell, @Nullable UUID owner) {
        Player player = builder(level, owner);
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
        if (ForgeEventFactory.onBlockPlace(player, before, Direction.UP)) {
            level.restoringBlockSnapshots = true;
            try {
                before.restore(true, false);
            } finally {
                level.restoringBlockSnapshots = false;
            }
            return false;
        }
        level.markAndNotifyBlock(pos, level.getChunkAt(pos), before.getReplacedBlock(), level.getBlockState(pos), Block.UPDATE_ALL, 512);
        return true;
    }

    /** Whether the owner may have the cell that already stands at {@code pos}. */
    static boolean mayKeep(ServerLevel level, BlockPos pos, @Nullable UUID owner) {
        Player player = builder(level, owner);
        return level.mayInteract(player, pos)
                && !ForgeEventFactory.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos, Block.UPDATE_ALL), Direction.UP);
    }
}

package dev.oculifelis.appliedhardlight.block;

import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

/**
 * Up and down hardlight bridges are climbable walls, like a ladder on the outside of the wall: walk into one to
 * climb, sneak to hold still, let go to slide down slowly without fall damage. A tile counts as wall when another
 * tile sits right above or below it, so a level walkway stays a plain floor.
 */
public final class HardlightClimb {
    /** Same pace as a vanilla ladder. */
    static final double CLIMB_SPEED = 0.12;
    static final double MAX_SLIDE = -0.15;
    private static final double REACH = 0.06;

    private HardlightClimb() {}

    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        // Joining a server with bridges switched off takes the tile out of the client's registry.
        if (event.phase != TickEvent.Phase.END || !AHBlocks.HARDLIGHT_TILE.isPresent()) return;
        Player player = event.player;
        if (player.isSpectator() || player.getAbilities().flying || player.isPassenger()) return;
        if (!touchingWall(player.level(), player.getBoundingBox())) return;
        player.resetFallDistance();
        if (!player.isLocalPlayer()) return;
        Vec3 v = player.getDeltaMovement();
        double vy = Math.max(v.y, MAX_SLIDE);
        if (player.isShiftKeyDown() && vy < 0) vy = 0;
        if (player.horizontalCollision) vy = CLIMB_SPEED;
        if (vy != v.y) player.setDeltaMovement(v.x, vy, v.z);
    }

    /** True when the box sits right beside a hardlight wall tile. */
    public static boolean touchingWall(Level level, AABB box) {
        AABB reach = box.inflate(REACH, 0, REACH);
        int x0 = Mth.floor(reach.minX), x1 = Mth.floor(reach.maxX);
        int y0 = Mth.floor(box.minY + 1.0e-3), y1 = Mth.floor(box.maxY - 1.0e-3);
        int z0 = Mth.floor(reach.minZ), z1 = Mth.floor(reach.maxZ);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    m.set(x, y, z);
                    if (isWallTile(level, m)) return true;
                }
            }
        }
        return false;
    }

    public static boolean isWallTile(Level level, BlockPos pos) {
        var tile = AHBlocks.HARDLIGHT_TILE.get();
        return level.getBlockState(pos).is(tile)
                && (level.getBlockState(pos.above()).is(tile) || level.getBlockState(pos.below()).is(tile));
    }
}

package dev.oculifelis.appliedhardlight.block.entity;

import dev.oculifelis.appliedhardlight.data.BridgeClaims;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The room search of a Bridge Projector in room seal mode: it fills the room around the projector outward through
 * open cells and notes every doorway, window hole and gap in the floor or ceiling it meets.
 */
public final class RoomSeal {
    /** Result of a room search. */
    public enum Seal { NONE, SEALED, OPEN, TOO_MANY }

    public record Scan(Seal seal, Map<BlockPos, Direction.Axis> openings) {}

    /** Widest opening the search recognises, per side of the cell (so up to 15 across). */
    static final int GAP_REACH = 8;
    private static final int MAX_ROOM_CELLS = 16384;

    private RoomSeal() {}

    /**
     * A cell that sits in a wall opening (open on both faces of a wall, with jambs, sill and lintel near it) is an
     * opening: it is noted and the search does not pass it. A search that walks out of range or past the size cap
     * means the room is not closed.
     */
    public static Scan scan(Level level, BlockPos origin, int range, int maxOpenings) {
        Map<BlockPos, Direction.Axis> openings = new LinkedHashMap<>();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        visited.add(origin);
        queue.add(origin);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (!visited.add(n)) continue;
                if (Math.max(Math.abs(n.getX() - origin.getX()), Math.max(Math.abs(n.getY() - origin.getY()),
                        Math.abs(n.getZ() - origin.getZ()))) > range || !level.isLoaded(n)) {
                    return new Scan(Seal.OPEN, Map.of());
                }
                if (!passable(level, n)) continue;
                Direction.Axis gap = gapAxis(level, n);
                if (gap != null) {
                    openings.put(n, gap);
                    if (openings.size() > maxOpenings) return new Scan(Seal.TOO_MANY, Map.of());
                    continue;
                }
                if (visited.size() > MAX_ROOM_CELLS) return new Scan(Seal.OPEN, Map.of());
                queue.add(n);
            }
        }
        return new Scan(Seal.SEALED, openings);
    }

    /** Open to walk through: air, plants, torches, hardlight cells. */
    static boolean passable(Level level, BlockPos p) {
        BlockState st = level.getBlockState(p);
        if (st.isAir() || BridgeClaims.isProjectedCell(st) || st.is(AHTags.BRIDGE_REPLACEABLE)) return true;
        return st.getFluidState().isEmpty() && st.getCollisionShape(level, p).isEmpty();
    }

    /** The normal of the wall opening this open cell sits in, or null when it is not in an opening. */
    @Nullable
    static Direction.Axis gapAxis(Level level, BlockPos p) {
        for (Direction.Axis n : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z, Direction.Axis.Y}) {
            Direction np = Direction.fromAxisAndDirection(n, Direction.AxisDirection.POSITIVE);
            if (!passable(level, p.relative(np)) || !passable(level, p.relative(np.getOpposite()))) continue;
            if (n == Direction.Axis.Y) {
                if (framed(level, p, Direction.EAST, np) && framed(level, p, Direction.SOUTH, np)) return n;
            } else {
                Direction u = n == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
                if (framed(level, p, u, np) && reaches(level, p, Direction.DOWN) && lintel(level, p, np)) return n;
            }
        }
        return null;
    }

    /**
     * Solid on both sides along {@code u}, and both sides are the cut edge of a wall: open on at least one face
     * along the normal. A long wall seen end-on has wall on both faces, so a gap beside it is no door.
     */
    private static boolean framed(Level level, BlockPos p, Direction u, Direction normal) {
        BlockPos a = jamb(level, p, u), b = jamb(level, p, u.getOpposite());
        if (a == null || b == null) return false;
        return edge(level, a, normal) && edge(level, b, normal);
    }

    private static boolean edge(Level level, BlockPos block, Direction normal) {
        return passable(level, block.relative(normal)) || passable(level, block.relative(normal.getOpposite()));
    }

    /**
     * The block over a door or window: some solid within reach above that is itself a wall edge. A gap under a
     * ceiling (beside furniture, between a machine and a wall) has ceiling on both faces and is no opening.
     */
    private static boolean lintel(Level level, BlockPos p, Direction normal) {
        BlockPos top = jamb(level, p, Direction.UP);
        return top != null && edge(level, top, normal);
    }

    @Nullable
    private static BlockPos jamb(Level level, BlockPos p, Direction d) {
        BlockPos.MutableBlockPos m = p.mutable();
        for (int i = 1; i <= GAP_REACH; i++) {
            m.move(d);
            if (!passable(level, m)) return m.immutable();
        }
        return null;
    }

    private static boolean reaches(Level level, BlockPos p, Direction d) {
        return jamb(level, p, d) != null;
    }
}

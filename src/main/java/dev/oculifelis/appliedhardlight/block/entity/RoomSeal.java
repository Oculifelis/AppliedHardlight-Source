package dev.oculifelis.appliedhardlight.block.entity;

import dev.oculifelis.appliedhardlight.data.BridgeClaims;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

/**
 * The room search of a Bridge Projector in room seal mode: it fills the room around the projector outward through
 * open cells and notes every doorway, window hole and gap in the floor or ceiling it meets.
 */
public final class RoomSeal {
    /** Result of a room search. */
    public enum Seal { NONE, SEALED, OPEN, TOO_MANY }

    /** {@code reads} counts the world blocks the search looked at. */
    public record Scan(Seal seal, Map<BlockPos, Direction.Axis> openings, int reads) {}

    /** Widest opening the search recognises, per side of the cell (so up to 15 across). */
    static final int GAP_REACH = 8;
    private static final int MAX_ROOM_CELLS = 16384;

    private static final Direction[] SIDES = Direction.values();
    private static final Direction.Axis[] NORMALS = {Direction.Axis.X, Direction.Axis.Z, Direction.Axis.Y};

    private RoomSeal() {}

    /** One search's view of the world: each block is read once, however many openings are measured across it. */
    static final class Cells {
        private static final byte OPEN = 1, SHUT = 2;
        /** Blocks covered on each side of the projector: the longest search range (64) and the reach of a gap. */
        private static final int HALF = 80;
        private static final int SECTIONS = HALF * 2 / 16;
        private final Predicate<BlockPos> world;
        private final int minX, minY, minZ;
        private final byte[][] sections = new byte[SECTIONS * SECTIONS * SECTIONS][];
        private int reads;

        Cells(Predicate<BlockPos> world, BlockPos origin) {
            this.world = world;
            minX = origin.getX() - HALF;
            minY = origin.getY() - HALF;
            minZ = origin.getZ() - HALF;
        }

        boolean passable(BlockPos p) {
            int x = p.getX() - minX, y = p.getY() - minY, z = p.getZ() - minZ;
            int s = ((x >> 4) * SECTIONS + (y >> 4)) * SECTIONS + (z >> 4);
            byte[] section = sections[s];
            if (section == null) sections[s] = section = new byte[4096];
            int i = (x & 15) << 8 | (y & 15) << 4 | z & 15;
            if (section[i] == 0) {
                reads++;
                section[i] = world.test(p) ? OPEN : SHUT;
            }
            return section[i] == OPEN;
        }
    }

    /**
     * A cell that sits in a wall opening (open on both faces of a wall, with jambs, sill and lintel near it) is an
     * opening: it is noted and the search does not pass it. A search that walks out of range or past the size cap
     * means the room is not closed.
     */
    public static Scan scan(Level level, BlockPos origin, int range, int maxOpenings) {
        return scan(level::isLoaded, new Cells(p -> passable(level, p), origin), origin, range, maxOpenings);
    }

    static Scan scan(Predicate<BlockPos> loaded, Cells level, BlockPos origin, int range, int maxOpenings) {
        Map<BlockPos, Direction.Axis> openings = new LinkedHashMap<>();
        LongOpenHashSet visited = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        visited.add(origin.asLong());
        queue.add(origin);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (Direction d : SIDES) {
                BlockPos n = p.relative(d);
                if (!visited.add(n.asLong())) continue;
                if (Math.max(Math.abs(n.getX() - origin.getX()), Math.max(Math.abs(n.getY() - origin.getY()),
                        Math.abs(n.getZ() - origin.getZ()))) > range || !loaded.test(n)) {
                    return new Scan(Seal.OPEN, Map.of(), level.reads);
                }
                if (!level.passable(n)) continue;
                Direction.Axis gap = gapAxis(level, n);
                if (gap != null) {
                    openings.put(n, gap);
                    if (openings.size() > maxOpenings) return new Scan(Seal.TOO_MANY, Map.of(), level.reads);
                    continue;
                }
                if (visited.size() > MAX_ROOM_CELLS) return new Scan(Seal.OPEN, Map.of(), level.reads);
                queue.add(n);
            }
        }
        return new Scan(Seal.SEALED, openings, level.reads);
    }

    /** Open to walk through: air, plants, torches, open doors and trapdoors, hardlight cells. */
    static boolean passable(Level level, BlockPos p) {
        // An unloaded block counts as wall: reading it would load its chunk from the server tick.
        if (!level.isLoaded(p)) return false;
        BlockState st = level.getBlockState(p);
        if (st.isAir() || BridgeClaims.isProjectedCell(st) || st.is(AHTags.BRIDGE_REPLACEABLE)) return true;
        // An open door still has a thin collision box, but the way through is open.
        if ((st.getBlock() instanceof DoorBlock || st.getBlock() instanceof TrapDoorBlock)
                && st.getValue(BlockStateProperties.OPEN)) return true;
        return st.getFluidState().isEmpty() && st.getCollisionShape(level, p).isEmpty();
    }

    /** The normal of the wall opening this open cell sits in, or null when it is not in an opening. */
    @Nullable
    static Direction.Axis gapAxis(Cells level, BlockPos p) {
        for (Direction.Axis n : NORMALS) {
            Direction np = Direction.fromAxisAndDirection(n, Direction.AxisDirection.POSITIVE);
            if (!level.passable(p.relative(np)) || !level.passable(p.relative(np.getOpposite()))) continue;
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
    private static boolean framed(Cells level, BlockPos p, Direction u, Direction normal) {
        BlockPos a = jamb(level, p, u);
        if (a == null || !edge(level, a, normal)) return false;
        BlockPos b = jamb(level, p, u.getOpposite());
        return b != null && edge(level, b, normal);
    }

    private static boolean edge(Cells level, BlockPos block, Direction normal) {
        return level.passable(block.relative(normal)) || level.passable(block.relative(normal.getOpposite()));
    }

    /**
     * The block over a door or window: some solid within reach above that is itself a wall edge. A gap under a
     * ceiling (beside furniture, between a machine and a wall) has ceiling on both faces and is no opening.
     */
    private static boolean lintel(Cells level, BlockPos p, Direction normal) {
        BlockPos top = jamb(level, p, Direction.UP);
        return top != null && edge(level, top, normal);
    }

    @Nullable
    private static BlockPos jamb(Cells level, BlockPos p, Direction d) {
        BlockPos.MutableBlockPos m = p.mutable();
        for (int i = 1; i <= GAP_REACH; i++) {
            m.move(d);
            if (!level.passable(m)) return m.immutable();
        }
        return null;
    }

    private static boolean reaches(Cells level, BlockPos p, Direction d) {
        return jamb(level, p, d) != null;
    }
}

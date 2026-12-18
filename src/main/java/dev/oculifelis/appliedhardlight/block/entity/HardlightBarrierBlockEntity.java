package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import dev.oculifelis.appliedhardlight.block.HardlightBarrierBlock;
import dev.oculifelis.appliedhardlight.block.HardlightFieldBlock;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.data.BridgeClaims;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * ME Hardlight Barrier. WALL mode projects a flat square wall one block in front of it, 3x3 and up to 9x9 with
 * Capacity Cards. ROOM mode looks for every opening of the closed room around it (doorways, window holes, gaps in
 * the floor or ceiling) and fills each with a pane. Mobs, arrows and every other entity are stopped; players who own
 * a part of the barrier's ME network walk through. A redstone signal opens it.
 */
public class HardlightBarrierBlockEntity extends UpgradableHardlightGridBE {
    public enum Mode implements StringRepresentable {
        WALL, ROOM;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Result of the last room search. */
    public enum Seal { NONE, SEALED, OPEN, TOO_MANY }

    public static final int CAPACITY_SLOTS = 3;
    /** Widest opening the room search recognises, per side of the cell (so up to 15 across). */
    static final int GAP_REACH = 8;
    private static final int MAX_ROOM_CELLS = 16384;
    private static final int ROOM_SCAN_TICKS = 100;

    private Mode mode = Mode.WALL;
    private Seal seal = Seal.NONE;
    private BridgeProjectorBlockEntity.Status status = BridgeProjectorBlockEntity.Status.UNPOWERED;
    /** Cells this barrier holds, with each pane's normal. */
    private final Map<BlockPos, Direction.Axis> cells = new LinkedHashMap<>();
    /** Profile ids of the players who own a part of the barrier's network. */
    private final Set<UUID> allowed = new HashSet<>();
    private int bootHoldTicks = 0;
    private int tickCounter = 0;
    private boolean rescanNow = true;
    @Nullable private Map<BlockPos, Direction.Axis> roomPlan;

    public HardlightBarrierBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.HARDLIGHT_BARRIER.get(), pos, state, 2.0, CAPACITY_SLOTS, "WideMode");
    }

    // --- cell owners, for the field's collision on both sides -------------------------------------------------

    private static final Map<Level, Map<BlockPos, HardlightBarrierBlockEntity>> INDEX =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static Map<BlockPos, HardlightBarrierBlockEntity> index(Level level) {
        return INDEX.computeIfAbsent(level, l -> new ConcurrentHashMap<>());
    }

    /** True when the barrier owning the field cell at {@code pos} lets this entity through. */
    public static boolean lets(Object getter, BlockPos pos, Entity entity) {
        if (!(entity instanceof Player player)) return false;
        Map<BlockPos, HardlightBarrierBlockEntity> map = INDEX.get(entity.level());
        if (map == null) return false;
        HardlightBarrierBlockEntity owner = map.get(pos);
        return owner != null && !owner.isRemoved() && owner.allows(player);
    }

    public boolean allows(Player player) {
        return allowed.contains(player.getUUID());
    }

    private void reindex() {
        if (level == null) return;
        Map<BlockPos, HardlightBarrierBlockEntity> map = index(level);
        map.values().removeIf(be -> be == this);
        if (!isRemoved()) for (BlockPos cell : cells.keySet()) map.put(cell.immutable(), this);
    }

    private void unindex() {
        if (level == null) return;
        Map<BlockPos, HardlightBarrierBlockEntity> map = INDEX.get(level);
        if (map != null) map.values().removeIf(be -> be == this);
    }

    // --- state -------------------------------------------------------------------------------------------------

    public Mode getMode() { return mode; }
    public Seal getSeal() { return seal; }
    public int getCellCount() { return cells.size(); }
    public Map<BlockPos, Direction.Axis> getCells() { return Collections.unmodifiableMap(cells); }
    public Set<UUID> getAllowed() { return Collections.unmodifiableSet(allowed); }

    /** Half size of the wall: 1 (3x3) plus one per Capacity Card, up to 4 (9x9). */
    public int getWallHalfSize() { return 1 + getCapacityCardCount(); }

    public void setMode(Mode next) {
        if (next == mode) return;
        mode = next;
        rescanNow = true;
        roomPlan = null;
        seal = Seal.NONE;
        if (level instanceof ServerLevel server) clearCells(server);
        syncToClient();
    }

    public void toggleMode(Player player) {
        setMode(mode == Mode.WALL ? Mode.ROOM : Mode.WALL);
        player.sendOverlayMessage(Component.translatable("message.appliedhardlight.barrier_mode." + mode.getSerializedName()));
    }

    /** Adds a player to the allowed list by hand (tests, or a network without owners). */
    public void allowPlayer(UUID id) {
        if (allowed.add(id)) syncToClient();
    }

    @Override
    protected void capacityCardsChanged(ServerLevel server) {
        rescanNow = true;
    }

    public void setPlacedBy(@Nullable Player placer) {
        if (placer != null) mainNode.setOwningPlayer(placer);
    }

    // --- ticking -----------------------------------------------------------------------------------------------

    public static void serverTick(Level level, BlockPos pos, BlockState state, HardlightBarrierBlockEntity be) {
        if (!(level instanceof ServerLevel server)) return;
        be.tickCounter++;
        boolean redstoneOpen = level.hasNeighborSignal(pos);
        IGrid grid = be.mainNode.getGrid();
        boolean nodeReady = be.mainNode.getNode() != null && grid != null;
        boolean booted = nodeReady && be.mainNode.hasGridBooted();
        var action = BridgeProjectorBlockEntity.decideAction(!redstoneOpen, nodeReady, booted, be.mainNode.isOnline(), be.bootHoldTicks);
        if (action == BridgeProjectorBlockEntity.TickAction.HOLD) {
            be.bootHoldTicks++;
            return;
        }
        if (booted || redstoneOpen) be.bootHoldTicks = 0;
        if (action == BridgeProjectorBlockEntity.TickAction.RETRACT) {
            be.clearCells(server);
            be.updateStatus(server, BridgeProjectorBlockEntity.Status.UNPOWERED);
            be.rescanNow = true;
            return;
        }

        double needed = Math.max(1, be.cells.size()) * AHConfig.BARRIER_CELL_POWER.get();
        double available = grid.getEnergyService().extractAEPower(needed, Actionable.SIMULATE, PowerMultiplier.CONFIG);
        if (available < needed * 0.9) {
            be.clearCells(server);
            be.updateStatus(server, BridgeProjectorBlockEntity.Status.UNPOWERED);
            be.rescanNow = true;
            return;
        }
        grid.getEnergyService().extractAEPower(needed, Actionable.MODULATE, PowerMultiplier.CONFIG);

        if (be.tickCounter % 40 == 0 || be.rescanNow) be.refreshAllowed(grid);
        if (be.rescanNow || be.tickCounter % (be.mode == Mode.ROOM ? ROOM_SCAN_TICKS : 20) == 0) {
            be.rescanNow = false;
            be.apply(server, be.plan(server));
        }
        be.updateStatus(server, be.mode == Mode.ROOM && be.seal != Seal.SEALED
                ? BridgeProjectorBlockEntity.Status.OBSTRUCTED : BridgeProjectorBlockEntity.Status.ACTIVE);
    }

    private void refreshAllowed(IGrid grid) {
        Set<UUID> owners = new HashSet<>();
        IGridNode own = mainNode.getNode();
        if (own != null && own.getOwningPlayerProfileId() != null) owners.add(own.getOwningPlayerProfileId());
        for (IGridNode node : grid.getNodes()) {
            UUID id = node.getOwningPlayerProfileId();
            if (id != null) owners.add(id);
        }
        // Hand-added players (tests, commands) stay until the barrier is rebuilt.
        if (!allowed.containsAll(owners)) {
            allowed.addAll(owners);
            syncToClient();
        }
    }

    /** The cells this barrier should hold right now, with each pane's normal. */
    private Map<BlockPos, Direction.Axis> plan(ServerLevel level) {
        Direction facing = getBlockState().getValue(HardlightBarrierBlock.FACING);
        if (mode == Mode.WALL) {
            seal = Seal.NONE;
            return wallCells(worldPosition, facing, getWallHalfSize());
        }
        RoomScan scan = scanRoom(level, worldPosition, AHConfig.ROOM_SEAL_RANGE.get(), AHConfig.ROOM_SEAL_MAX_OPENINGS.get());
        if (scan.seal != seal) {
            seal = scan.seal;
            syncToClient();
        }
        return scan.seal == Seal.SEALED ? scan.openings : Map.of();
    }

    /** Puts down missing cells and takes back cells that are no longer wanted. */
    private void apply(ServerLevel level, Map<BlockPos, Direction.Axis> want) {
        boolean changed = false;
        BridgeClaims claims = BridgeClaims.get(level);
        var it = cells.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (want.get(e.getKey()) != e.getValue()) {
                it.remove();
                claims.release(level, worldPosition, e.getKey());
                changed = true;
            }
        }
        for (var e : want.entrySet()) {
            BlockPos cell = e.getKey();
            if (!level.isLoaded(cell)) continue;
            BlockState have = level.getBlockState(cell);
            BlockState field = AHBlocks.HARDLIGHT_FIELD.get().defaultBlockState().setValue(HardlightFieldBlock.AXIS, e.getValue());
            if (have.is(AHBlocks.HARDLIGHT_FIELD.get())) {
                if (have.getValue(HardlightFieldBlock.AXIS) != e.getValue()) level.setBlock(cell, field, Block.UPDATE_ALL);
            } else if (have.isAir() || have.is(AHTags.BRIDGE_REPLACEABLE)) {
                if (!level.setBlock(cell, field, Block.UPDATE_ALL)) continue;
            } else {
                continue;
            }
            claims.claim(worldPosition, cell);
            if (cells.put(cell.immutable(), e.getValue()) == null) changed = true;
        }
        if (changed) {
            if (cells.isEmpty() == false && tickCounter > 0) {
                level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.25f, 1.8f);
            }
            reindex();
            syncToClient();
        }
    }

    public void clearCells(ServerLevel level) {
        if (cells.isEmpty()) return;
        BridgeClaims claims = BridgeClaims.get(level);
        for (BlockPos cell : cells.keySet()) claims.release(level, worldPosition, cell);
        cells.clear();
        reindex();
        syncToClient();
    }

    private void updateStatus(ServerLevel level, BridgeProjectorBlockEntity.Status next) {
        boolean changed = status != next;
        status = next;
        BlockState state = getBlockState();
        if (state.getValue(HardlightBarrierBlock.STATUS) != next) {
            level.setBlock(worldPosition, state.setValue(HardlightBarrierBlock.STATUS, next), Block.UPDATE_CLIENTS);
        }
        if (changed) syncToClient();
    }

    // --- geometry ----------------------------------------------------------------------------------------------

    /** A square wall one block in front of the barrier, centred on it, square to its facing. */
    public static Map<BlockPos, Direction.Axis> wallCells(BlockPos origin, Direction facing, int half) {
        BlockPos center = origin.relative(facing);
        Direction u = facing.getAxis() == Direction.Axis.Y ? Direction.EAST : facing.getClockWise();
        Direction v = facing.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
        Map<BlockPos, Direction.Axis> out = new LinkedHashMap<>();
        for (int b = -half; b <= half; b++) {
            for (int a = -half; a <= half; a++) {
                out.put(center.relative(u, a).relative(v, b), facing.getAxis());
            }
        }
        return out;
    }

    public record RoomScan(Seal seal, Map<BlockPos, Direction.Axis> openings) {}

    /**
     * Fills the room around {@code origin} outward through open cells. A cell that sits in a wall opening (open
     * on both faces of a wall, with jambs, sill and lintel near it) is an opening: it is noted and the search does
     * not pass it. A search that walks out of range or past the size cap means the room is not closed.
     */
    public static RoomScan scanRoom(Level level, BlockPos origin, int range, int maxOpenings) {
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
                    return new RoomScan(Seal.OPEN, Map.of());
                }
                if (!passable(level, n)) continue;
                Direction.Axis gap = gapAxis(level, n);
                if (gap != null) {
                    openings.put(n, gap);
                    if (openings.size() > maxOpenings) return new RoomScan(Seal.TOO_MANY, Map.of());
                    continue;
                }
                if (visited.size() > MAX_ROOM_CELLS) return new RoomScan(Seal.OPEN, Map.of());
                queue.add(n);
            }
        }
        return new RoomScan(Seal.SEALED, openings);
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

    // --- lifecycle ---------------------------------------------------------------------------------------------

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            BridgeClaims claims = BridgeClaims.get(server);
            for (BlockPos cell : cells.keySet()) claims.claim(worldPosition, cell);
        }
        reindex();
    }

    @Override
    public void setRemoved() {
        unindex();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        unindex();
        super.onChunkUnloaded();
    }

    private record CellEntry(BlockPos pos, int axis) {}

    private static final Codec<CellEntry> CELL_CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("Pos").forGetter(CellEntry::pos),
            Codec.INT.fieldOf("Axis").forGetter(CellEntry::axis)).apply(i, CellEntry::new));

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("Mode", mode.getSerializedName());
        output.putString("Seal", seal.name());
        output.putString("Status", status.name());
        List<CellEntry> list = new ArrayList<>();
        for (var e : cells.entrySet()) list.add(new CellEntry(e.getKey(), e.getValue().ordinal()));
        output.store("Cells", CELL_CODEC.listOf(), list);
        output.store("Allowed", UUIDUtil.CODEC.listOf(), new ArrayList<>(allowed));
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        mode = "room".equals(input.getStringOr("Mode", "wall")) ? Mode.ROOM : Mode.WALL;
        try {
            seal = Seal.valueOf(input.getStringOr("Seal", "NONE"));
        } catch (Exception e) {
            seal = Seal.NONE;
        }
        try {
            status = BridgeProjectorBlockEntity.Status.valueOf(input.getStringOr("Status", "UNPOWERED"));
        } catch (Exception e) {
            status = BridgeProjectorBlockEntity.Status.UNPOWERED;
        }
        cells.clear();
        for (CellEntry c : input.read("Cells", CELL_CODEC.listOf()).orElse(List.of())) {
            cells.put(c.pos(), Direction.Axis.values()[Math.floorMod(c.axis(), 3)]);
        }
        allowed.clear();
        input.read("Allowed", UUIDUtil.CODEC.listOf()).ifPresent(allowed::addAll);
        reindex();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel server) clearCells(server);
        super.preRemoveSideEffects(pos, state);
    }
}

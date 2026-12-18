package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.IGrid;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.HardlightRampBlock;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.data.BridgeClaims;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BridgeProjectorBlockEntity extends UpgradableHardlightGridBE {
    public enum Status implements StringRepresentable {
        UNPOWERED("unpowered"), ACTIVE("active"), OBSTRUCTED("obstructed");

        private final String id;

        Status(String id) { this.id = id; }

        @Override
        public String getSerializedName() { return id; }
    }

    /** Tilt of a level bridge: flat, or a ramp climbing or dropping one block every two blocks out. */
    public enum Pitch implements StringRepresentable {
        FLAT("flat"), UP("up"), DOWN("down");

        private final String id;

        Pitch(String id) { this.id = id; }

        @Override
        public String getSerializedName() { return id; }

        public Pitch next() { return values()[(ordinal() + 1) % values().length]; }

        public static Pitch byName(String name) {
            for (Pitch p : values()) if (p.id.equals(name)) return p;
            return FLAT;
        }
    }

    public static final int CAPACITY_SLOTS = 4;
    private Pitch pitch = Pitch.FLAT;
    private boolean invertRedstone = false;
    private Status status = Status.UNPOWERED;
    private final List<BlockPos> projectedTiles = new ArrayList<>();
    private int currentSpan = 0;
    private int bootHoldTicks = 0;
    /** Width axis of an up or down bridge (X or Z). Level bridges always widen to the projector's right. */
    private Direction.Axis wallAxis = Direction.Axis.X;

    /** Longest stretch the bridge keeps its tiles while its ME node boots (30 seconds). */
    public static final int MAX_BOOT_HOLD_TICKS = 600;

    public enum TickAction { RUN, HOLD, RETRACT }

    /**
     * What one server tick does. A projector that is switched on keeps its tiles while its ME node is
     * missing or the grid is still booting (chunk load, channel recalculation), up to {@link #MAX_BOOT_HOLD_TICKS}.
     */
    public static TickAction decideAction(boolean redstoneEnabled, boolean nodeReady, boolean booted, boolean online,
                                          int heldTicks) {
        if (!redstoneEnabled) return TickAction.RETRACT;
        if ((!nodeReady || !booted) && heldTicks < MAX_BOOT_HOLD_TICKS) return TickAction.HOLD;
        return online ? TickAction.RUN : TickAction.RETRACT;
    }

    public BridgeProjectorBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.BRIDGE_PROJECTOR.get(), pos, state, 2.0, CAPACITY_SLOTS, "WideMode");
    }

    public int getBridgeHalfWidth() { return getCapacityCardCount(); }
    public boolean isInvertRedstone() { return invertRedstone; }
    public Status getStatus() { return status; }

    @Override
    protected void capacityCardsChanged(ServerLevel server) {
        clearProjectedTiles();
    }

    public void toggleRedstoneMode(Player player) {
        invertRedstone = !invertRedstone;
        syncToClient();
        player.displayClientMessage(Component.translatable(
                invertRedstone ? "message.appliedhardlight.bridge_redstone_on" : "message.appliedhardlight.bridge_redstone_off"), true);
    }

    public int getProjectedCount() { return projectedTiles.size(); }

    public Direction.Axis getWallAxis() { return wallAxis; }

    public Pitch getPitch() { return pitch; }

    /** The pitch in use: up and down bridges are always straight walls. */
    public Pitch effectivePitch() {
        return getBlockState().getValue(BridgeProjectorBlock.FACING).getAxis() == Direction.Axis.Y ? Pitch.FLAT : pitch;
    }

    public void setPitch(Pitch next) {
        if (next == pitch) return;
        clearProjectedTiles();
        pitch = next;
        syncToClient();
    }

    /** Wrench click on the front face: flat, up, down. The old bridge retracts and the new one extends. */
    public Pitch cyclePitch(Player player) {
        setPitch(pitch.next());
        player.displayClientMessage(Component.translatable("message.appliedhardlight.bridge_pitch." + pitch.getSerializedName()), true);
        return pitch;
    }

    /**
     * Cell {@code dist} rows out. A ramp climbs half a block per row: an up ramp starts at the projector's base and a
     * down ramp at its top, so either one meets the floor or ledge the projector is set into.
     */
    public static BlockPos cellCenter(BlockPos origin, Direction facing, Pitch pitch, int dist) {
        BlockPos center = origin.relative(facing, dist);
        int rise = (dist - 1) / 2;
        return switch (pitch) {
            case UP -> center.above(rise);
            case DOWN -> center.below(rise);
            default -> center;
        };
    }

    /** Half of the ramp cell {@code dist} rows out. */
    public static HardlightRampBlock.Half rampHalf(Pitch pitch, int dist) {
        boolean first = (dist - 1) % 2 == 0;
        return (pitch == Pitch.UP) == first ? HardlightRampBlock.Half.LOWER : HardlightRampBlock.Half.UPPER;
    }

    public void setWallAxis(Direction.Axis axis) {
        if (axis == Direction.Axis.Y || axis == wallAxis) return;
        clearProjectedTiles();
        wallAxis = axis;
        syncToClient();
    }

    /** Width direction of the bridge for the current facing. */
    public Direction getSideDir() {
        return BridgeProjectorBlock.sideDir(getBlockState().getValue(BridgeProjectorBlock.FACING), wallAxis);
    }

    /**
     * Wrench turn to the next facing. The old bridge retracts at once and the new one extends on the next ticks;
     * cards, redstone mode, theme and the ME node stay. Turning from a level facing to up or down keeps the same
     * width axis, so a wide walkway turns into an equally wide wall.
     */
    public Direction rotate(ServerLevel server) {
        BlockState state = getBlockState();
        Direction current = state.getValue(BridgeProjectorBlock.FACING);
        Direction next = BridgeProjectorBlock.nextFacing(current);
        clearProjectedTiles();
        if (current.getAxis() != Direction.Axis.Y && next.getAxis() == Direction.Axis.Y) {
            wallAxis = current.getClockWise().getAxis();
        }
        server.setBlock(worldPosition, state.setValue(BridgeProjectorBlock.FACING, next), Block.UPDATE_ALL);
        syncToClient();
        return next;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BridgeProjectorBlockEntity be) {
        if (!(level instanceof ServerLevel server)) return;

        boolean hasSignal = level.hasNeighborSignal(pos);
        boolean redstoneEnabled = be.invertRedstone ? hasSignal : !hasSignal;
        IGrid grid = be.mainNode.getGrid();
        boolean nodeReady = be.mainNode.getNode() != null && grid != null;
        boolean booted = nodeReady && be.mainNode.hasGridBooted();
        TickAction action = decideAction(redstoneEnabled, nodeReady, booted, be.mainNode.isOnline(), be.bootHoldTicks);

        if (action == TickAction.HOLD) {
            // The ME node is still starting or recalculating channels: keep every tile so nobody falls.
            be.bootHoldTicks++;
            return;
        }
        if (booted || !redstoneEnabled) be.bootHoldTicks = 0;
        if (action == TickAction.RETRACT) {
            be.retractStep(server, 2);
            be.updateStatus(server, Status.UNPOWERED);
            return;
        }

        int maxSpan = AHConfig.MAX_BRIDGE_SPAN.get();
        double costPerTile = AHConfig.BRIDGE_TILE_POWER.get();
        double needed = Math.max(1.0, be.projectedTiles.size()) * costPerTile;
        double available = grid.getEnergyService().extractAEPower(needed, Actionable.SIMULATE, PowerMultiplier.CONFIG);
        if (available < needed * 0.9) {
            be.retractStep(server, 2);
            be.updateStatus(server, Status.UNPOWERED);
            return;
        }
        grid.getEnergyService().extractAEPower(needed, Actionable.MODULATE, PowerMultiplier.CONFIG);

        if (level.getGameTime() % 20L == 0L) {
            for (BlockPos tile : be.projectedTiles) {
                if (canOccupy(level, tile)) {
                    be.ensureTile(server, tile, be.rowOf(tile));
                }
            }
            be.fillMissingCells(server, state, Math.min(be.currentSpan, maxSpan));
        }

        if (be.currentSpan > maxSpan) {
            // The span limit was lowered: pull the far rows back to it.
            be.retractStep(server, 2);
            be.updateStatus(server, Status.ACTIVE);
            return;
        }

        Direction facing = state.getValue(BridgeProjectorBlock.FACING);
        Direction sideAxis = BridgeProjectorBlock.sideDir(facing, be.wallAxis);
        int halfWidth = be.getBridgeHalfWidth();
        boolean blocked = false;
        boolean extendedNow = false;
        for (int step = 0; step < 2 && be.currentSpan < maxSpan; step++) {
            int nextDist = be.currentSpan + 1;
            BlockPos center = cellCenter(pos, facing, be.effectivePitch(), nextDist);
            if (!level.isLoaded(center)) break;
            if (!canOccupy(level, center)) {
                blocked = true;
                break;
            }

            be.addTile(server, center, nextDist);
            for (int offset = 1; offset <= halfWidth; offset++) {
                BlockPos left = center.relative(sideAxis, offset);
                BlockPos right = center.relative(sideAxis, -offset);
                if (canOccupy(level, left)) be.addTile(server, left, nextDist);
                if (canOccupy(level, right)) be.addTile(server, right, nextDist);
            }
            be.currentSpan = nextDist;
            extendedNow = true;
            be.setChanged();
        }
        if (extendedNow && be.currentSpan == 1) {
            level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.35f, 1.75f);
        }
        be.updateStatus(server, blocked ? Status.OBSTRUCTED : Status.ACTIVE);
    }

    private void updateStatus(ServerLevel level, Status next) {
        boolean changed = status != next;
        status = next;
        BlockState state = getBlockState();
        if (state.getValue(BridgeProjectorBlock.STATUS) != next) {
            level.setBlock(worldPosition, state.setValue(BridgeProjectorBlock.STATUS, next), Block.UPDATE_CLIENTS);
        }
        if (changed) {
            syncToClient();
        }
    }

    private static boolean canOccupy(Level level, BlockPos p) {
        if (!level.isLoaded(p)) return false;
        BlockState st = level.getBlockState(p);
        return st.isAir() || st.is(AHTags.BRIDGE_REPLACEABLE) || isProjected(st);
    }

    /** A bridge tile or ramp cell. */
    public static boolean isProjected(BlockState st) {
        return st.is(AHBlocks.HARDLIGHT_TILE.get()) || (AHBlocks.HARDLIGHT_RAMP.isBound() && st.is(AHBlocks.HARDLIGHT_RAMP.get()));
    }

    /** Row number of a cell, counted from the projector along its facing. */
    private int rowOf(BlockPos tile) {
        Direction facing = getBlockState().getValue(BridgeProjectorBlock.FACING);
        return Math.abs(facing.getAxis().choose(tile.getX() - worldPosition.getX(),
                tile.getY() - worldPosition.getY(), tile.getZ() - worldPosition.getZ()));
    }

    /** Adds a cell, keeping the list in row order so retraction always starts at the far end. */
    private boolean addTile(ServerLevel level, BlockPos tile, int dist) {
        if (!ensureTile(level, tile, dist) || projectedTiles.contains(tile)) return false;
        int row = rowOf(tile);
        int i = projectedTiles.size();
        while (i > 0 && rowOf(projectedTiles.get(i - 1)) > row) i--;
        projectedTiles.add(i, tile);
        return true;
    }

    /**
     * Puts back missing cells of rows that are already out: cells cut by a short power loss, and side cells
     * skipped while their chunk was unloaded or their space was blocked.
     */
    private void fillMissingCells(ServerLevel level, BlockState state, int rows) {
        if (rows <= 0) return;
        Direction facing = state.getValue(BridgeProjectorBlock.FACING);
        Direction sideAxis = BridgeProjectorBlock.sideDir(facing, wallAxis);
        int halfWidth = getBridgeHalfWidth();
        Set<BlockPos> present = new HashSet<>(projectedTiles);
        boolean added = false;
        for (int dist = 1; dist <= rows; dist++) {
            BlockPos center = cellCenter(worldPosition, facing, effectivePitch(), dist);
            for (int offset = -halfWidth; offset <= halfWidth; offset++) {
                BlockPos cell = center.relative(sideAxis, offset);
                if (!present.contains(cell) && canOccupy(level, cell) && addTile(level, cell, dist)) added = true;
            }
        }
        if (added) setChanged();
    }

    private boolean ensureTile(ServerLevel level, BlockPos tile, int dist) {
        BlockState want = cellState(level, tile, dist);
        BlockState have = level.getBlockState(tile);
        if (!have.is(want.getBlock()) || (want.hasProperty(HardlightRampBlock.HALF)
                && (have.getValue(HardlightRampBlock.HALF) != want.getValue(HardlightRampBlock.HALF)
                || have.getValue(HardlightRampBlock.FACING) != want.getValue(HardlightRampBlock.FACING)))) {
            if (!level.setBlock(tile, want, Block.UPDATE_ALL)) return false;
        }
        BridgeClaims.get(level).claim(worldPosition, tile);
        return true;
    }

    /** A flat tile, or for a pitched bridge the ramp cell for row {@code dist}. */
    private BlockState cellState(ServerLevel level, BlockPos tile, int dist) {
        Pitch p = effectivePitch();
        if (p == Pitch.FLAT || !AHBlocks.HARDLIGHT_RAMP.isBound()) {
            return AHBlocks.HARDLIGHT_TILE.get().connectedState(level, tile);
        }
        Direction facing = getBlockState().getValue(BridgeProjectorBlock.FACING);
        Direction uphill = p == Pitch.UP ? facing : facing.getOpposite();
        return AHBlocks.HARDLIGHT_RAMP.get().connectedState(level, tile, uphill, rampHalf(p, dist));
    }

    private void retractStep(ServerLevel level, int tilesPerTick) {
        int removed = 0;
        while (!projectedTiles.isEmpty() && removed < tilesPerTick) {
            BlockPos last = projectedTiles.remove(projectedTiles.size() - 1);
            BridgeClaims.get(level).release(level, worldPosition, last);
            removed++;
        }
        currentSpan = projectedTiles.isEmpty() ? 0 : rowOf(projectedTiles.getLast());
        if (removed > 0) setChanged();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server && !projectedTiles.isEmpty()) {
            BridgeClaims claims = BridgeClaims.get(server);
            // Older saves carry their tile lists on the projector.
            for (BlockPos tile : projectedTiles) {
                claims.claim(worldPosition, tile);
            }
        }
    }

    public void clearProjectedTiles() {
        if (level instanceof ServerLevel server) {
            BridgeClaims claims = BridgeClaims.get(server);
            for (BlockPos tile : projectedTiles) {
                claims.release(server, worldPosition, tile);
            }
        }
        projectedTiles.clear();
        currentSpan = 0;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("InvertRedstone", invertRedstone);
        tag.putString("Status", status.name());
        tag.putInt("CurrentSpan", currentSpan);
        tag.putString("WallAxis", wallAxis.getSerializedName());
        tag.putString("Pitch", pitch.getSerializedName());
        ListTag tiles = new ListTag();
        for (BlockPos p : projectedTiles) tiles.add(NbtUtils.writeBlockPos(p));
        tag.put("ProjectedTiles", tiles);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        invertRedstone = tag.getBoolean("InvertRedstone");
        try {
            status = Status.valueOf(tag.getString("Status"));
        } catch (Exception e) {
            status = Status.UNPOWERED;
        }
        currentSpan = tag.getInt("CurrentSpan");
        wallAxis = "z".equals(tag.getString("WallAxis")) ? Direction.Axis.Z : Direction.Axis.X;
        pitch = Pitch.byName(tag.getString("Pitch"));
        projectedTiles.clear();
        if (tag.contains("ProjectedTiles", Tag.TAG_LIST)) {
            ListTag tiles = tag.getList("ProjectedTiles", Tag.TAG_INT_ARRAY);
            for (int i = 0; i < tiles.size(); i++) {
                int[] arr = tiles.getIntArray(i);
                if (arr.length == 3) projectedTiles.add(new BlockPos(arr[0], arr[1], arr[2]));
            }
        }
    }
}

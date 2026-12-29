package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.RedstoneMode;
import appeng.core.definitions.AEItems;
import appeng.api.config.Setting;
import appeng.api.config.Settings;
import appeng.api.util.IConfigManager;
import appeng.api.util.IConfigurableObject;
import appeng.util.ConfigManager;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.HardlightBarrierBlock;
import dev.oculifelis.appliedhardlight.block.HardlightTileBlock;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.BridgeTileStyle;
import dev.oculifelis.appliedhardlight.data.BridgeClaims;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.ListTag;
import dev.oculifelis.appliedhardlight.data.PosTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.Block;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ME Hardlight Bridge Projector. BRIDGE mode projects walkable hardlight tiles. BARRIER mode projects the same shape
 * as a field that stops mobs, arrows and strangers while players who own a part of the projector's ME network pass
 * through. ROOM_SEAL mode looks for every opening of the closed room around the projector and fills each with field.
 */
public class BridgeProjectorBlockEntity extends UpgradableHardlightGridBE implements IConfigurableObject {
    public enum Mode implements StringRepresentable {
        BRIDGE, BARRIER, ROOM_SEAL;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

        public Mode next() { return values()[(ordinal() + 1) % values().length]; }

        static Mode parse(String s) {
            for (Mode m : values()) if (m.getSerializedName().equals(s)) return m;
            return BRIDGE;
        }
    }

    public enum Status implements StringRepresentable {
        UNPOWERED("unpowered"), ACTIVE("active"), OBSTRUCTED("obstructed");

        private final String id;

        Status(String id) { this.id = id; }

        @Override
        public String getSerializedName() { return id; }
    }

    /** The projection mode, an AE2 setting so the window button and the Memory Card handle it like AE2's own. */
    public static final Setting<Mode> PROJECTOR_MODE = new Setting<>("appliedhardlight_projector_mode", Mode.class);

    /** The pattern on the bridge's tiles, an AE2 setting too, so it is saved, synced and copied like the mode. */
    public static final Setting<BridgeTileStyle> BRIDGE_PATTERN = new Setting<>("bridgePattern", BridgeTileStyle.class);

    public static final int CAPACITY_SLOTS = 4;
    /** Four Capacity Cards and one Redstone Card, as AE2 machines take their redstone control from a card. */
    public static final int UPGRADE_SLOTS = 5;
    /** Mode and redstone mode. Redstone defaults to "active without signal", the projector's behaviour before. */
    private final IConfigManager config = new ConfigManager(this::onSettingChanged);
    {
        config.registerSetting(Settings.REDSTONE_CONTROLLED, RedstoneMode.LOW_SIGNAL);
        config.registerSetting(PROJECTOR_MODE, Mode.BRIDGE);
        config.registerSetting(BRIDGE_PATTERN, BridgeTileStyle.CLASSIC);
    }
    private boolean loadingSettings = false;
    /** False on a projector that was just placed or saved before patterns existed: it takes the server's default. */
    private boolean patternKnown = false;
    private Status status = Status.UNPOWERED;
    private final List<BlockPos> projectedTiles = new ArrayList<>();
    /**
     * Field cells this projector decides over. Where two projectors' fields share a cell, the first one keeps it (its
     * pane, its network's players) until it lets go; the other only counts the cell as covered.
     */
    private final Set<BlockPos> fieldCells = new LinkedHashSet<>();
    private int currentSpan = 0;
    private int bootHoldTicks = 0;
    /** Width axis of an up or down bridge (X or Z). Level bridges always widen to the projector's right. */
    private Direction.Axis wallAxis = Direction.Axis.X;
    private Mode mode = Mode.BRIDGE;
    private RoomSeal.Seal seal = RoomSeal.Seal.NONE;
    /** Pane normal of each room seal cell (barrier cells take theirs from the projector's facing). */
    private final Map<BlockPos, Direction.Axis> roomAxes = new HashMap<>();
    /** Players let through the field: the owners of the network's parts, plus any added by hand. */
    private final Set<UUID> allowed = new HashSet<>();
    private final Set<UUID> addedByHand = new HashSet<>();
    /**
     * Cells the owner may not build in (a claim, spawn protection, the world border), with the game time they are asked
     * for again. The projector treats them as solid.
     */
    private final Map<BlockPos, Long> refused = new HashMap<>();
    /** Cells asked for since the projector loaded, so a standing cell is only asked for once. */
    private final Set<BlockPos> granted = new HashSet<>();
    private static final int REFUSED_TICKS = 600;
    /** Openings of a closed room that something else fills or a claim keeps shut to the field. */
    private int unfilled = 0;
    private int tickCounter = 0;
    private boolean rescanNow = true;
    private boolean cellsChanged = false;
    private static final int ROOM_SCAN_TICKS = 100;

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
        super(AHBlockEntities.BRIDGE_PROJECTOR.get(), pos, state, 2.0, UPGRADE_SLOTS, "WideMode");
    }

    public int getBridgeHalfWidth() { return getCapacityCardCount(); }
    public Mode getMode() { return mode; }
    public RoomSeal.Seal getSeal() { return seal; }
    /** Openings found by the last room search that hold no field. */
    public int getUnfilledOpenings() { return unfilled; }
    public List<BlockPos> getProjectedCells() { return Collections.unmodifiableList(projectedTiles); }
    public RedstoneMode getRedstoneMode() { return config.getSetting(Settings.REDSTONE_CONTROLLED); }

    @Override
    public IConfigManager getConfigManager() { return config; }

    public boolean hasRedstoneCard() {
        return getUpgrades().isInstalled(AEItems.REDSTONE_CARD);
    }

    private void giveLegacyRedstoneCard() {
        if (hasRedstoneCard()) return;
        var upgrades = getUpgrades();
        for (int i = 0; i < upgrades.size(); i++) {
            if (upgrades.getStackInSlot(i).isEmpty()) {
                upgrades.setItemDirect(i, AEItems.REDSTONE_CARD.stack());
                return;
            }
        }
    }

    /** Whether the redstone mode lets the projector run with or without a signal. Pulse counts as "with signal". */
    public static boolean redstoneAllows(RedstoneMode rs, boolean hasSignal) {
        return switch (rs) {
            case IGNORE -> true;
            case LOW_SIGNAL -> !hasSignal;
            case HIGH_SIGNAL, SIGNAL_PULSE -> hasSignal;
        };
    }

    private void onSettingChanged(IConfigManager manager, Setting<?> setting) {
        if (loadingSettings) return;
        if (setting == PROJECTOR_MODE) {
            applyMode(manager.getSetting(PROJECTOR_MODE));
        } else if (setting == BRIDGE_PATTERN) {
            patternKnown = true;
            repaintAll();
            syncToClient();
        } else if (setting == Settings.REDSTONE_CONTROLLED) {
            // A pulse mode copied from another AE2 machine works as "active with signal".
            if (manager.getSetting(Settings.REDSTONE_CONTROLLED) == RedstoneMode.SIGNAL_PULSE) {
                manager.putSetting(Settings.REDSTONE_CONTROLLED, RedstoneMode.HIGH_SIGNAL);
                return;
            }
            syncToClient();
        }
    }
    public Status getStatus() { return status; }

    @Override
    protected void capacityCardsChanged(ServerLevel server) {
        // Only the cells past the new edge go, so nobody standing on the bridge falls. A wider one is filled out
        // by the next pass over the rows. A Redstone Card, and any card in room seal mode, changes no cell.
        if (mode == Mode.ROOM_SEAL) return;
        Direction.Axis side = BridgeProjectorBlock.sideDir(getBlockState().getValue(BridgeProjectorBlock.FACING), wallAxis).getAxis();
        int halfWidth = getBridgeHalfWidth();
        BridgeClaims claims = BridgeClaims.get(server);
        boolean removed = projectedTiles.removeIf(tile -> {
            if (Math.abs(tile.get(side) - worldPosition.get(side)) <= halfWidth) return false;
            granted.remove(tile);
            claims.release(server, worldPosition, tile);
            return true;
        });
        if (removed) {
            cellsChanged = true;
            setChanged();
        }
    }

    /** Switches between bridge, barrier and room seal (the window button and the Memory Card come through here). */
    public void setMode(Mode next) {
        config.putSetting(PROJECTOR_MODE, next);
    }

    public BridgeTileStyle getBridgePattern() { return config.getSetting(BRIDGE_PATTERN); }

    /** Picks the pattern on this projector's bridge tiles, the same for everyone who sees them. */
    public void setBridgePattern(BridgeTileStyle pattern) {
        config.putSetting(BRIDGE_PATTERN, pattern);
        patternKnown = true;
    }

    public void setRedstoneMode(RedstoneMode rs) {
        config.putSetting(Settings.REDSTONE_CONTROLLED, rs);
    }

    /** The old cells go at once; the new ones follow. */
    private void applyMode(Mode next) {
        if (next == mode) return;
        clearProjectedTiles();
        mode = next;
        seal = RoomSeal.Seal.NONE;
        unfilled = 0;
        rescanNow = true;
        reindex();
        syncToClient();
    }

    /** Lets a player through the field by hand (tests, or a network whose parts have no owner). */
    public void allowPlayer(UUID id) {
        addedByHand.add(id);
        if (allowed.add(id)) syncToClient();
    }

    public boolean allows(Player player) {
        return allowed.contains(player.getUUID());
    }

    // --- field cells, for collision on both sides ----------------------------------------------------------------

    private static final Map<Level, Map<BlockPos, BridgeProjectorBlockEntity>> FIELD_OWNERS =
            Collections.synchronizedMap(new WeakHashMap<>());

    /** True when the projector owning the field cell at {@code pos} lets this entity through. */
    public static boolean lets(BlockPos pos, Entity entity) {
        if (!(entity instanceof Player player)) return false;
        Map<BlockPos, BridgeProjectorBlockEntity> map = FIELD_OWNERS.get(entity.level());
        if (map == null) return false;
        BridgeProjectorBlockEntity owner = map.get(pos);
        return owner != null && !owner.isRemoved() && owner.allows(player);
    }

    @org.jetbrains.annotations.Nullable
    private AABB fieldBox;
    private int fieldRevision;

    /** The cells of this projector's barrier or room seal, for its renderer. */
    public Set<BlockPos> fieldCells() {
        return Collections.unmodifiableSet(fieldCells);
    }

    /** Goes up whenever {@link #fieldCells()} changes. */
    public int fieldRevision() {
        return fieldRevision;
    }

    /** The box around {@link #fieldCells()}, or null without any. */
    @org.jetbrains.annotations.Nullable
    public AABB fieldBox() {
        return fieldBox;
    }

    private void fieldCellsChanged() {
        fieldRevision++;
        fieldBox = null;
        for (BlockPos cell : fieldCells) {
            AABB one = new AABB(cell);
            fieldBox = fieldBox == null ? one : fieldBox.minmax(one);
        }
    }

    private void reindex() {
        if (level == null) return;
        Map<BlockPos, BridgeProjectorBlockEntity> map = FIELD_OWNERS.computeIfAbsent(level, l -> new ConcurrentHashMap<>());
        map.values().removeIf(be -> be == this);
        if (level instanceof ServerLevel server) refreshFieldCells(server);
        if (!isRemoved() && mode != Mode.BRIDGE) for (BlockPos cell : fieldCells) map.put(cell, this);
    }

    /** Works out which cells this projector decides over; true when that changed. */
    private boolean refreshFieldCells(ServerLevel server) {
        Set<BlockPos> now = new LinkedHashSet<>();
        if (mode != Mode.BRIDGE) {
            BridgeClaims claims = BridgeClaims.get(server);
            for (BlockPos cell : projectedTiles) {
                if (worldPosition.equals(claims.decider(cell))) now.add(cell.immutable());
            }
        }
        if (now.equals(fieldCells)) return false;
        fieldCells.clear();
        fieldCells.addAll(now);
        fieldCellsChanged();
        return true;
    }

    /** Drops the index of a level that is unloading. */
    public static void forget(Level level) {
        FIELD_OWNERS.remove(level);
    }

    private void unindex() {
        if (level == null) return;
        Map<BlockPos, BridgeProjectorBlockEntity> map = FIELD_OWNERS.get(level);
        if (map != null) map.values().removeIf(be -> be == this);
    }

    private void refreshAllowed(IGrid grid) {
        Set<UUID> now = new HashSet<>(addedByHand);
        IGridNode own = mainNode.getNode();
        if (own != null && own.getOwningPlayerProfileId() != null) now.add(own.getOwningPlayerProfileId());
        for (IGridNode node : grid.getNodes()) {
            UUID id = node.getOwningPlayerProfileId();
            if (id != null) now.add(id);
        }
        if (!now.equals(allowed)) {
            allowed.clear();
            allowed.addAll(now);
            syncToClient();
        }
    }

    /** Pane normal of a barrier: a level projector lays its field flat, an up or down one stands it as a wall. */
    private Direction.Axis barrierAxis() {
        Direction facing = getBlockState().getValue(BridgeProjectorBlock.FACING);
        if (facing.getAxis() != Direction.Axis.Y) return Direction.Axis.Y;
        return wallAxis == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z;
    }

    private BlockState cellState(Level level, BlockPos tile) {
        BlockState cell = mode == Mode.BRIDGE ? AHBlocks.HARDLIGHT_TILE.get().connectedState(level, tile)
                : AHBlocks.HARDLIGHT_BARRIER.get().defaultBlockState().setValue(HardlightBarrierBlock.AXIS, paneAxis(tile));
        return cell.setValue(HardlightTileBlock.PAINTED, painted());
    }

    private Direction.Axis paneAxis(BlockPos tile) {
        return mode == Mode.ROOM_SEAL ? roomAxes.getOrDefault(tile, Direction.Axis.Y) : barrierAxis();
    }

    /** True when the projector has a color or bridge pattern of its own, so its renderer draws the cells instead of the block model. */
    private boolean painted() {
        return !getThemeId().equals(HardlightTheme.DEFAULT_ID)
                || mode == Mode.BRIDGE && getBridgePattern() != BridgeTileStyle.CLASSIC;
    }

    @Override
    public void setThemeId(ResourceLocation id) {
        super.setThemeId(id);
        repaintAll();
    }

    private void repaintAll() {
        if (level instanceof ServerLevel server) for (BlockPos tile : projectedTiles) repaint(server, tile);
    }

    /** Marks a standing cell as painted or not. A cell shared by two projectors follows the one that decides over it. */
    private void repaint(ServerLevel level, BlockPos tile) {
        if (!level.isLoaded(tile)) return;
        BlockState now = level.getBlockState(tile);
        if (!isOwnCell(now) || now.getValue(HardlightTileBlock.PAINTED) == painted()
                || !worldPosition.equals(BridgeClaims.get(level).decider(tile))) return;
        level.setBlock(tile, now.setValue(HardlightTileBlock.PAINTED, painted()), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private boolean isOwnCell(BlockState st) {
        return mode == Mode.BRIDGE ? st.is(AHBlocks.HARDLIGHT_TILE.get()) : st.is(AHBlocks.HARDLIGHT_BARRIER.get());
    }

    public int getProjectedCount() { return projectedTiles.size(); }

    public Direction.Axis getWallAxis() { return wallAxis; }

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
        rescanNow = true;
        if (current.getAxis() != Direction.Axis.Y && next.getAxis() == Direction.Axis.Y) {
            wallAxis = current.getClockWise().getAxis();
        }
        server.setBlock(worldPosition, state.setValue(BridgeProjectorBlock.FACING, next), Block.UPDATE_ALL);
        syncToClient();
        return next;
    }

    /**
     * Wrench turn as AE2 does it: the projector turns clockwise around the face that was clicked. Clicking the face
     * it points out of (or its back) on an up or down projector turns its wall a quarter turn instead.
     */
    public void rotateAround(ServerLevel server, Direction clicked) {
        BlockState state = getBlockState();
        Direction current = state.getValue(BridgeProjectorBlock.FACING);
        if (current.getAxis() == clicked.getAxis()) {
            if (current.getAxis() == Direction.Axis.Y) {
                clearProjectedTiles();
                rescanNow = true;
                wallAxis = wallAxis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
                setChanged();
                syncToClient();
            }
            return;
        }
        Direction next = clicked.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? current.getClockWise(clicked.getAxis()) : current.getCounterClockWise(clicked.getAxis());
        clearProjectedTiles();
        rescanNow = true;
        if (current.getAxis() != Direction.Axis.Y && next.getAxis() == Direction.Axis.Y) {
            wallAxis = current.getClockWise().getAxis();
        }
        server.setBlock(worldPosition, state.setValue(BridgeProjectorBlock.FACING, next), Block.UPDATE_ALL);
        syncToClient();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BridgeProjectorBlockEntity be) {
        if (!(level instanceof ServerLevel server)) return;

        boolean hasSignal = level.hasNeighborSignal(pos);
        // As on AE2 machines, redstone only counts with a Redstone Card installed.
        boolean redstoneEnabled = !be.hasRedstoneCard() || redstoneAllows(be.getRedstoneMode(), hasSignal);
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
            be.flushCells();
            be.updateStatus(server, Status.UNPOWERED);
            return;
        }

        int maxSpan = AHConfig.MAX_BRIDGE_SPAN.get();
        double costPerTile = be.mode == Mode.BRIDGE ? AHConfig.BRIDGE_TILE_POWER.get() : AHConfig.FIELD_CELL_POWER.get();
        double needed = Math.max(1.0, be.projectedTiles.size()) * costPerTile;
        double available = grid.getEnergyService().extractAEPower(needed, Actionable.SIMULATE, PowerMultiplier.CONFIG);
        if (available < needed * 0.9) {
            be.retractStep(server, 2);
            be.flushCells();
            be.updateStatus(server, Status.UNPOWERED);
            return;
        }
        grid.getEnergyService().extractAEPower(needed, Actionable.MODULATE, PowerMultiplier.CONFIG);

        if (be.mode != Mode.BRIDGE) {
            be.tickCounter++;
            if (be.tickCounter % 40 == 1) be.refreshAllowed(grid);
            // Another projector may have let go of a shared cell.
            if (level.getGameTime() % 20L == 0L && be.refreshFieldCells(server)) be.cellsChanged = true;
        }
        if (be.mode == Mode.ROOM_SEAL) {
            if (be.rescanNow || be.tickCounter % ROOM_SCAN_TICKS == 0) {
                be.rescanNow = false;
                be.applyRoom(server);
            } else if (level.getGameTime() % 20L == 0L) {
                be.checkTiles(server);
            }
            be.flushCells();
            be.updateStatus(server, be.seal == RoomSeal.Seal.SEALED && be.unfilled == 0 ? Status.ACTIVE : Status.OBSTRUCTED);
            return;
        }

        if (level.getGameTime() % 20L == 0L) {
            be.checkTiles(server);
            be.fillMissingCells(server, state, Math.min(be.currentSpan, maxSpan));
        }

        if (be.currentSpan > maxSpan) {
            // The span limit was lowered: pull the far rows back to it.
            be.retractStep(server, 2);
            be.flushCells();
            be.updateStatus(server, Status.ACTIVE);
            return;
        }

        Direction facing = state.getValue(BridgeProjectorBlock.FACING);
        Direction sideAxis = BridgeProjectorBlock.sideDir(facing, be.wallAxis);
        int halfWidth = be.getBridgeHalfWidth();
        boolean blocked = false;
        boolean extendedNow = false;
        boolean fromNothing = be.currentSpan == 0;
        for (int step = 0; step < 2 && be.currentSpan < maxSpan; step++) {
            int nextDist = be.currentSpan + 1;
            BlockPos center = pos.relative(facing, nextDist);
            if (!level.isLoaded(center)) break;
            if (!be.canOccupy(level, center)) {
                blocked = true;
                break;
            }

            be.addTile(server, center);
            if (!be.projectedTiles.contains(center)) {
                blocked = true;
                break;
            }
            for (int offset = 1; offset <= halfWidth; offset++) {
                BlockPos left = center.relative(sideAxis, offset);
                BlockPos right = center.relative(sideAxis, -offset);
                if (be.canOccupy(level, left)) be.addTile(server, left);
                if (be.canOccupy(level, right)) be.addTile(server, right);
            }
            be.currentSpan = nextDist;
            extendedNow = true;
            be.setChanged();
        }
        if (extendedNow && fromNothing) {
            level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.35f, 1.75f);
        }
        be.flushCells();
        be.updateStatus(server, blocked ? Status.OBSTRUCTED : Status.ACTIVE);
    }

    /** Field cells changed this tick: the collision index and the client follow. */
    private void flushCells() {
        if (!cellsChanged) return;
        cellsChanged = false;
        if (mode != Mode.BRIDGE) {
            reindex();
            syncToClient();
        }
    }

    /** Room seal: fills each opening of the closed room around the projector, takes back the rest. */
    private void applyRoom(ServerLevel level) {
        RoomSeal.Scan scan = RoomSeal.scan(level, worldPosition, AHConfig.ROOM_SEAL_RANGE.get(), AHConfig.ROOM_SEAL_MAX_OPENINGS.get());
        if (scan.seal() != seal) {
            seal = scan.seal();
            syncToClient();
        }
        Map<BlockPos, Direction.Axis> want = scan.seal() == RoomSeal.Seal.SEALED ? scan.openings() : Map.of();
        BridgeClaims claims = BridgeClaims.get(level);
        var it = projectedTiles.iterator();
        while (it.hasNext()) {
            BlockPos cell = it.next();
            if (want.get(cell) != roomAxes.get(cell)) {
                it.remove();
                roomAxes.remove(cell);
                claims.release(level, worldPosition, cell);
                cellsChanged = true;
            }
        }
        checkTiles(level);
        for (var e : want.entrySet()) {
            BlockPos cell = e.getKey().immutable();
            if (projectedTiles.contains(cell) || !canOccupy(level, cell)) continue;
            roomAxes.put(cell, e.getValue());
            if (!ensureTile(level, cell)) {
                roomAxes.remove(cell);
                continue;
            }
            projectedTiles.add(cell);
            cellsChanged = true;
        }
        unfilled = 0;
        for (BlockPos cell : want.keySet()) {
            if (!projectedTiles.contains(cell) || !isOwnCell(level.getBlockState(cell))) unfilled++;
        }
        if (cellsChanged) setChanged();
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

    private boolean canOccupy(Level level, BlockPos p) {
        if (!level.isLoaded(p) || isRefused(level, p)) return false;
        BlockState st = level.getBlockState(p);
        if (st.isAir() || st.is(AHTags.BRIDGE_REPLACEABLE) || isOwnCell(st)) return true;
        return level instanceof ServerLevel server && BridgeClaims.isProjectedCell(st)
                && worldPosition.equals(BridgeClaims.get(server).decider(p));
    }

    private boolean isRefused(Level level, BlockPos p) {
        Long until = refused.get(p);
        if (until == null) return false;
        if (level.getGameTime() < until) return true;
        refused.remove(p);
        return false;
    }

    /** Puts standing cells right again, and takes back those the owner may not have or a block now fills. */
    private void checkTiles(ServerLevel level) {
        Set<BlockPos> lost = new HashSet<>();
        for (BlockPos tile : projectedTiles) {
            if (canOccupy(level, tile)) ensureTile(level, tile);
            repaint(level, tile);
            // The room scan already lets go of openings that were filled in.
            boolean filled = mode != Mode.ROOM_SEAL && level.isLoaded(tile) && !canOccupy(level, tile);
            if (filled || isRefused(level, tile)) lost.add(tile);
        }
        if (lost.isEmpty()) return;
        // A walkway ends before the first row whose middle is lost, as it does when it grows up to a wall.
        int end = Integer.MAX_VALUE;
        if (mode != Mode.ROOM_SEAL) {
            Direction facing = getBlockState().getValue(BridgeProjectorBlock.FACING);
            for (BlockPos tile : lost) {
                int row = rowOf(tile);
                if (row < end && tile.equals(worldPosition.relative(facing, row))) end = row;
            }
        }
        BridgeClaims claims = BridgeClaims.get(level);
        var it = projectedTiles.iterator();
        while (it.hasNext()) {
            BlockPos tile = it.next();
            if (!lost.contains(tile) && (end == Integer.MAX_VALUE || rowOf(tile) < end)) continue;
            it.remove();
            roomAxes.remove(tile);
            granted.remove(tile);
            claims.release(level, worldPosition, tile);
        }
        if (end != Integer.MAX_VALUE) currentSpan = end - 1;
        cellsChanged = true;
        setChanged();
    }

    /** Row number of a cell, counted from the projector along its facing. */
    private int rowOf(BlockPos tile) {
        Direction facing = getBlockState().getValue(BridgeProjectorBlock.FACING);
        return Math.abs(facing.getAxis().choose(tile.getX() - worldPosition.getX(),
                tile.getY() - worldPosition.getY(), tile.getZ() - worldPosition.getZ()));
    }

    /** Adds a cell, keeping the list in row order so retraction always starts at the far end. */
    private boolean addTile(ServerLevel level, BlockPos tile) {
        if (!ensureTile(level, tile) || projectedTiles.contains(tile)) return false;
        int row = rowOf(tile);
        int i = projectedTiles.size();
        while (i > 0 && rowOf(projectedTiles.get(i - 1)) > row) i--;
        projectedTiles.add(i, tile);
        cellsChanged = true;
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
            BlockPos center = worldPosition.relative(facing, dist);
            for (int offset = -halfWidth; offset <= halfWidth; offset++) {
                BlockPos cell = center.relative(sideAxis, offset);
                if (!present.contains(cell) && canOccupy(level, cell) && addTile(level, cell)) added = true;
            }
        }
        if (added) setChanged();
    }

    private boolean ensureTile(ServerLevel level, BlockPos tile) {
        BlockState have = level.getBlockState(tile);
        BridgeClaims claims = BridgeClaims.get(level);
        BlockPos decider = claims.decider(tile);
        boolean mine = decider == null || decider.equals(worldPosition);
        boolean right = isOwnCell(have)
                && (mode == Mode.BRIDGE || !mine || have.getValue(HardlightBarrierBlock.AXIS) == paneAxis(tile));
        if (!granted.contains(tile)) {
            // The owner is asked once per cell, before anything is placed or a standing cell is taken over.
            IGridNode node = mainNode.getNode();
            UUID owner = node == null ? null : node.getOwningPlayerProfileId();
            if (!(right ? CellPlacing.mayKeep(level, tile, owner) : CellPlacing.place(level, tile, cellState(level, tile), owner))) {
                refused.put(tile.immutable(), level.getGameTime() + REFUSED_TICKS);
                return false;
            }
            granted.add(tile.immutable());
        } else if (!right && !level.setBlock(tile, cellState(level, tile), Block.UPDATE_ALL)) {
            return false;
        }
        claims.claim(worldPosition, tile);
        repaint(level, tile);
        return true;
    }

    private void retractStep(ServerLevel level, int tilesPerTick) {
        int removed = 0;
        while (!projectedTiles.isEmpty() && removed < tilesPerTick) {
            BlockPos last = projectedTiles.remove(projectedTiles.size() - 1);
            roomAxes.remove(last);
            granted.remove(last);
            BridgeClaims.get(level).release(level, worldPosition, last);
            removed++;
        }
        currentSpan = projectedTiles.isEmpty() || mode == Mode.ROOM_SEAL ? 0 : rowOf(projectedTiles.get(projectedTiles.size() - 1));
        if (removed > 0) {
            setChanged();
            cellsChanged = true;
            rescanNow = true;
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && loadedDimension != null && !loadedDimension.equals(level.dimension().location().toString())) {
            forgetCells();
        }
        if (level instanceof ServerLevel && !patternKnown) {
            // Standing cells of an older save are repainted by the next check of the tiles.
            loadingSettings = true;
            try {
                config.putSetting(BRIDGE_PATTERN, AHConfig.DEFAULT_BRIDGE_PATTERN.get());
            } finally {
                loadingSettings = false;
            }
            patternKnown = true;
            if (getBridgePattern() != BridgeTileStyle.CLASSIC) syncToClient();
        }
        if (level instanceof ServerLevel server && !projectedTiles.isEmpty()) {
            BridgeClaims claims = BridgeClaims.get(server);
            // Older saves carry their tile lists on the projector.
            for (BlockPos tile : projectedTiles) {
                claims.claim(worldPosition, tile);
            }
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

    /** The dimension this projector was saved in, until it is loaded. */
    @org.jetbrains.annotations.Nullable
    private String loadedDimension;

    /** A projector carried somewhere else (spatial storage, a block mover) starts over: its old cells are not its own. */
    private void forgetCells() {
        projectedTiles.clear();
        roomAxes.clear();
        fieldCells.clear();
        fieldCellsChanged();
        granted.clear();
        currentSpan = 0;
        rescanNow = true;
    }

    public void clearProjectedTiles() {
        if (level instanceof ServerLevel server) {
            BridgeClaims claims = BridgeClaims.get(server);
            for (BlockPos tile : projectedTiles) {
                claims.release(server, worldPosition, tile);
            }
        }
        projectedTiles.clear();
        roomAxes.clear();
        granted.clear();
        currentSpan = 0;
        setChanged();
        reindex();
        if (mode != Mode.BRIDGE) syncToClient();
    }

    private static final int MAX_DRAWN_SPAN = 64;

    /** The projector's renderer draws its themed tiles, so it stays in view as long as any of them could be. */
    @Override
    public AABB getRenderBoundingBox() {
        BlockPos pos = worldPosition;
        Direction f = getBlockState().getValue(BridgeProjectorBlock.FACING);
        double ex = f.getStepX() * (MAX_DRAWN_SPAN + 1), ey = f.getStepY() * (MAX_DRAWN_SPAN + 1), ez = f.getStepZ() * (MAX_DRAWN_SPAN + 1);
        AABB box = new AABB(pos.getX() + Math.min(0, ex), pos.getY() + Math.min(0, ey), pos.getZ() + Math.min(0, ez),
                pos.getX() + 1 + Math.max(0, ex), pos.getY() + 1 + Math.max(0, ey), pos.getZ() + 1 + Math.max(0, ez))
                .inflate(Math.max(2.0, getBridgeHalfWidth() + 1.0));
        // Room seal panes can stand on any side of the projector.
        AABB field = fieldBox();
        return field == null ? box : box.minmax(field);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        config.writeToNBT(tag);
        tag.putString("Status", status.name());
        tag.putLong("SavedAt", worldPosition.asLong());
        if (level != null) tag.putString("SavedIn", level.dimension().location().toString());
        tag.putInt("CurrentSpan", currentSpan);
        tag.putString("WallAxis", wallAxis.getSerializedName());
        ListTag tiles = new ListTag();
        for (BlockPos p : projectedTiles) tiles.add(PosTag.write(p));
        tag.put("ProjectedTiles", tiles);
        tag.putString("Seal", seal.name());
        ListTag axes = new ListTag();
        for (var e : roomAxes.entrySet()) {
            BlockPos p = e.getKey();
            axes.add(new IntArrayTag(new int[]{p.getX(), p.getY(), p.getZ(), e.getValue().ordinal()}));
        }
        tag.put("RoomAxes", axes);
        ListTag players = new ListTag();
        for (UUID id : allowed) players.add(StringTag.valueOf(id.toString()));
        tag.put("Allowed", players);
        ListTag hand = new ListTag();
        for (UUID id : addedByHand) hand.add(StringTag.valueOf(id.toString()));
        tag.put("AllowedByHand", hand);
    }

    private static void readIds(ListTag list, Set<UUID> into) {
        into.clear();
        for (int i = 0; i < list.size(); i++) {
            try {
                into.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    /** Clients get the field cells this projector decides over, for collision. The full cell lists stay on the server. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        for (String key : new String[]{"ProjectedTiles", "RoomAxes", "AllowedByHand", "CurrentSpan", "SavedAt", "SavedIn"}) tag.remove(key);
        if (!fieldCells.isEmpty()) tag.putLongArray("FieldCells", fieldCells.stream().mapToLong(BlockPos::asLong).toArray());
        return tag;
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        loadingSettings = true;
        try {
            config.readFromNBT(tag);
            // Projectors saved before the window buttons kept these two as their own fields.
            if (!tag.contains(Settings.REDSTONE_CONTROLLED.getName())) {
                config.putSetting(Settings.REDSTONE_CONTROLLED,
                        tag.getBoolean("InvertRedstone") ? RedstoneMode.HIGH_SIGNAL : RedstoneMode.LOW_SIGNAL);
                // Before 1.1.0 every projector answered redstone without a card. A placed one gets a Redstone Card in
                // a free slot so it keeps doing what it did.
                giveLegacyRedstoneCard();
            }
            if (!tag.contains(PROJECTOR_MODE.getName())) {
                config.putSetting(PROJECTOR_MODE, Mode.parse(tag.getString("Mode")));
            }
            patternKnown = tag.contains(BRIDGE_PATTERN.getName());
            if (!patternKnown || !BridgeTileStyle.isName(tag.getString(BRIDGE_PATTERN.getName()))) {
                config.putSetting(BRIDGE_PATTERN, BridgeTileStyle.CLASSIC);
            }
        } finally {
            loadingSettings = false;
        }
        try {
            status = Status.valueOf(tag.getString("Status"));
        } catch (Exception e) {
            status = Status.UNPOWERED;
        }
        currentSpan = tag.getInt("CurrentSpan");
        wallAxis = "z".equals(tag.getString("WallAxis")) ? Direction.Axis.Z : Direction.Axis.X;
        granted.clear();
        refused.clear();
        projectedTiles.clear();
        if (tag.contains("ProjectedTiles", Tag.TAG_LIST)) {
            ListTag tiles = tag.getList("ProjectedTiles", Tag.TAG_INT_ARRAY);
            for (int i = 0; i < tiles.size(); i++) {
                int[] arr = tiles.getIntArray(i);
                if (arr.length == 3) projectedTiles.add(new BlockPos(arr[0], arr[1], arr[2]));
            }
        }
        mode = config.getSetting(PROJECTOR_MODE);
        try {
            seal = RoomSeal.Seal.valueOf(tag.getString("Seal"));
        } catch (Exception e) {
            seal = RoomSeal.Seal.NONE;
        }
        roomAxes.clear();
        ListTag axes = tag.getList("RoomAxes", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < axes.size(); i++) {
            int[] a = axes.getIntArray(i);
            if (a.length == 4) roomAxes.put(new BlockPos(a[0], a[1], a[2]), Direction.Axis.values()[Math.floorMod(a[3], 3)]);
        }
        readIds(tag.getList("Allowed", Tag.TAG_STRING), allowed);
        readIds(tag.getList("AllowedByHand", Tag.TAG_STRING), addedByHand);
        fieldCells.clear();
        for (long cell : tag.getLongArray("FieldCells")) fieldCells.add(BlockPos.of(cell));
        fieldCellsChanged();
        loadedDimension = tag.contains("SavedIn") ? tag.getString("SavedIn") : null;
        if (tag.contains("SavedAt") && tag.getLong("SavedAt") != worldPosition.asLong()) forgetCells();
        reindex();
    }
}

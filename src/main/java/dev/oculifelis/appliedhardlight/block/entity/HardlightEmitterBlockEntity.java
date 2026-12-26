package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.IStackWatcher;
import appeng.api.networking.storage.IStorageWatcherNode;
import appeng.api.stacks.AEKey;
import dev.oculifelis.appliedhardlight.compat.KeyDisplay;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.network.AHNetwork;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class HardlightEmitterBlockEntity extends UpgradableHardlightGridBE {
    public record FlyingPacket(ItemStack stack, long spawnGameTime, int durationTicks) {}

    @Nullable
    private BlockPos nextHopPos;
    public static final int CAPACITY_SLOTS = 1;
    private boolean beamActive = false;
    /** Whether the network has power. The beam goes dark without it, as AE2 machines do. */
    private boolean beamPowered = false;
    private final List<BlockPos> resolvedPath = new ArrayList<>();
    @Nullable
    private IGridConnection opticalConnection;
    private int tickCounter = 0;
    private long lastPacketSentTick = 0;
    private final Deque<FlyingPacket> clientPackets = new ArrayDeque<>();

    public HardlightEmitterBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.HARDLIGHT_EMITTER.get(), pos, state, 4.0, CAPACITY_SLOTS, "DenseMode");
        configurePacketWatcher(mainNode);
    }

    private void configurePacketWatcher(IManagedGridNode node) {
        node.addService(IStorageWatcherNode.class, new IStorageWatcherNode() {
            @Override
            public void updateWatcher(IStackWatcher newWatcher) {
                newWatcher.reset();
                newWatcher.setWatchAll(true);
            }

            @Override
            public void onStackChange(AEKey what, long amount) {
                onNetworkTraffic(what);
            }
        });
    }

    private void onNetworkTraffic(AEKey what) {
        if (level instanceof ServerLevel sl && isBeamLit() && !resolvedPath.isEmpty()) {
            long now = sl.getGameTime();
            if (now - lastPacketSentTick < 6) return;
            lastPacketSentTick = now;
            // Every stack type rides the beam: items as themselves, fluids and add-on types by their icon.
            ItemStack visual = KeyDisplay.displayStack(what);
            PacketDistributor.sendToPlayersTrackingChunk(sl, sl.getChunkAt(worldPosition).getPos(),
                    new AHNetwork.BeamPacketPulse(worldPosition, visual));
        }
    }

    public void spawnClientPacket(ItemStack stack) {
        if (level == null) return;
        int cap = AHConfig.MAX_VISIBLE_PACKETS_PER_BEAM.get();
        while (clientPackets.size() >= cap) {
            clientPackets.pollFirst();
        }
        int totalDist = Math.max(4, estimatePathLength());
        int duration = Math.max(10, Math.min(60, totalDist * 2));
        clientPackets.addLast(new FlyingPacket(stack, level.getGameTime(), duration));
    }

    public Deque<FlyingPacket> getClientPackets() {
        if (level != null) {
            long now = level.getGameTime();
            while (!clientPackets.isEmpty() && now - clientPackets.peekFirst().spawnGameTime() > clientPackets.peekFirst().durationTicks()) {
                clientPackets.pollFirst();
            }
        }
        return clientPackets;
    }

    private int estimatePathLength() {
        if (resolvedPath.size() < 2) return 8;
        double sum = 0;
        for (int i = 0; i < resolvedPath.size() - 1; i++) {
            sum += Math.sqrt(resolvedPath.get(i).distSqr(resolvedPath.get(i + 1)));
        }
        return (int) Math.ceil(sum);
    }

    public void setNextHopPos(@Nullable BlockPos pos) {
        destroyOpticalConnection();
        this.nextHopPos = pos;
        this.beamActive = false;
        this.resolvedPath.clear();
        setChanged();
        refreshOpticalLink();
        syncToClient();
    }

    @Nullable
    public BlockPos getNextHopPos() {
        return nextHopPos;
    }

    public boolean isDenseMode() {
        return getCapacityCardCount() > 0;
    }

    private void applyCapacityFlags() {
        if (isDenseMode()) {
            mainNode.setFlags(GridFlags.REQUIRE_CHANNEL, GridFlags.DENSE_CAPACITY);
        } else {
            mainNode.setFlags(GridFlags.REQUIRE_CHANNEL);
        }
    }

    @Override
    protected void capacityCardsChanged(ServerLevel server) {
        if (!mainNode.isReady()) {
            applyCapacityFlags();
            return;
        }

        // AE2 reads capacity flags when it creates the node.
        CompoundTag savedNode = new CompoundTag();
        mainNode.saveToNBT(savedNode);
        destroyOpticalConnection();
        mainNode.destroy();
        mainNode = createManagedNode(AHConfig.EMITTER_BASE_POWER.get());
        configurePacketWatcher(mainNode);
        applyCapacityFlags();
        mainNode.loadFromNBT(savedNode);
        mainNode.create(server, worldPosition);
        refreshOpticalLink();
    }

    /** True while the route reaches a receiver, with or without power. */
    public boolean isBeamActive() {
        return beamActive;
    }

    /** True while the beam shows: the route reaches a receiver and the network has power. */
    public boolean isBeamLit() {
        return beamActive && beamPowered;
    }

    @Override
    protected void onGridStateChanged(IGridNodeListener.State state) {
        beamPowered = mainNode.isPowered();
        super.onGridStateChanged(state);
    }

    /** True when any straight segment of the path passes within {@code max} blocks of the point (beam culling). */
    public static boolean pathWithin(List<BlockPos> path, net.minecraft.world.phys.Vec3 camera, double max) {
        double maxSq = max * max;
        for (int i = 0; i + 1 < path.size(); i++) {
            var a = net.minecraft.world.phys.Vec3.atCenterOf(path.get(i));
            var ab = net.minecraft.world.phys.Vec3.atCenterOf(path.get(i + 1)).subtract(a);
            double len = ab.lengthSqr();
            double t = len < 1.0E-6 ? 0.0 : Math.max(0.0, Math.min(1.0, camera.subtract(a).dot(ab) / len));
            if (a.add(ab.scale(t)).distanceToSqr(camera) <= maxSq) return true;
        }
        return false;
    }

    public List<BlockPos> getResolvedPath() {
        return resolvedPath;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HardlightEmitterBlockEntity be) {
        if (level.isClientSide) return;
        be.tickCounter++;
        if (be.tickCounter % 20 == 0) {
            be.refreshOpticalLink();
        }
    }

    public void refreshOpticalLink() {
        if (level == null || level.isClientSide || !mainNode.isReady()) return;
        if (nextHopPos == null) {
            destroyOpticalConnection();
            mainNode.setIdlePowerUsage(AHConfig.EMITTER_BASE_POWER.get());
            if (beamActive || !resolvedPath.isEmpty()) {
                beamActive = false;
                resolvedPath.clear();
                syncToClient();
            }
            return;
        }

        int maxRange = AHConfig.MAX_BEAM_RANGE.get();
        int maxHops = AHConfig.MAX_MIRROR_HOPS.get();
        List<BlockPos> path = new ArrayList<>();
        path.add(worldPosition);

        BlockPos curr = worldPosition;
        BlockPos next = nextHopPos;
        HardlightEmitterBlockEntity targetEmitter = null;
        List<FluixMirrorBlockEntity> mirrors = new ArrayList<>();

        for (int hop = 0; hop <= maxHops; hop++) {
            if (next == null || next.equals(curr) || path.contains(next)) break;
            if (curr.distSqr(next) > (double) maxRange * maxRange) break;
            if (!level.isLoaded(next)) break;
            if (!hasClearLineOfSight(level, curr, next)) break;

            path.add(next);
            var be = level.getBlockEntity(next);
            if (be instanceof HardlightEmitterBlockEntity other) {
                targetEmitter = other;
                break;
            } else if (be instanceof FluixMirrorBlockEntity mirror) {
                mirrors.add(mirror);
                curr = next;
                next = mirror.getNextTargetPos();
            } else {
                break;
            }
        }

        boolean wasActive = beamActive;
        boolean wasPowered = beamPowered;
        List<BlockPos> before = List.copyOf(resolvedPath);

        if (targetEmitter != null && targetEmitter.getMainNode().isReady()) {
            IGridNode nodeA = mainNode.getNode();
            IGridNode nodeB = targetEmitter.getMainNode().getNode();
            if (nodeA != null && nodeB != null && nodeA != nodeB) {
                if (opticalConnection == null || !isConnectionValid(opticalConnection, nodeA, nodeB)) {
                    destroyOpticalConnection();
                    if (!alreadyConnected(nodeA, nodeB)) {
                        try {
                            opticalConnection = GridHelper.createConnection(nodeA, nodeB);
                        } catch (IllegalArgumentException | IllegalStateException ignored) {
                            opticalConnection = null;
                        }
                    }
                }
                beamActive = true;
                resolvedPath.clear();
                resolvedPath.addAll(path);
                // Read after the link is made: it may have just joined a powered network.
                beamPowered = mainNode.isPowered();
                // mirrors light only once the whole route reaches a receiver and has power
                if (beamPowered) for (FluixMirrorBlockEntity m : mirrors) m.setLit(themeId);
                double len = estimatePathLength();
                mainNode.setIdlePowerUsage(AHConfig.EMITTER_BASE_POWER.get() + len * AHConfig.EMITTER_POWER_PER_BLOCK.get());
            } else {
                destroyOpticalConnection();
                beamActive = false;
                resolvedPath.clear();
                mainNode.setIdlePowerUsage(AHConfig.EMITTER_BASE_POWER.get());
            }
        } else {
            destroyOpticalConnection();
            beamActive = false;
            resolvedPath.clear();
            mainNode.setIdlePowerUsage(AHConfig.EMITTER_BASE_POWER.get());
        }

        // compare what clients see; an unresolved attempt always differs from the cleared path
        if (wasActive != beamActive || wasPowered != beamPowered || !before.equals(resolvedPath)) {
            syncToClient();
        }
    }

    private static boolean alreadyConnected(IGridNode a, IGridNode b) {
        for (IGridConnection conn : a.getConnections()) {
            if (conn.getOtherSide(a) == b) return true;
        }
        return false;
    }

    private static boolean isConnectionValid(IGridConnection conn, IGridNode a, IGridNode b) {
        return (conn.a() == a && conn.b() == b) || (conn.a() == b && conn.b() == a);
    }

    private void destroyOpticalConnection() {
        if (opticalConnection != null) {
            // An emitter that was removed has already taken the link off both ends. Destroying the link again would make
            // AE2 build a network around the removed emitter, and nothing would ever take that network away.
            if (opticalConnection.a().getConnections().contains(opticalConnection)) {
                try {
                    opticalConnection.destroy();
                } catch (Exception ignored) {
                }
            }
            opticalConnection = null;
        }
    }

    public static boolean hasClearLineOfSight(Level level, BlockPos from, BlockPos to) {
        if (from.distSqr(to) < 0.25) return false;
        return firstBlocker(level, from, to) == null;
    }

    /** First block between the two block centres that stops a beam, or null when the way is clear. */
    @Nullable
    public static BlockPos firstBlocker(Level level, BlockPos from, BlockPos to) {
        if (from.equals(to)) return null;
        // Visit every block the line between the two centres passes through, in order.
        int x = from.getX(), y = from.getY(), z = from.getZ();
        int dx = to.getX() - x, dy = to.getY() - y, dz = to.getZ() - z;
        int sx = Integer.signum(dx), sy = Integer.signum(dy), sz = Integer.signum(dz);
        double stepX = dx == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dx);
        double stepY = dy == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dy);
        double stepZ = dz == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dz);
        double nextX = stepX * 0.5, nextY = stepY * 0.5, nextZ = stepZ * 0.5;
        final double eps = 1.0e-9;
        while (true) {
            double t = Math.min(nextX, Math.min(nextY, nextZ));
            if (t >= 1.0 - eps) return null;
            if (nextX <= t + eps) { x += sx; nextX += stepX; }
            if (nextY <= t + eps) { y += sy; nextY += stepY; }
            if (nextZ <= t + eps) { z += sz; nextZ += stepZ; }
            BlockPos p = new BlockPos(x, y, z);
            if (p.equals(to)) return null;
            // An unloaded block counts as blocking, so a check never loads a chunk.
            if (!level.isLoaded(p)) return p;
            BlockState st = level.getBlockState(p);
            if (!st.isAir() && !st.is(AHTags.BEAM_PASSABLE)) return p;
        }
    }

    @Override
    public void setRemoved() {
        destroyOpticalConnection();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        destroyOpticalConnection();
        super.onChunkUnloaded();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (nextHopPos != null) {
            tag.put("NextHop", NbtUtils.writeBlockPos(nextHopPos));
        }
        tag.putBoolean("BeamActive", beamActive);
        tag.putBoolean("BeamPowered", beamPowered);
        ListTag pathList = new ListTag();
        for (BlockPos p : resolvedPath) {
            pathList.add(NbtUtils.writeBlockPos(p));
        }
        tag.put("ResolvedPath", pathList);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        nextHopPos = tag.contains("NextHop") ? NbtUtils.readBlockPos(tag, "NextHop").orElse(null) : null;
        if (!mainNode.isReady()) {
            applyCapacityFlags();
        }
        beamActive = tag.getBoolean("BeamActive");
        beamPowered = tag.getBoolean("BeamPowered");
        resolvedPath.clear();
        if (tag.contains("ResolvedPath", Tag.TAG_LIST)) {
            ListTag pathList = tag.getList("ResolvedPath", Tag.TAG_INT_ARRAY);
            for (int i = 0; i < pathList.size(); i++) {
                int[] arr = pathList.getIntArray(i);
                if (arr.length == 3) {
                    resolvedPath.add(new BlockPos(arr[0], arr[1], arr[2]));
                }
            }
        }
    }
}

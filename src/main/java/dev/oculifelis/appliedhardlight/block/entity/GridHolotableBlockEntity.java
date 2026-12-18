package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import appeng.parts.AEBasePart;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GridHolotableBlockEntity extends AbstractHardlightGridBE {
    // Packed 4 ints per node: [dx, dy, dz, loadTier]
    private int[] packedNodes = new int[0];
    // Packed 3 ints per edge: [nodeIdxA, nodeIdxB, loadTier]
    private int[] packedEdges = new int[0];
    private int totalGridChannels = 0;
    private int zoomLevel = 0; // 0 = 1.0x, 1 = 1.5x, 2 = 2.0x
    private int tickCounter = 0;

    public GridHolotableBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.GRID_HOLOTABLE.get(), pos, state, 6.0, true);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, GridHolotableBlockEntity be) {
        if (level.isClientSide) return;
        be.tickCounter++;
        if (be.tickCounter % 40 != 0) return;
        be.rescanGrid();
    }

    public void cycleZoom(Player player) {
        zoomLevel = (zoomLevel + 1) % 3;
        rescanGrid();
        syncToClient();
        String label = zoomLevel == 0 ? "1.0x" : (zoomLevel == 1 ? "1.5x" : "2.0x");
        player.displayClientMessage(Component.translatable("message.appliedhardlight.holotable_zoom", label), true);
    }

    public float getZoomMultiplier() {
        return zoomLevel == 0 ? 1.0f : (zoomLevel == 1 ? 1.5f : 2.0f);
    }

    public void rescanGrid() {
        IGrid grid = mainNode.getGrid();
        if (grid == null || !mainNode.isOnline()) {
            if (packedNodes.length > 0 || packedEdges.length > 0) {
                packedNodes = new int[0];
                packedEdges = new int[0];
                totalGridChannels = 0;
                syncToClient();
            }
            return;
        }

        int radius = AHConfig.HOLOTABLE_SCAN_RADIUS.get();
        double rSq = (double) radius * radius;
        List<Integer> nodeList = new ArrayList<>();
        Map<IGridNode, Integer> nodeIndex = new HashMap<>();

        for (IGridNode node : grid.getNodes()) {
            // Cables and other parts own their nodes themselves; place them at their cable bus.
            if (hostOf(node.getOwner()) instanceof BlockEntity ownerBe && ownerBe.getLevel() == level) {
                BlockPos p = ownerBe.getBlockPos();
                if (p.distSqr(worldPosition) > rSq) continue;
                int used = node.getUsedChannels();
                int max = Math.max(1, node.getMaxChannels());
                int tier;
                if (!node.meetsChannelRequirements() || used > max) tier = 2;
                else if (used * 4 >= max * 3) tier = 1;
                else tier = 0;

                int idx = nodeList.size() / 4;
                nodeIndex.put(node, idx);
                nodeList.add(p.getX() - worldPosition.getX());
                nodeList.add(p.getY() - worldPosition.getY());
                nodeList.add(p.getZ() - worldPosition.getZ());
                nodeList.add(tier);
                if (idx >= 255) break;
            }
        }

        List<Integer> edgeList = new ArrayList<>();
        for (var entry : nodeIndex.entrySet()) {
            IGridNode a = entry.getKey();
            int idxA = entry.getValue();
            for (IGridConnection conn : a.getConnections()) {
                IGridNode b = conn.getOtherSide(a);
                Integer idxB = nodeIndex.get(b);
                if (idxB != null && idxB > idxA) {
                    int used = conn.getUsedChannels();
                    int max = Math.max(1, Math.min(a.getMaxChannels(), b.getMaxChannels()));
                    int tier = used > max ? 2 : (used * 4 >= max * 3 ? 1 : 0);
                    edgeList.add(idxA);
                    edgeList.add(idxB);
                    edgeList.add(tier);
                    if (edgeList.size() >= 1536) break;
                }
            }
        }

        int[] nextNodes = nodeList.stream().mapToInt(Integer::intValue).toArray();
        int[] nextEdges = edgeList.stream().mapToInt(Integer::intValue).toArray();
        int usedTotal = grid.getPathingService().getUsedChannels();

        if (!Arrays.equals(packedNodes, nextNodes) || !Arrays.equals(packedEdges, nextEdges) || totalGridChannels != usedTotal) {
            packedNodes = nextNodes;
            packedEdges = nextEdges;
            totalGridChannels = usedTotal;
            syncToClient();
        }
    }

    @Nullable
    private static BlockEntity hostOf(Object owner) {
        if (owner instanceof BlockEntity be) return be;
        if (owner instanceof AEBasePart part) return part.getBlockEntity();
        return null;
    }

    public int[] getPackedNodes() { return packedNodes; }
    public int[] getPackedEdges() { return packedEdges; }
    public int getTotalGridChannels() { return totalGridChannels; }
    public int getNodeCount() { return packedNodes.length / 4; }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putIntArray("PackedNodes", packedNodes);
        tag.putIntArray("PackedEdges", packedEdges);
        tag.putInt("TotalChannels", totalGridChannels);
        tag.putInt("ZoomLevel", zoomLevel);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        packedNodes = tag.getIntArray("PackedNodes");
        packedEdges = tag.getIntArray("PackedEdges");
        totalGridChannels = tag.getInt("TotalChannels");
        zoomLevel = Math.floorMod(tag.getInt("ZoomLevel"), 3);
    }
}

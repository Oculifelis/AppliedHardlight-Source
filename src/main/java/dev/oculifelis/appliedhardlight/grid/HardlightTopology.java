package dev.oculifelis.appliedhardlight.grid;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridService;
import appeng.api.networking.IGridServiceProvider;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

/**
 * A grid service that counts node changes, so local displays can keep their list of nearby machines and only
 * walk the whole grid again after a node joins or leaves it.
 */
public final class HardlightTopology implements IGridService, IGridServiceProvider {
    private long generation;

    public HardlightTopology(IGrid grid) {}

    @Override
    public void addNode(IGridNode gridNode, @Nullable CompoundTag savedData) {
        generation++;
    }

    @Override
    public void removeNode(IGridNode gridNode) {
        generation++;
    }

    public long generation() {
        return generation;
    }

    /** A grid's topology service, or null on a grid made before it was registered. */
    @Nullable
    public static HardlightTopology of(IGrid grid) {
        try {
            return grid.getService(HardlightTopology.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** True when {@code seen}/{@code generation} still describe this grid's nodes. */
    public static boolean unchanged(@Nullable HardlightTopology now, @Nullable HardlightTopology seen, long generation) {
        return now != null && now == seen && now.generation == generation;
    }
}

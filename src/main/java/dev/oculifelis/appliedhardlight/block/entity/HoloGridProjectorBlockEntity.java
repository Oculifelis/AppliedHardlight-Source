package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.networking.IGrid;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Holo Grid Projector: beams a hovering grid of stock holograms above itself, up to 4 across and 2 high, paging
 * through more. With an empty filter it shows the network's most-stocked items; otherwise it shows the filter list
 * in order. The list is set in its window's config slots, like an AE2 interface's config row.
 */
public class HoloGridProjectorBlockEntity extends AbstractHardlightGridBE {
    public static final int MAX_FILTER = 18;
    public static final int COLUMNS = 4;
    public static final int ROWS = 2;
    private static final int TOP_LINES = 32;

    private final List<AEKey> filter = new ArrayList<>();
    private List<HoloStock.Line> lines = List.of();
    private int tickCounter;

    public HoloGridProjectorBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.HOLO_GRID_PROJECTOR.get(), pos, state, 1.0, false);
    }

    public List<AEKey> getFilter() { return List.copyOf(filter); }
    public List<HoloStock.Line> getLines() { return lines; }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HoloGridProjectorBlockEntity be) {
        if (level.isClientSide) return;
        if (be.tickCounter++ % 20 != 0) return;
        IGrid grid = be.mainNode.getGrid();
        List<HoloStock.Line> next;
        if (grid == null || !be.mainNode.isActive()) next = List.of();
        else next = be.filter.isEmpty() ? HoloStock.top(grid, TOP_LINES) : HoloStock.amounts(grid, be.filter);
        if (!HoloStock.same(next, be.lines)) {
            be.lines = next;
            be.syncToClient();
        }
    }

    /** Adds the stack type to the filter, or takes it off when it is already there. */
    public boolean toggle(@Nullable AEKey key) {
        if (key == null) return false;
        if (filter.remove(key)) {
            tickCounter = 0;
            syncToClient();
            return true;
        }
        if (filter.size() >= MAX_FILTER) return false;
        filter.add(key);
        tickCounter = 0;
        syncToClient();
        return true;
    }

    /** Sets the filter list from the window's config slots, in slot order. */
    public void setFilter(List<AEKey> keys) {
        filter.clear();
        for (AEKey k : keys) if (k != null && !filter.contains(k) && filter.size() < MAX_FILTER) filter.add(k);
        tickCounter = 0;
        setChanged();
        syncToClient();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (AEKey k : filter) list.add(k.toTagGeneric(registries));
        tag.put("Filter", list);
        tag.put("Lines", HoloStock.save(lines, registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        filter.clear();
        ListTag list = tag.getList("Filter", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            AEKey k = AEKey.fromTagGeneric(registries, list.getCompound(i));
            if (k != null) filter.add(k);
        }
        lines = HoloStock.load(tag, "Lines", registries);
    }
}

package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.networking.IGrid;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.helpers.IConfigInvHost;
import appeng.util.ConfigInventory;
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
public class HoloGridProjectorBlockEntity extends AbstractHardlightGridBE implements IConfigInvHost {
    public static final int MAX_FILTER = 18;
    public static final int COLUMNS = 4;
    public static final int ROWS = 2;
    private static final int TOP_LINES = 32;

    /** The config slots. Every open window works on this one list, and a Memory Card copies it, as on an AE2 interface. */
    private final ConfigInventory config = ConfigInventory.configTypes(MAX_FILTER).changeListener(this::onConfigChanged).build();
    private List<HoloStock.Line> lines = List.of();
    private int tickCounter;

    public HoloGridProjectorBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.HOLO_GRID_PROJECTOR.get(), pos, state, 1.0, false);
    }

    @Override
    public ConfigInventory getConfig() { return config; }

    private void onConfigChanged() {
        if (level == null || level.isClientSide) return;
        tickCounter = 0;
        setChanged();
    }

    /** The stacks to show, in slot order, each once. */
    public List<AEKey> getFilter() {
        List<AEKey> keys = new ArrayList<>();
        for (int i = 0; i < config.size(); i++) {
            AEKey key = config.getKey(i);
            if (key != null && !keys.contains(key)) keys.add(key);
        }
        return keys;
    }

    public List<HoloStock.Line> getLines() { return lines; }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HoloGridProjectorBlockEntity be) {
        if (level.isClientSide) return;
        if (be.tickCounter++ % 20 != 0) return;
        IGrid grid = be.mainNode.getGrid();
        List<HoloStock.Line> next;
        if (grid == null || !be.mainNode.isActive()) next = List.of();
        else {
            List<AEKey> filter = be.getFilter();
            next = filter.isEmpty() ? HoloStock.top(grid, TOP_LINES) : HoloStock.amounts(grid, filter);
        }
        if (!HoloStock.same(next, be.lines)) {
            be.lines = next;
            be.syncToClient();
        }
    }

    /** Adds the stack type to the filter, or takes it off when it is already there. */
    public boolean toggle(@Nullable AEKey key) {
        if (key == null) return false;
        boolean taken = false;
        int free = -1;
        for (int i = 0; i < config.size(); i++) {
            AEKey have = config.getKey(i);
            if (key.equals(have)) {
                config.setStack(i, null);
                taken = true;
            } else if (have == null && free < 0) {
                free = i;
            }
        }
        if (taken) return true;
        if (free < 0) return false;
        config.setStack(free, new GenericStack(key, 0));
        return true;
    }

    /** Sets the whole list, one slot each from the first. */
    public void setFilter(List<AEKey> keys) {
        List<AEKey> once = new ArrayList<>();
        for (AEKey k : keys) if (k != null && !once.contains(k) && once.size() < MAX_FILTER) once.add(k);
        config.beginBatch();
        try {
            for (int i = 0; i < config.size(); i++) config.setStack(i, i < once.size() ? new GenericStack(once.get(i), 0) : null);
        } finally {
            config.endBatch();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        config.writeToChildTag(tag, "config", registries);
        tag.put("Lines", HoloStock.save(lines, registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Filter", Tag.TAG_LIST)) {
            // Saves from before the slots were kept as slots.
            List<AEKey> keys = new ArrayList<>();
            ListTag list = tag.getList("Filter", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) keys.add(AEKey.fromTagGeneric(registries, list.getCompound(i)));
            setFilter(keys);
        } else {
            config.readFromChildTag(tag, "config", registries);
        }
        lines = HoloStock.load(tag, "Lines", registries);
    }
}

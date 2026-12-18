package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Holo Sign panel. Given a stack type (right-click with it) it is a single-item sign: icon, live count and a
 * rising/falling arrow, and a left-click takes one out. Panels with nothing set join their empty neighbours on the
 * same wall into one screen of up to 8x4 panels that lists the network's most-stocked items and pages through the
 * rest. The bottom-left panel of a screen (as seen from the front) holds the list for the whole screen.
 */
public class HoloSignBlockEntity extends AbstractHardlightGridBE {
    public static final int MAX_WIDTH = 8;
    public static final int MAX_HEIGHT = 4;
    /** Stock lines a screen keeps for paging. */
    public static final int MAX_LINES = 64;
    private static final int TREND_TICKS = 100;

    @Nullable private AEKey key;
    private long amount;
    private long lastSample = -1;
    private int trend;
    private int width, height;
    private List<HoloStock.Line> lines = List.of();
    private int tickCounter;

    public HoloSignBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.HOLO_SIGN.get(), pos, state, 0.5, false);
    }

    @Nullable public AEKey getKey() { return key; }
    public long getAmount() { return amount; }
    /** 1 rising, -1 falling, 0 steady, over the last five seconds. */
    public int getTrend() { return trend; }
    public int getScreenWidth() { return width; }
    public int getScreenHeight() { return height; }
    public List<HoloStock.Line> getLines() { return lines; }
    public boolean isScreenOrigin() { return key == null && width > 0; }

    public void setKey(@Nullable AEKey next) {
        key = next;
        amount = 0;
        lastSample = -1;
        trend = 0;
        lines = List.of();
        width = height = 0;
        syncToClient();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HoloSignBlockEntity be) {
        if (level.isClientSide) return;
        be.tickCounter++;
        if (be.tickCounter % 20 != 1) return;
        IGrid grid = be.mainNode.getGrid();
        boolean online = grid != null && be.mainNode.isActive();
        boolean dirty = false;
        if (be.key != null) {
            long now = online ? grid.getStorageService().getCachedInventory().get(be.key) : 0;
            if (now != be.amount) {
                be.amount = now;
                dirty = true;
            }
            if (be.lastSample < 0) {
                be.lastSample = now;
            } else if (be.tickCounter % TREND_TICKS == 1) {
                int t = Long.compare(now, be.lastSample);
                be.lastSample = now;
                if (t != be.trend) {
                    be.trend = t;
                    dirty = true;
                }
            }
        } else {
            int[] size = be.screenSize(level, state);
            if (size[0] != be.width || size[1] != be.height) {
                be.width = size[0];
                be.height = size[1];
                dirty = true;
            }
            List<HoloStock.Line> next = be.width > 0 && online ? HoloStock.top(grid, MAX_LINES) : List.of();
            if (!HoloStock.same(next, be.lines)) {
                be.lines = next;
                dirty = true;
            }
        }
        if (dirty) be.syncToClient();
    }

    /** True for an empty Holo Sign panel on the same wall, facing the same way. */
    private static boolean blank(Level level, BlockPos p, Direction facing) {
        BlockState st = level.getBlockState(p);
        return st.is(AHBlocks.HOLO_SIGN.get()) && st.getValue(HoloSignBlock.FACING) == facing
                && level.getBlockEntity(p) instanceof HoloSignBlockEntity be && be.key == null;
    }

    /**
     * Width and height of the screen this panel starts, or 0x0 when it is not a screen's bottom-left panel.
     * The screen is the largest rectangle of empty panels going right and up from it, capped at 8x4.
     */
    public int[] screenSize(Level level, BlockState state) {
        Direction facing = state.getValue(HoloSignBlock.FACING);
        Direction right = HoloSignBlock.right(facing);
        if (blank(level, worldPosition.relative(right.getOpposite()), facing) || blank(level, worldPosition.below(), facing)) {
            return new int[]{0, 0};
        }
        int w = 1;
        while (w < MAX_WIDTH && blank(level, worldPosition.relative(right, w), facing)) w++;
        int h = 1;
        rows:
        while (h < MAX_HEIGHT) {
            for (int i = 0; i < w; i++) {
                if (!blank(level, worldPosition.relative(right, i).above(h), facing)) break rows;
            }
            h++;
        }
        return new int[]{w, h};
    }

    /** Client guess of whether a right-click is used, from synced state only. */
    public boolean wouldHandle(ItemStack held, boolean sneaking) {
        if (held.isEmpty()) return sneaking && key != null;
        return key == null || key.equals(AEItemKey.of(held));
    }

    public boolean handleRightClick(Player player, ItemStack held, boolean sneaking) {
        if (level == null) return false;
        if (level.isClientSide) return wouldHandle(held, sneaking);
        if (held.isEmpty()) {
            if (sneaking && key != null) {
                setKey(null);
                return true;
            }
            return false;
        }
        if (key == null) {
            AEKey contained = sneaking ? null : HoloPedestalBlockEntity.containedKey(held);
            setKey(contained != null ? contained : AEItemKey.of(held));
            return true;
        }
        IGrid grid = mainNode.getGrid();
        if (grid != null && mainNode.isActive() && key instanceof AEItemKey ik && ik.matches(held)) {
            long inserted = grid.getStorageService().getInventory().insert(ik, held.getCount(), Actionable.MODULATE,
                    IActionSource.ofPlayer(player, this));
            if (inserted > 0) {
                held.shrink((int) inserted);
                level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4f, 1.3f);
                return true;
            }
        }
        return false;
    }

    public void handleLeftClick(Player player) {
        if (level == null || level.isClientSide || !(key instanceof AEItemKey itemKey)) return;
        IGrid grid = mainNode.getGrid();
        if (grid == null || !mainNode.isActive()) return;
        int want = player.isShiftKeyDown() ? itemKey.getMaxStackSize() : 1;
        long got = grid.getStorageService().getInventory().extract(itemKey, want, Actionable.MODULATE,
                IActionSource.ofPlayer(player, this));
        if (got > 0) {
            ItemStack out = itemKey.toStack((int) got);
            if (!player.getInventory().add(out)) player.drop(out, false);
            level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5f, 1.15f);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (key != null) tag.put("Key", key.toTagGeneric(registries));
        tag.putLong("Amount", amount);
        tag.putInt("Trend", trend);
        tag.putInt("Width", width);
        tag.putInt("Height", height);
        tag.put("Lines", HoloStock.save(lines, registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        key = tag.contains("Key", Tag.TAG_COMPOUND) ? AEKey.fromTagGeneric(registries, tag.getCompound("Key")) : null;
        amount = tag.getLong("Amount");
        trend = tag.getInt("Trend");
        width = tag.getInt("Width");
        height = tag.getInt("Height");
        lines = HoloStock.load(tag, "Lines", registries);
    }
}

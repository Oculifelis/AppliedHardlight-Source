package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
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
 * same wall into one screen that lists the network's most-stocked items and pages through the rest. A screen of any
 * shape is cut into rectangles of up to 8x4 panels; the bottom-left panel of each rectangle (as seen from the front)
 * holds the list and draws that rectangle's part of it, so the list runs on from one rectangle into the next.
 */
public class HoloSignBlockEntity extends AbstractHardlightGridBE {
    public static final int MAX_WIDTH = 8;
    public static final int MAX_HEIGHT = 4;
    /** Stock lines a screen keeps for paging. */
    public static final int MAX_LINES = 64;
    private static final int TREND_TICKS = 100;
    /** Most panels one screen search follows. */
    private static final int MAX_GROUP = 256;

    @Nullable private AEKey key;
    private long amount;
    private long lastSample = -1;
    private int trend;
    private int width, height;
    /** Panels of the screen drawn before this rectangle, and panels in the whole screen. */
    private int offset, total;
    /** This rectangle reaches the screen's right edge, so it draws the page bar. */
    private boolean pageBar;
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
    public int getScreenOffset() { return offset; }
    public int getScreenTotal() { return total; }
    public boolean hasPageBar() { return pageBar; }
    public List<HoloStock.Line> getLines() { return lines; }
    public boolean isScreenOrigin() { return key == null && width > 0; }

    public void setKey(@Nullable AEKey next) {
        key = next;
        amount = 0;
        lastSample = -1;
        trend = 0;
        lines = List.of();
        width = height = offset = total = 0;
        pageBar = false;
        syncToClient();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HoloSignBlockEntity be) {
        if (level.isClientSide()) return;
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
            int[] layout = be.screenLayout(level, state);
            boolean bar = layout[4] != 0;
            if (layout[0] != be.width || layout[1] != be.height || layout[2] != be.offset || layout[3] != be.total || bar != be.pageBar) {
                be.width = layout[0];
                be.height = layout[1];
                be.offset = layout[2];
                be.total = layout[3];
                be.pageBar = bar;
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
     * The part of a screen this panel draws: {width, height, offset, total, page bar}, with width 0 when it draws
     * none. The page bar goes on the lowest rectangle that reaches the screen's right edge.
     * Every empty panel joined to this one on the same wall belongs to one screen. The screen is cut into rectangles
     * row by row from the bottom-left (as seen from the front): each uncovered panel starts a rectangle that runs right
     * and then up as far as the screen goes, up to 8x4. So an L or any other shape is filled, and every panel of the
     * group works out the same cut. {@code offset} counts the panels of the rectangles before this one.
     */
    public int[] screenLayout(Level level, BlockState state) {
        Direction facing = state.getValue(HoloSignBlock.FACING);
        Direction right = HoloSignBlock.right(facing);
        // Panels of the group as (u, v): u to the right, v up, from this panel.
        Set<Long> group = new HashSet<>();
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        group.add(pack(0, 0));
        queue.add(new int[]{0, 0});
        int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty() && group.size() < MAX_GROUP) {
            int[] c = queue.poll();
            for (int[] st : steps) {
                int u = c[0] + st[0], v = c[1] + st[1];
                if (group.contains(pack(u, v))) continue;
                if (!blank(level, worldPosition.relative(right, u).above(v), facing)) continue;
                group.add(pack(u, v));
                queue.add(new int[]{u, v});
            }
        }
        List<int[]> cells = new ArrayList<>();
        for (long k : group) cells.add(new int[]{(int) (k >> 32), (int) k});
        cells.sort(Comparator.<int[]>comparingInt(c -> c[1]).thenComparingInt(c -> c[0]));
        Set<Long> covered = new HashSet<>();
        int[] mine = {0, 0, 0, 0, 0};
        int drawn = 0;
        int rightEdge = Integer.MIN_VALUE;
        int[] barStart = null;
        for (int[] c : cells) {
            if (covered.contains(pack(c[0], c[1]))) continue;
            int w = 1;
            while (w < MAX_WIDTH && free(group, covered, c[0] + w, c[1])) w++;
            int h = 1;
            rows:
            while (h < MAX_HEIGHT) {
                for (int i = 0; i < w; i++) {
                    if (!free(group, covered, c[0] + i, c[1] + h)) break rows;
                }
                h++;
            }
            for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) covered.add(pack(c[0] + i, c[1] + j));
            if (c[0] == 0 && c[1] == 0) mine = new int[]{w, h, drawn, 0, 0};
            if (c[0] + w > rightEdge) {
                rightEdge = c[0] + w;
                barStart = c;
            }
            drawn += w * h;
        }
        if (mine[0] > 0) {
            mine[3] = drawn;
            mine[4] = barStart != null && barStart[0] == 0 && barStart[1] == 0 ? 1 : 0;
        }
        return mine;
    }

    private static boolean free(Set<Long> group, Set<Long> covered, int u, int v) {
        long k = pack(u, v);
        return group.contains(k) && !covered.contains(k);
    }

    private static long pack(int u, int v) {
        return ((long) u << 32) | (v & 0xFFFFFFFFL);
    }

    /** Client guess of whether a right-click is used, from synced state only. */
    public boolean wouldHandle(ItemStack held, boolean sneaking) {
        if (held.isEmpty()) return sneaking && key != null;
        return key == null || key.equals(AEItemKey.of(held));
    }

    public boolean handleRightClick(Player player, ItemStack held, boolean sneaking) {
        if (level == null) return false;
        if (level.isClientSide()) return wouldHandle(held, sneaking);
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
        if (level == null || level.isClientSide() || !(key instanceof AEItemKey itemKey)) return;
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
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (key != null) output.store("Key", AEKey.CODEC, key);
        output.putLong("Amount", amount);
        output.putInt("Trend", trend);
        output.putInt("Width", width);
        output.putInt("Height", height);
        output.putInt("Offset", offset);
        output.putInt("Total", total);
        output.putBoolean("PageBar", pageBar);
        HoloStock.save(output, "Lines", lines);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        key = input.read("Key", AEKey.CODEC).orElse(null);
        amount = input.getLongOr("Amount", 0L);
        trend = input.getIntOr("Trend", 0);
        width = input.getIntOr("Width", 0);
        height = input.getIntOr("Height", 0);
        offset = input.getIntOr("Offset", 0);
        total = input.getIntOr("Total", 0);
        pageBar = input.getBooleanOr("PageBar", false);
        lines = HoloStock.load(input, "Lines");
    }
}

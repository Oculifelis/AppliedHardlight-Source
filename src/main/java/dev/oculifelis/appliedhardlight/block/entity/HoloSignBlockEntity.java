package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.ISubMenuHost;
import appeng.api.storage.StorageHelper;
import appeng.core.localization.PlayerMessages;
import appeng.menu.ISubMenu;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.crafting.CraftAmountMenu;
import appeng.util.InteractionUtil;
import appeng.util.inv.PlayerInternalInventory;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Holo Sign panel. Given a stack type (right-click with it) it is a single-item sign: icon, live count and a
 * rising/falling arrow. Clicks, the lock and autocraft requests follow AE2's Conversion Monitor (AbstractMonitorPart and
 * ConversionMonitorPart), one panel at a time. Panels with nothing set join their empty neighbours on the
 * same wall into one screen that lists the network's most-stocked items and pages through the rest. A screen of any
 * shape is cut into rectangles of up to 8x4 panels; the bottom-left panel of each rectangle (as seen from the front)
 * holds the list and draws that rectangle's part of it, so the list runs on from one rectangle into the next.
 */
public class HoloSignBlockEntity extends AbstractHardlightGridBE implements ISubMenuHost {
    public static final int MAX_WIDTH = 8;
    public static final int MAX_HEIGHT = 4;
    /** Stock lines a screen keeps for paging. */
    public static final int MAX_LINES = 64;
    private static final int TREND_TICKS = 100;
    /** Ticks between two looks at a screen's shape. */
    private static final int LAYOUT_TICKS = 20;

    @Nullable private AEKey key;
    /** Set by a sneaking empty-hand click, as on an AE2 monitor: the shown item can no longer be changed or cleared. */
    private boolean locked;
    /** Powered and with a channel, as of the last sample. An AE2 monitor draws nothing without both. */
    private boolean online;
    private boolean canCraft;
    /** Sample on the next tick instead of waiting for the one second step. */
    private boolean resample;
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
    /** Game time this panel's part of the screen was last worked out, or -1. */
    private long layoutTime = -1;

    public HoloSignBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.HOLO_SIGN.get(), pos, state, 0.5, true);
    }

    @Nullable public AEKey getKey() { return key; }
    public long getAmount() { return amount; }
    public boolean isLocked() { return locked; }
    public boolean isOnline() { return online; }
    /** The network can craft the shown stack, so an empty stock reads "Craft" and a left-click asks for it. */
    public boolean canCraft() { return canCraft; }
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
        canCraft = false;
        resample = true;
        lines = List.of();
        width = height = offset = total = 0;
        pageBar = false;
        layoutTime = -1;
        syncToClient();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HoloSignBlockEntity be) {
        if (level.isClientSide) return;
        be.tickCounter++;
        if (be.key == null && be.layoutDue(level)) be.layoutScreen(level, state);
        if (!be.resample && be.tickCounter % 20 != 1) return;
        be.resample = false;
        IGrid grid = be.mainNode.getGrid();
        boolean online = grid != null && be.mainNode.isActive();
        boolean dirty = online != be.online;
        be.online = online;
        if (be.key != null) {
            boolean craft = online && grid.getCraftingService().isCraftable(be.key);
            if (craft != be.canCraft) {
                be.canCraft = craft;
                dirty = true;
            }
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
        if (!level.isLoaded(p)) return false;
        BlockState st = level.getBlockState(p);
        return st.is(AHBlocks.HOLO_SIGN.get()) && st.getValue(HoloSignBlock.FACING) == facing
                && level.getBlockEntity(p) instanceof HoloSignBlockEntity be && be.key == null;
    }

    private boolean layoutDue(Level level) {
        long now = level.getGameTime();
        return layoutTime < 0 || now < layoutTime || now - layoutTime >= LAYOUT_TICKS;
    }

    private void setLayout(int w, int h, int first, int all, boolean bar) {
        if (w == width && h == height && first == offset && all == total && bar == pageBar) return;
        width = w;
        height = h;
        offset = first;
        total = all;
        pageBar = bar;
        resample = true;
        syncToClient();
    }

    /**
     * Works out the whole screen this panel belongs to and hands every panel its part, so a wall of any size is
     * walked once and all its panels agree. The bottom-left panel of a rectangle draws it and the others draw nothing.
     * The page bar goes on the lowest rectangle that reaches the screen's right edge.
     * Every empty panel joined to this one on the same wall belongs to one screen. The screen is cut into rectangles
     * row by row from the bottom-left (as seen from the front): each uncovered panel starts a rectangle that runs right
     * and then up as far as the screen goes, up to 8x4. So an L or any other shape is filled, whichever
     * panel does the work. The offset of a rectangle counts the panels of the rectangles before it.
     */
    private void layoutScreen(Level level, BlockState state) {
        Direction facing = state.getValue(HoloSignBlock.FACING);
        Direction right = HoloSignBlock.right(facing);
        // Panels of the group as (u, v): u to the right, v up, from this panel.
        Set<Long> group = new HashSet<>();
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        group.add(pack(0, 0));
        queue.add(new int[]{0, 0});
        int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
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
        // Rectangles by their bottom-left panel: {width, height, offset}.
        Map<Long, int[]> parts = new HashMap<>();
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
            parts.put(pack(c[0], c[1]), new int[]{w, h, drawn});
            if (c[0] + w > rightEdge) {
                rightEdge = c[0] + w;
                barStart = c;
            }
            drawn += w * h;
        }
        long now = level.getGameTime();
        for (int[] c : cells) {
            if (!(level.getBlockEntity(worldPosition.relative(right, c[0]).above(c[1])) instanceof HoloSignBlockEntity panel)) continue;
            int[] part = parts.get(pack(c[0], c[1]));
            panel.layoutTime = now;
            if (part == null) {
                panel.setLayout(0, 0, 0, 0, false);
            } else {
                panel.setLayout(part[0], part[1], part[2], drawn, c == barStart);
            }
        }
    }

    private static boolean free(Set<Long> group, Set<Long> covered, int u, int v) {
        long k = pack(u, v);
        return group.contains(k) && !covered.contains(k);
    }

    private static long pack(int u, int v) {
        return ((long) u << 32) | (v & 0xFFFFFFFFL);
    }

    /**
     * A right-click with the held stack, which is empty for an empty hand (ConversionMonitorPart.onPartActivate). False
     * passes the click on to {@link #onUseWithoutItem}.
     */
    public boolean onUseItemOn(ItemStack held, Player player) {
        if (level == null) return false;
        if (level.isClientSide) return true;
        if (!mainNode.isActive()) return false;
        boolean sneaking = InteractionUtil.isInAlternateUseMode(player);
        // A sneaking click with an item (one that skips vanilla's sneak rule) is used up and does nothing, as on a monitor.
        if (sneaking) return !held.isEmpty();
        boolean shown = key != null && AEItemKey.matches(key, held);
        if (locked) {
            // AE2 turns the monitor's face here instead of storing the wrench. A sign always hangs upright.
            if (InteractionUtil.canWrenchRotate(held) && !shown) return true;
            if (held.isEmpty()) return false;
            insert(player, held);
            return true;
        }
        if (shown) {
            // The second click with a filled container shows what is inside, as AbstractMonitorPart and AE2's guide have it.
            AEKey contained = HoloPedestalBlockEntity.containedKey(held);
            if (contained != null) {
                setKey(contained);
            } else {
                insert(player, held);
            }
            return true;
        }
        AEKey next = AEItemKey.of(held);
        // An empty hand gives no key, which clears the sign.
        if (key != null || next != null) setKey(next);
        return true;
    }

    /** A right-click the held stack did not use (ConversionMonitorPart.onPartActivate, AbstractMonitorPart.onPartShiftActivate). */
    public boolean onUseWithoutItem(Player player) {
        if (level == null) return false;
        boolean sneaking = InteractionUtil.isInAlternateUseMode(player);
        if (!sneaking && !locked) return false;
        if (level.isClientSide) return true;
        if (!mainNode.isActive()) return false;
        if (sneaking) {
            locked = !locked;
            player.displayClientMessage((locked ? PlayerMessages.isNowLocked : PlayerMessages.isNowUnlocked).text(), true);
            syncToClient();
        } else {
            insertAll(player);
        }
        return true;
    }

    /** A left-click on the screen: a stack, or one while sneaking (ConversionMonitorPart.onClicked, onShiftClicked). */
    public void onClicked(Player player) {
        if (level == null || level.isClientSide || !(key instanceof AEItemKey itemKey)) return;
        IGrid grid = mainNode.getGrid();
        if (grid == null || !mainNode.isActive() || !level.mayInteract(player, worldPosition)) return;
        if (grid.getStorageService().getCachedInventory().get(itemKey) == 0 && grid.getCraftingService().isCraftable(itemKey)) {
            if (player instanceof ServerPlayer server) {
                CraftAmountMenu.open(server, MenuLocators.forBlockEntity(this), itemKey, itemKey.getAmountPerUnit());
            }
            return;
        }
        int want = InteractionUtil.isInAlternateUseMode(player) ? 1 : itemKey.getMaxStackSize();
        long got = StorageHelper.poweredExtraction(grid.getEnergyService(), grid.getStorageService().getInventory(), itemKey, want,
                IActionSource.ofPlayer(player, this));
        if (got <= 0) return;
        ItemStack out = itemKey.toStack((int) got);
        if (!player.getInventory().add(out)) player.drop(out, false);
        if (player.containerMenu != null) player.containerMenu.broadcastChanges();
        resample = true;
    }

    private void insert(Player player, ItemStack held) {
        IGrid grid = mainNode.getGrid();
        AEItemKey what = AEItemKey.of(held);
        if (grid == null || what == null) return;
        long inserted = StorageHelper.poweredInsert(grid.getEnergyService(), grid.getStorageService().getInventory(), what,
                held.getCount(), IActionSource.ofPlayer(player, this));
        held.shrink((int) inserted);
        resample = true;
    }

    /** Stores every stack of the shown item the player carries. */
    private void insertAll(Player player) {
        IGrid grid = mainNode.getGrid();
        if (grid == null || !(key instanceof AEItemKey itemKey)) return;
        PlayerInternalInventory inv = new PlayerInternalInventory(player.getInventory());
        for (int slot = 0; slot < inv.size(); slot++) {
            ItemStack stack = inv.getStackInSlot(slot);
            if (!itemKey.matches(stack)) continue;
            ItemStack movable = inv.extractItem(slot, stack.getCount(), true);
            if (movable.isEmpty()) continue;
            long inserted = StorageHelper.poweredInsert(grid.getEnergyService(), grid.getStorageService().getInventory(), itemKey,
                    movable.getCount(), IActionSource.ofPlayer(player, this));
            inv.extractItem(slot, (int) inserted, false);
        }
        resample = true;
    }

    @Override
    protected void onGridStateChanged(IGridNodeListener.State state) {
        super.onGridStateChanged(state);
        resample = true;
    }

    /** Leaving AE2's craft amount window closes it, as it does for a monitor. */
    @Override
    public void returnToMainMenu(Player player, ISubMenu subMenu) {
        player.closeContainer();
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(getBlockState().getBlock());
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition).inflate(MAX_WIDTH, MAX_HEIGHT, MAX_WIDTH);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (key != null) tag.put("Key", key.toTagGeneric());
        tag.putBoolean("Locked", locked);
        tag.putBoolean("Online", online);
        tag.putBoolean("CanCraft", canCraft);
        tag.putLong("Amount", amount);
        tag.putInt("Trend", trend);
        tag.putInt("Width", width);
        tag.putInt("Height", height);
        tag.putInt("Offset", offset);
        tag.putInt("Total", total);
        tag.putBoolean("PageBar", pageBar);
        tag.put("Lines", HoloStock.save(lines));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        key = tag.contains("Key", Tag.TAG_COMPOUND) ? AEKey.fromTagGeneric(tag.getCompound("Key")) : null;
        locked = tag.getBoolean("Locked");
        online = tag.getBoolean("Online");
        canCraft = tag.getBoolean("CanCraft");
        amount = tag.getLong("Amount");
        trend = tag.getInt("Trend");
        width = tag.getInt("Width");
        height = tag.getInt("Height");
        offset = tag.getInt("Offset");
        total = tag.getInt("Total");
        pageBar = tag.getBoolean("PageBar");
        lines = HoloStock.load(tag, "Lines");
    }
}

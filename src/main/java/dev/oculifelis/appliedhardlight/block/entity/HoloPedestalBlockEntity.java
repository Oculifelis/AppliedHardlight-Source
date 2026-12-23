package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.StorageHelper;
import com.google.common.collect.ImmutableSet;
import dev.oculifelis.appliedhardlight.data.KeyColors;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.Future;

public class HoloPedestalBlockEntity extends AbstractHardlightGridBE implements ICraftingSimulationRequester, ICraftingRequester, appeng.api.storage.ISubMenuHost {
    private ItemStack displayItem = ItemStack.EMPTY;
    // A shown stack that is not an item: a fluid, essentia, or any other ME stack type.
    @Nullable private AEKey displayKey;
    private int displayTint = KeyColors.NONE;
    private long cachedAmount = 0L;
    private boolean craftable = false;
    private int tickCounter = 0;

    @Nullable private Future<ICraftingPlan> pendingPlan;
    // Every crafting job this pedestal asked for that is still running; saved so each one reconnects after a reload.
    private final Set<ICraftingLink> activeLinks = new LinkedHashSet<>();

    public HoloPedestalBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.HOLO_PEDESTAL.get(), pos, state, 3.0, true);
        mainNode.addService(ICraftingRequester.class, this);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HoloPedestalBlockEntity be) {
        if (level.isClientSide()) return;

        if (be.pendingPlan != null && be.pendingPlan.isDone()) {
            try {
                ICraftingPlan plan = be.pendingPlan.get();
                IGrid grid = be.mainNode.getGrid();
                if (grid != null && plan != null && !plan.simulation()) {
                    var res = grid.getCraftingService().submitJob(plan, be, null, false, IActionSource.ofMachine(be));
                    if (res.successful() && res.link() != null) {
                        be.activeLinks.add(res.link());
                        be.setChanged();
                    }
                }
            } catch (Exception ignored) {}
            be.pendingPlan = null;
        }

        be.tickCounter++;
        if (be.tickCounter % 10 != 0) return;

        IGrid grid = be.mainNode.getGrid();
        long amount = 0L;
        boolean canCraft = false;
        AEKey key = be.getConfiguredKey();
        if (grid != null && be.mainNode.isOnline() && key != null) {
            amount = grid.getStorageService().getCachedInventory().get(key);
            canCraft = grid.getCraftingService().isCraftable(key);
        }
        int tint = KeyColors.tint(be.displayKey);
        if (amount != be.cachedAmount || canCraft != be.craftable || tint != be.displayTint) {
            be.cachedAmount = amount;
            be.craftable = canCraft;
            be.displayTint = tint;
            be.syncToClient();
        }
    }

    @Nullable
    public AEKey getConfiguredKey() {
        if (displayKey != null) return displayKey;
        if (!displayItem.isEmpty()) return AEItemKey.of(displayItem);
        return null;
    }

    /** Client-side guess of whether {@link #handleRightClick} uses the click, from synced state only. */
    public boolean wouldHandle(ItemStack held, boolean sneaking) {
        // A wrench is never shown: the click goes on to the window, as on AE2 machines.
        if (held.isEmpty() || AHTags.isWrench(held)) return false;
        if (getConfiguredKey() == null) return true;
        return !displayItem.isEmpty() && ItemStack.isSameItemSameComponents(displayItem, held);
    }

    public boolean handleRightClick(Player player, ItemStack held, boolean sneaking) {
        if (level == null) return false;
        // The client only predicts from synced state, so clicks that do nothing here still let the item act.
        if (level.isClientSide()) return wouldHandle(held, sneaking);
        IGrid grid = mainNode.getGrid();

        if (held.isEmpty() || AHTags.isWrench(held)) return false;

        if (getConfiguredKey() == null) {
            // A filled container (a bucket, an essentia phial, any add-on container) shows what is inside; the
            // window's slot can show the container item itself.
            AEKey contained = containedKey(held);
            if (contained != null) {
                displayKey = contained;
                displayItem = ItemStack.EMPTY;
            } else {
                displayItem = held.copyWithCount(1);
                displayKey = null;
            }
            displayTint = KeyColors.tint(displayKey);
            syncToClient();
            return true;
        }

        if (grid != null && mainNode.isActive() && !displayItem.isEmpty() && ItemStack.isSameItemSameComponents(displayItem, held)) {
            AEItemKey key = AEItemKey.of(held);
            if (key != null) {
                long inserted = StorageHelper.poweredInsert(grid.getEnergyService(), grid.getStorageService().getInventory(),
                        key, held.getCount(), IActionSource.ofPlayer(player, this));
                if (inserted > 0) {
                    held.shrink((int) inserted);
                    level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4f, 1.3f);
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether the window's craft button may start an AE2 crafting request for the shown stack. */
    public boolean canRequestCraft() {
        AEKey key = getConfiguredKey();
        IGrid grid = mainNode.getGrid();
        if (key == null || grid == null || !mainNode.isActive()) return false;
        if (key instanceof AEItemKey ik && ik.toStack().is(AHTags.HOLO_PEDESTAL_BLACKLIST)) return false;
        return grid.getCraftingService().isCraftable(key);
    }

    /** Opens AE2's own craft amount window for the shown stack, the same one a terminal opens. */
    public void openCraftAmount(net.minecraft.server.level.ServerPlayer player) {
        AEKey key = getConfiguredKey();
        if (key == null || !canRequestCraft()) return;
        appeng.menu.me.crafting.CraftAmountMenu.open(player, appeng.menu.locator.MenuLocators.forBlockEntity(this), key,
                (int) Math.max(1L, key.getAmountPerUnit()));
    }

    @Override
    public void returnToMainMenu(Player player, appeng.menu.ISubMenu subMenu) {
        dev.oculifelis.appliedhardlight.menu.HoloPedestalMenu.open(player, this);
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(getBlockState().getBlock());
    }

    public void handleLeftClick(Player player) {
        if (level == null || level.isClientSide()) return;
        IGrid grid = mainNode.getGrid();
        if (grid == null || !mainNode.isActive()) return;

        AEKey key = getConfiguredKey();
        if (key instanceof AEItemKey itemKey) {
            // As AE2's Conversion Monitor: a left-click takes a stack, a sneak-left-click takes one.
            int want = player.isShiftKeyDown() ? 1 : itemKey.getMaxStackSize();
            long extracted = StorageHelper.poweredExtraction(grid.getEnergyService(), grid.getStorageService().getInventory(),
                    itemKey, want, IActionSource.ofPlayer(player, this));
            if (extracted > 0) {
                ItemStack out = itemKey.toStack((int) extracted);
                if (!player.getInventory().add(out)) player.drop(out, false);
                level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5f, 1.15f);
            }
        }
    }

    /** The non-item stack a filled container holds, or null for an empty container or a plain item. */
    @Nullable
    public static AEKey containedKey(ItemStack held) {
        if (held.isEmpty()) return null;
        GenericStack contained = ContainerItemStrategies.getContainedStack(held);
        if (contained == null || contained.what() instanceof AEItemKey) return null;
        return contained.what();
    }

    public ItemStack getDisplayItem() { return displayItem; }
    public void setDisplayItemDirect(ItemStack stack) {
        this.displayItem = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        this.displayKey = null;
        this.displayTint = KeyColors.NONE;
        syncToClient();
    }
    /** Shows any non-item stack type directly, as a click with its container would. */
    public void setDisplayKeyDirect(@Nullable AEKey key) {
        if (key instanceof AEItemKey item) {
            setDisplayItemDirect(item.toStack());
            return;
        }
        this.displayKey = key;
        this.displayItem = ItemStack.EMPTY;
        this.displayTint = KeyColors.tint(key);
        syncToClient();
    }
    /** The shown stack when it is not an item, else null. */
    @Nullable public AEKey getDisplayKey() { return displayKey; }
    /** Datapack color of the shown stack (essentia by aspect) as 0xRRGGBB, or {@link KeyColors#NONE}. */
    public int getDisplayTint() { return displayTint; }
    public Fluid getDisplayFluid() { return displayKey instanceof AEFluidKey f ? f.getFluid() : Fluids.EMPTY; }
    public long getCachedAmount() { return cachedAmount; }
    public boolean isCraftable() { return craftable; }

    @Override public IActionSource getActionSource() { return IActionSource.ofMachine(this); }
    @Override @Nullable public IGridNode getGridNode() { return mainNode.getNode(); }
    @Override public ImmutableSet<ICraftingLink> getRequestedJobs() { return ImmutableSet.copyOf(activeLinks); }

    @Override
    public long insertCraftedItems(ICraftingLink link, AEKey what, long amount, Actionable mode) {
        IGrid grid = mainNode.getGrid();
        return grid == null ? 0L : grid.getStorageService().getInventory().insert(what, amount, mode, IActionSource.ofMachine(this));
    }

    @Override
    public void jobStateChange(ICraftingLink link) {
        if ((link.isDone() || link.isCanceled()) && activeLinks.remove(link)) setChanged();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!displayItem.isEmpty()) output.store("DisplayItem", ItemStack.CODEC, displayItem);
        if (displayKey != null) output.store("DisplayKey", AEKey.CODEC, displayKey);
        output.putInt("DisplayTint", displayTint);
        output.putLong("CachedAmount", cachedAmount);
        output.putBoolean("Craftable", craftable);
        ValueOutput.ValueOutputList links = output.childrenList("ActiveLinks");
        for (ICraftingLink activeLink : activeLinks) activeLink.writeToNBT(links.addChild());
    }

    /** Clients have no use for the running crafting links. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.remove("ActiveLinks");
        return tag;
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        displayItem = input.read("DisplayItem", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        displayKey = input.read("DisplayKey", AEKey.CODEC).orElse(null);
        if (displayKey == null) {
            // Saves from 1.0.x kept only a fluid id.
            input.getString("DisplayFluid").ifPresent(s -> {
                Identifier parsed = Identifier.tryParse(s);
                Fluid fluid = parsed == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getOptional(parsed).orElse(Fluids.EMPTY);
                if (fluid != Fluids.EMPTY) displayKey = AEFluidKey.of(fluid);
            });
        }
        displayTint = input.getIntOr("DisplayTint", KeyColors.NONE);
        cachedAmount = input.getLongOr("CachedAmount", 0L);
        craftable = input.getBooleanOr("Craftable", false);
        // Running jobs' links rejoin the grid's crafting service when the node comes back.
        activeLinks.clear();
        for (ValueInput link : input.childrenListOrEmpty("ActiveLinks")) {
            activeLinks.add(StorageHelper.loadCraftingLink(link, this));
        }
        // Saves from before several links were kept.
        input.child("ActiveLink").ifPresent(link -> activeLinks.add(StorageHelper.loadCraftingLink(link, this)));
    }
}

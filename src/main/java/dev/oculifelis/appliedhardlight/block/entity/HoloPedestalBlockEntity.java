package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.StorageHelper;
import com.google.common.collect.ImmutableSet;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.Future;

public class HoloPedestalBlockEntity extends AbstractHardlightGridBE implements ICraftingSimulationRequester, ICraftingRequester {
    private ItemStack displayItem = ItemStack.EMPTY;
    private ResourceLocation displayFluidId = BuiltInRegistries.FLUID.getKey(Fluids.EMPTY);
    private long cachedAmount = 0L;
    private boolean craftable = false;
    private int tickCounter = 0;

    @Nullable
    private Future<ICraftingPlan> pendingPlan;
    @Nullable
    private ICraftingLink activeLink;

    public HoloPedestalBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.HOLO_PEDESTAL.get(), pos, state, 3.0, true);
        mainNode.addService(ICraftingRequester.class, this);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HoloPedestalBlockEntity be) {
        if (level.isClientSide) return;

        if (be.pendingPlan != null && be.pendingPlan.isDone()) {
            try {
                ICraftingPlan plan = be.pendingPlan.get();
                IGrid grid = be.mainNode.getGrid();
                if (grid != null && plan != null && !plan.simulation()) {
                    var res = grid.getCraftingService().submitJob(plan, be, null, false, IActionSource.ofMachine(be));
                    if (res.successful() && res.link() != null) {
                        be.activeLink = res.link();
                    }
                }
            } catch (Exception ignored) {
            }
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
        if (amount != be.cachedAmount || canCraft != be.craftable) {
            be.cachedAmount = amount;
            be.craftable = canCraft;
            be.syncToClient();
        }
    }

    @Nullable
    public AEKey getConfiguredKey() {
        Fluid fluid = getDisplayFluid();
        if (fluid != Fluids.EMPTY) {
            return AEFluidKey.of(fluid);
        }
        if (!displayItem.isEmpty()) {
            return AEItemKey.of(displayItem);
        }
        return null;
    }

    /** Client-side guess of whether {@link #handleRightClick} uses the click, from synced state only. */
    public boolean wouldHandle(ItemStack held, boolean sneaking) {
        if (held.isEmpty()) return sneaking;
        if (getConfiguredKey() == null) return true;
        return !displayItem.isEmpty() && ItemStack.isSameItemSameComponents(displayItem, held);
    }

    public boolean handleRightClick(Player player, ItemStack held, boolean sneaking) {
        if (level == null) return false;
        // The client only predicts from synced state, so clicks that do nothing here still let the item act.
        if (level.isClientSide) return wouldHandle(held, sneaking);
        IGrid grid = mainNode.getGrid();

        // Empty hand + shift: clear if already empty stock or request craft
        if (held.isEmpty()) {
            if (sneaking) {
                AEKey key = getConfiguredKey();
                if (key != null && grid != null && mainNode.isOnline() && grid.getCraftingService().isCraftable(key)) {
                    if (key instanceof AEItemKey ik && ik.toStack().is(AHTags.HOLO_PEDESTAL_BLACKLIST)) {
                        return false;
                    }
                    if (pendingPlan == null) {
                        long amt = key instanceof AEFluidKey ? AEFluidKey.AMOUNT_BUCKET : 1L;
                        pendingPlan = grid.getCraftingService().beginCraftingCalculation(
                                level, this, key, amt, CalculationStrategy.REPORT_MISSING_ITEMS);
                        player.displayClientMessage(Component.translatable("message.appliedhardlight.craft_requested"), true);
                        level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5f, 1.5f);
                    }
                    return true;
                }
                // Clear display when sneaking with empty hand and not craftable
                displayItem = ItemStack.EMPTY;
                displayFluidId = BuiltInRegistries.FLUID.getKey(Fluids.EMPTY);
                cachedAmount = 0L;
                syncToClient();
                return true;
            }
            return false;
        }

        // Configure new item or fluid column if unset
        if (getConfiguredKey() == null) {
            // Plain click with a filled bucket shows its fluid; sneak click shows the bucket item.
            if (!sneaking && held.getItem() instanceof BucketItem bucket && bucket.content != Fluids.EMPTY) {
                displayFluidId = BuiltInRegistries.FLUID.getKey(bucket.content);
                displayItem = ItemStack.EMPTY;
            } else {
                displayItem = held.copyWithCount(1);
                displayFluidId = BuiltInRegistries.FLUID.getKey(Fluids.EMPTY);
            }
            syncToClient();
            return true;
        }

        // Deposit matching item into ME storage
        if (grid != null && mainNode.isOnline() && !displayItem.isEmpty() && ItemStack.isSameItemSameComponents(displayItem, held)) {
            AEItemKey key = AEItemKey.of(held);
            if (key != null) {
                long inserted = grid.getStorageService().getInventory().insert(
                        key, held.getCount(), Actionable.MODULATE, IActionSource.ofPlayer(player, this));
                if (inserted > 0) {
                    held.shrink((int) inserted);
                    level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4f, 1.3f);
                    return true;
                }
            }
        }
        return false;
    }

    public void handleLeftClick(Player player) {
        if (level == null || level.isClientSide) return;
        IGrid grid = mainNode.getGrid();
        if (grid == null || !mainNode.isOnline()) return;

        AEKey key = getConfiguredKey();
        if (key instanceof AEItemKey itemKey) {
            int want = player.isShiftKeyDown() ? itemKey.getMaxStackSize() : 1;
            long extracted = grid.getStorageService().getInventory().extract(
                    itemKey, want, Actionable.MODULATE, IActionSource.ofPlayer(player, this));
            if (extracted > 0) {
                ItemStack out = itemKey.toStack((int) extracted);
                if (!player.getInventory().add(out)) {
                    player.drop(out, false);
                }
                level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5f, 1.15f);
            }
        }
    }

    public ItemStack getDisplayItem() { return displayItem; }
    public Fluid getDisplayFluid() { return BuiltInRegistries.FLUID.get(displayFluidId); }
    public FluidStack getDisplayFluidStack() {
        Fluid f = getDisplayFluid();
        return f == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(f, 1000);
    }
    public long getCachedAmount() { return cachedAmount; }
    public boolean isCraftable() { return craftable; }

    public void setDisplayItemDirect(ItemStack stack) {
        this.displayItem = stack.copyWithCount(1);
        this.displayFluidId = BuiltInRegistries.FLUID.getKey(Fluids.EMPTY);
        syncToClient();
    }

    @Override
    public IActionSource getActionSource() {
        return IActionSource.ofMachine(this);
    }

    @Override
    @Nullable
    public IGridNode getGridNode() {
        return mainNode.getNode();
    }

    @Override
    public ImmutableSet<ICraftingLink> getRequestedJobs() {
        return activeLink != null ? ImmutableSet.of(activeLink) : ImmutableSet.of();
    }

    @Override
    public long insertCraftedItems(ICraftingLink link, AEKey what, long amount, Actionable mode) {
        IGrid grid = mainNode.getGrid();
        if (grid == null) return 0L;
        return grid.getStorageService().getInventory().insert(what, amount, mode, IActionSource.ofMachine(this));
    }

    @Override
    public void jobStateChange(ICraftingLink link) {
        if (link == activeLink && (link.isDone() || link.isCanceled())) {
            activeLink = null;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!displayItem.isEmpty()) {
            tag.put("DisplayItem", displayItem.save(registries));
        }
        tag.putString("DisplayFluid", displayFluidId.toString());
        tag.putLong("CachedAmount", cachedAmount);
        tag.putBoolean("Craftable", craftable);
        if (activeLink != null) {
            CompoundTag link = new CompoundTag();
            activeLink.writeToNBT(link);
            tag.put("ActiveLink", link);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        displayItem = tag.contains("DisplayItem")
                ? ItemStack.parseOptional(registries, tag.getCompound("DisplayItem"))
                : ItemStack.EMPTY;
        if (tag.contains("DisplayFluid")) {
            ResourceLocation parsed = ResourceLocation.tryParse(tag.getString("DisplayFluid"));
            if (parsed != null) displayFluidId = parsed;
        }
        cachedAmount = tag.getLong("CachedAmount");
        craftable = tag.getBoolean("Craftable");
        // The running job's link rejoins the grid's crafting service when the node comes back.
        activeLink = tag.contains("ActiveLink")
                ? StorageHelper.loadCraftingLink(tag.getCompound("ActiveLink"), this)
                : null;
    }
}

package dev.oculifelis.appliedhardlight.menu;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.GenericStack;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.UpgradeableMenu;
import appeng.menu.slot.FakeSlot;
import appeng.util.ConfigInventory;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import java.util.Objects;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The Holo-Core's window: Acceleration Cards on the right, a showcase config slot (the item printed while no job
 * runs), the finished-craft slot, and a toolbar button that cancels the job the core is showing.
 */
public final class HoloCoreUpgradeMenu extends UpgradeableMenu<HoloCoreBlockEntity> {
    public static final int BUTTON_CANCEL_JOB = 0;

    private ConfigInventory showcase;
    private boolean seeding;

    @GuiSync(20)
    public boolean showingJob;

    public HoloCoreUpgradeMenu(MenuType<HoloCoreUpgradeMenu> type, int id, Inventory inventory, HoloCoreBlockEntity host) {
        super(type, id, inventory, host);
    }

    @Override
    protected void setupConfig() {
        HoloCoreBlockEntity host = getHost();
        showcase = ConfigInventory.configTypes(AEItemKey.filter(), 1, this::onShowcaseChanged);
        if (isServerSide()) {
            showHostShowcase();
        }
        addSlot(new FakeSlot(showcase.createMenuWrapper(), 0), SlotSemantics.CONFIG);
        addSlot(new FinishedSlot(host, getPlayerInventory().player), SlotSemantics.MACHINE_OUTPUT);
    }

    /** The slot follows the core, which another player's window may have changed. */
    private void showHostShowcase() {
        AEItemKey key = AEItemKey.of(getHost().getShowcaseStack());
        if (Objects.equals(key, showcase.getKey(0))) return;
        seeding = true;
        showcase.setStack(0, key == null ? null : new GenericStack(key, 0));
        seeding = false;
    }

    private void onShowcaseChanged() {
        if (seeding || !isServerSide()) return;
        getHost().setShowcase(showcase.getKey(0) instanceof AEItemKey key ? key.toStack() : ItemStack.EMPTY);
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            showingJob = getHost().isShowingJob();
            showHostShowcase();
        }
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != BUTTON_CANCEL_JOB) return false;
        getHost().cancelShownJob();
        return true;
    }

    /** A click on a finished craft that is gone from storage, or is no item, takes it off the hologram. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (isServerSide() && (clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE) && getCarried().isEmpty()
                && slotId >= 0 && slotId < slots.size() && slots.get(slotId) instanceof FinishedSlot finished && !finished.mayPickup(player)) {
            player.getInventory().placeItemBackInInventory(getHost().takeFinished(player));
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    /**
     * AE2's shift-click on this version copies the stack without asking the slot, and its move-region packet gets here
     * without vanilla's check either.
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (isServerSide() && index >= 0 && index < slots.size() && slots.get(index) instanceof FinishedSlot finished && !finished.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        return super.quickMoveStack(player, index);
    }

    /**
     * Shows the finished craft waiting in the hologram. The craft itself is in ME storage, so the slot can be picked up
     * from only while storage can pay one out, and every way of emptying it takes that one: {@link #remove} for clicks,
     * shift-clicks and drops, {@link #set} for code that copies the shown stack first and then clears the slot (number
     * keys, AE2's slot swap packet). Nothing can be put in.
     */
    public static final class FinishedSlot extends Slot {
        private final HoloCoreBlockEntity host;
        private final Player player;

        FinishedSlot(HoloCoreBlockEntity host, Player player) {
            super(new SimpleContainer(1), 0, 0, 0);
            this.host = host;
            this.player = player;
        }

        @Override
        public ItemStack getItem() {
            ItemStack shown = host.getStasisStack();
            return shown.isEmpty() ? ItemStack.EMPTY : shown.copyWithCount(1);
        }

        @Override
        public boolean hasItem() {
            return !host.getStasisStack().isEmpty();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player taker) {
            return player.level().isClientSide() ? hasItem() : host.canTakeFinished(taker);
        }

        @Override
        public ItemStack remove(int amount) {
            return amount <= 0 || player.level().isClientSide() ? ItemStack.EMPTY : host.takeFinished(player);
        }

        @Override
        public void set(ItemStack stack) {
            if (stack.isEmpty() && !player.level().isClientSide()) host.takeFinished(player);
        }
    }
}

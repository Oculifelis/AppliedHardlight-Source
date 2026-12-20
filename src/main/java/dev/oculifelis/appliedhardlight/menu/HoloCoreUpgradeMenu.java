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
import java.util.Optional;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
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
        showcase = ConfigInventory.configTypes(1).supportedType(AEKeyType.items()).changeListener(this::onShowcaseChanged).build();
        if (isServerSide()) {
            seeding = true;
            AEItemKey key = AEItemKey.of(host.getShowcaseStack());
            if (key != null) showcase.setStack(0, new GenericStack(key, 0));
            seeding = false;
        }
        addSlot(new FakeSlot(showcase.createMenuWrapper(), 0), SlotSemantics.CONFIG);
        addSlot(new FinishedSlot(host), SlotSemantics.MACHINE_OUTPUT);
    }

    private void onShowcaseChanged() {
        if (seeding || !isServerSide()) return;
        getHost().setShowcase(showcase.getKey(0) instanceof AEItemKey key ? key.toStack() : ItemStack.EMPTY);
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) showingJob = getHost().isShowingJob();
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != BUTTON_CANCEL_JOB) return false;
        getHost().cancelShownJob();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index >= 0 && index < slots.size() && slots.get(index) instanceof FinishedSlot) {
            if (isServerSide()) {
                ItemStack taken = getHost().takeFinished(player);
                if (!taken.isEmpty() && !player.getInventory().add(taken)) player.drop(taken, false);
            }
            return ItemStack.EMPTY;
        }
        return super.quickMoveStack(player, index);
    }

    /**
     * Shows the finished craft waiting in the hologram. Taking it pulls one from ME storage; nothing can be put in.
     */
    public static final class FinishedSlot extends Slot {
        private final HoloCoreBlockEntity host;

        FinishedSlot(HoloCoreBlockEntity host) {
            super(new SimpleContainer(1), 0, 0, 0);
            this.host = host;
        }

        @Override
        public ItemStack getItem() {
            return host.getStasisStack();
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
        public void set(ItemStack stack) {
        }

        @Override
        public ItemStack remove(int amount) {
            return ItemStack.EMPTY;
        }

        @Override
        public Optional<ItemStack> tryRemove(int count, int decrement, Player player) {
            if (player.level().isClientSide()) return Optional.empty();
            ItemStack taken = host.takeFinished(player);
            return taken.isEmpty() ? Optional.empty() : Optional.of(taken);
        }
    }
}

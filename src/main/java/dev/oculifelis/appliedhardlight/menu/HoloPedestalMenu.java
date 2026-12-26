package dev.oculifelis.appliedhardlight.menu;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.menu.AEBaseMenu;
import appeng.menu.MenuOpener;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.locator.MenuLocators;
import appeng.menu.slot.FakeSlot;
import appeng.util.ConfigInventory;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import java.util.Objects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

/**
 * The Holo-Pedestal's window. Its config slot sets what the pedestal shows, the way an AE2 Level Emitter's slot does
 * (an empty-handed click clears it, a filled container can show its contents). The craft button opens AE2's own craft
 * amount window for the shown stack.
 */
public final class HoloPedestalMenu extends AEBaseMenu {
    public static final int BUTTON_CRAFT = 0;

    private final HoloPedestalBlockEntity host;
    private final ConfigInventory shown;
    private boolean seeding;

    @GuiSync(20)
    public boolean craftable;

    public HoloPedestalMenu(MenuType<HoloPedestalMenu> type, int id, Inventory inventory, HoloPedestalBlockEntity host) {
        super(type, id, inventory, host);
        this.host = host;
        this.shown = ConfigInventory.configTypes(1).changeListener(this::onShownChanged).build();
        if (isServerSide()) {
            showHostStack();
        }
        addSlot(new FakeSlot(shown.createMenuWrapper(), 0), SlotSemantics.CONFIG);
        createPlayerInventorySlots(inventory);
    }

    public static void open(Player player, HoloPedestalBlockEntity host) {
        if (!player.level().isClientSide()) {
            MenuOpener.open(HardlightUpgradeMenu.HOLO_PEDESTAL.get(), player, MenuLocators.forBlockEntity(host));
        }
    }

    /** The slot follows the pedestal, which another player's window or a click on the pedestal may have changed. */
    private void showHostStack() {
        AEKey key = host.getConfiguredKey();
        if (Objects.equals(key, shown.getKey(0))) return;
        seeding = true;
        shown.setStack(0, key == null ? null : new GenericStack(key, 0));
        seeding = false;
    }

    private void onShownChanged() {
        if (seeding || !isServerSide()) return;
        host.setDisplayKeyDirect(shown.getKey(0));
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            craftable = host.canRequestCraft();
            showHostStack();
        }
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != BUTTON_CRAFT) return false;
        if (player instanceof ServerPlayer sp) host.openCraftAmount(sp);
        return true;
    }
}

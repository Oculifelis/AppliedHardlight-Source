package dev.oculifelis.appliedhardlight.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.MenuOpener;
import appeng.menu.guisync.GuiSync;
import appeng.menu.locator.MenuLocators;
import dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

/** The Grid Holotable's window: the map zoom is a toolbar button, as AE2 puts a machine's settings on its toolbar. */
public final class GridHolotableMenu extends AEBaseMenu {
    public static final int BUTTON_NEXT_ZOOM = 0;
    public static final int BUTTON_PREV_ZOOM = 1;

    private final GridHolotableBlockEntity host;

    @GuiSync(20)
    public int zoomLevel;

    public GridHolotableMenu(MenuType<GridHolotableMenu> type, int id, Inventory inventory, GridHolotableBlockEntity host) {
        super(type, id, inventory, host);
        this.host = host;
        this.zoomLevel = host.getZoomLevel();
        createPlayerInventorySlots(inventory);
    }

    public static void open(Player player, GridHolotableBlockEntity host) {
        if (!player.level().isClientSide()) {
            MenuOpener.open(HardlightUpgradeMenu.GRID_HOLOTABLE.get(), player, MenuLocators.forBlockEntity(host));
        }
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) zoomLevel = host.getZoomLevel();
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != BUTTON_NEXT_ZOOM && id != BUTTON_PREV_ZOOM) return false;
        host.stepZoom(id == BUTTON_PREV_ZOOM);
        return true;
    }
}

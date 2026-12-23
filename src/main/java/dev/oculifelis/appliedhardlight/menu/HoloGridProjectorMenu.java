package dev.oculifelis.appliedhardlight.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.MenuOpener;
import appeng.menu.SlotSemantics;
import appeng.menu.locator.MenuLocators;
import appeng.menu.slot.FakeSlot;
import appeng.util.ConfigMenuInventory;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

/**
 * The Holo Grid Projector's window: config slots set which stacks it shows, in order, like an AE2 interface's config
 * row. Left empty, it shows the network's most stocked items.
 */
public final class HoloGridProjectorMenu extends AEBaseMenu {
    public HoloGridProjectorMenu(MenuType<HoloGridProjectorMenu> type, int id, Inventory inventory, HoloGridProjectorBlockEntity host) {
        super(type, id, inventory, host);
        ConfigMenuInventory slots = host.getConfig().createMenuWrapper();
        for (int i = 0; i < slots.size(); i++) addSlot(new FakeSlot(slots, i), SlotSemantics.CONFIG);
        createPlayerInventorySlots(inventory);
    }

    public static void open(Player player, HoloGridProjectorBlockEntity host) {
        if (!player.level().isClientSide()) {
            MenuOpener.open(HardlightUpgradeMenu.HOLO_GRID_PROJECTOR.get(), player, MenuLocators.forBlockEntity(host));
        }
    }
}

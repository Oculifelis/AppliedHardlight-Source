package dev.oculifelis.appliedhardlight.menu;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.menu.AEBaseMenu;
import appeng.menu.MenuOpener;
import appeng.menu.SlotSemantics;
import appeng.menu.locator.MenuLocators;
import appeng.menu.slot.FakeSlot;
import appeng.util.ConfigInventory;
import appeng.util.ConfigMenuInventory;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

/**
 * The Holo Grid Projector's window: config slots set which stacks it shows, in order, like an AE2 interface's config
 * row. Left empty, it shows the network's most stocked items.
 */
public final class HoloGridProjectorMenu extends AEBaseMenu {
    private final HoloGridProjectorBlockEntity host;
    private final ConfigInventory filter;
    private boolean seeding;

    public HoloGridProjectorMenu(MenuType<HoloGridProjectorMenu> type, int id, Inventory inventory, HoloGridProjectorBlockEntity host) {
        super(type, id, inventory, host);
        this.host = host;
        this.filter = ConfigInventory.configTypes(HoloGridProjectorBlockEntity.MAX_FILTER).changeListener(this::onFilterChanged).build();
        if (isServerSide()) {
            seeding = true;
            List<AEKey> keys = host.getFilter();
            for (int i = 0; i < keys.size() && i < filter.size(); i++) filter.setStack(i, new GenericStack(keys.get(i), 0));
            seeding = false;
        }
        ConfigMenuInventory wrapper = filter.createMenuWrapper();
        for (int i = 0; i < filter.size(); i++) addSlot(new FakeSlot(wrapper, i), SlotSemantics.CONFIG);
        createPlayerInventorySlots(inventory);
    }

    public static void open(Player player, HoloGridProjectorBlockEntity host) {
        if (!player.level().isClientSide()) {
            MenuOpener.open(HardlightUpgradeMenu.HOLO_GRID_PROJECTOR.get(), player, MenuLocators.forBlockEntity(host));
        }
    }

    private void onFilterChanged() {
        if (seeding || !isServerSide()) return;
        List<AEKey> keys = new ArrayList<>();
        for (int i = 0; i < filter.size(); i++) keys.add(filter.getKey(i));
        host.setFilter(keys);
    }
}

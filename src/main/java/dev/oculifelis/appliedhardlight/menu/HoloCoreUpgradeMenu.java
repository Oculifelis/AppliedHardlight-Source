package dev.oculifelis.appliedhardlight.menu;

import appeng.menu.implementations.UpgradeableMenu;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

/** Acceleration Card slots of the Holo-Core. */
public final class HoloCoreUpgradeMenu extends UpgradeableMenu<HoloCoreBlockEntity> {
    public HoloCoreUpgradeMenu(MenuType<HoloCoreUpgradeMenu> type, int id, Inventory inventory, HoloCoreBlockEntity host) {
        super(type, id, inventory, host);
    }
}

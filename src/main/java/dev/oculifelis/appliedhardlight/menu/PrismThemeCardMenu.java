package dev.oculifelis.appliedhardlight.menu;

import appeng.api.implementations.menuobjects.ItemMenuHost;
import appeng.menu.AEBaseMenu;
import appeng.menu.MenuOpener;
import appeng.menu.guisync.GuiSync;
import appeng.menu.locator.MenuLocators;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

/** The Prism Theme Card's color window. A button's id is the place of its color in the loaded colors. */
public final class PrismThemeCardMenu extends AEBaseMenu {
    private final ItemMenuHost<?> host;

    /** The card's color. The held card itself is not sent to the client while this window is open. */
    @GuiSync(20)
    public String theme;

    public PrismThemeCardMenu(MenuType<PrismThemeCardMenu> type, int id, Inventory inventory, ItemMenuHost<?> host) {
        super(type, id, inventory, host);
        this.host = host;
        this.theme = PrismDyeCardItem.getThemeId(host.getItemStack()).toString();
    }

    public static void open(Player player, InteractionHand hand) {
        if (!player.level().isClientSide()) {
            MenuOpener.open(HardlightUpgradeMenu.PRISM_THEME_CARD.get(), player, MenuLocators.forHand(player, hand));
        }
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide() && host.isValid()) theme = PrismDyeCardItem.getThemeId(host.getItemStack()).toString();
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        List<ResourceLocation> themes = AHDataReload.getAllThemeIds();
        if (id < 0 || id >= themes.size() || !host.isValid()) return false;
        PrismDyeCardItem.setThemeId(host.getItemStack(), themes.get(id));
        return true;
    }
}

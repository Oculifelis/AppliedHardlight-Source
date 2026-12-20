package dev.oculifelis.appliedhardlight.client.gui;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import dev.oculifelis.appliedhardlight.menu.HoloGridProjectorMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The Holo Grid Projector's window: two rows of config slots, like an AE2 interface's config row. */
public class HoloGridProjectorScreen extends AEBaseScreen<HoloGridProjectorMenu> {
    public HoloGridProjectorScreen(HoloGridProjectorMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
    }
}

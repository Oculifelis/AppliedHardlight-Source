package dev.oculifelis.appliedhardlight.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Sends a window button press to the server as a vanilla menu button click; the server's menu decides what it does. */
public final class MenuButtons {
    private MenuButtons() {}

    public static void press(AbstractContainerMenu menu, int id) {
        var mc = Minecraft.getInstance();
        if (mc.gameMode != null) mc.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }
}

package dev.oculifelis.appliedhardlight.client.gui;

import appeng.api.config.RedstoneMode;
import appeng.api.config.Settings;
import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.SettingToggleButton;
import dev.oculifelis.appliedhardlight.menu.BridgeProjectorMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * The Bridge Projector's window: AE2's upgradeable machine screen with the mode button and AE2's own redstone
 * mode button on the left toolbar.
 */
public class BridgeProjectorScreen extends UpgradeableScreen<BridgeProjectorMenu> {
    private final ProjectorModeButton modeButton;
    private final SettingToggleButton<RedstoneMode> redstoneButton;

    public BridgeProjectorScreen(BridgeProjectorMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        this.modeButton = addToLeftToolbar(new ProjectorModeButton(b -> press(net.minecraft.client.Minecraft.getInstance().hasShiftDown() ? BridgeProjectorMenu.BUTTON_PREV_MODE : BridgeProjectorMenu.BUTTON_NEXT_MODE)));
        this.redstoneButton = addToLeftToolbar(new SettingToggleButton<>(Settings.REDSTONE_CONTROLLED,
                RedstoneMode.LOW_SIGNAL, rs -> rs != RedstoneMode.SIGNAL_PULSE,
                (button, backwards) -> press(backwards ? BridgeProjectorMenu.BUTTON_PREV_REDSTONE : BridgeProjectorMenu.BUTTON_NEXT_REDSTONE)));
    }

    private void press(int id) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.gameMode != null) mc.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        modeButton.set(menu.getProjectorMode());
        redstoneButton.set(menu.getRedStoneMode());
    }
}

package dev.oculifelis.appliedhardlight.client.gui;

import appeng.util.Icons;
import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.ScreenStyle;
import dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The Holo-Core's window: card slots, the showcase slot, the finished-craft slot and a cancel button for the shown job. */
public class HoloCoreScreen extends UpgradeableScreen<HoloCoreUpgradeMenu> {
    private final ToolbarIconButton cancelButton;

    public HoloCoreScreen(HoloCoreUpgradeMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        this.cancelButton = addToLeftToolbar(new ToolbarIconButton(() -> Icons.CLEAR,
                () -> List.of(
                        Component.translatable("gui.tooltips.appliedhardlight.holo_core_cancel"),
                        Component.translatable("gui.tooltips.appliedhardlight.holo_core_cancel.hint").withStyle(ChatFormatting.GRAY)),
                backwards -> MenuButtons.press(menu, HoloCoreUpgradeMenu.BUTTON_CANCEL_JOB)));
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        cancelButton.setVisibility(menu.showingJob);
    }
}

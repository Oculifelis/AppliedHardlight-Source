package dev.oculifelis.appliedhardlight.client.gui;

import appeng.client.gui.AEBaseScreen;
import appeng.util.Icons;
import appeng.client.gui.style.ScreenStyle;
import dev.oculifelis.appliedhardlight.menu.HoloPedestalMenu;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The Holo-Pedestal's window: the shown-stack slot and, when the network can craft it, AE2's craft button. */
public class HoloPedestalScreen extends AEBaseScreen<HoloPedestalMenu> {
    private final ToolbarIconButton craftButton;

    public HoloPedestalScreen(HoloPedestalMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        this.craftButton = addToLeftToolbar(new ToolbarIconButton(() -> Icons.CRAFT_HAMMER,
                () -> List.of(
                        Component.translatable("gui.tooltips.appliedhardlight.pedestal_craft"),
                        Component.translatable("gui.tooltips.appliedhardlight.pedestal_craft.hint").withStyle(ChatFormatting.GRAY)),
                backwards -> MenuButtons.press(menu, HoloPedestalMenu.BUTTON_CRAFT)));
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        craftButton.setVisibility(menu.craftable);
    }
}

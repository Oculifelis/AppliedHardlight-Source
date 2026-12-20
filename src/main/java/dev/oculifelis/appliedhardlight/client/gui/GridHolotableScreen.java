package dev.oculifelis.appliedhardlight.client.gui;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.menu.GridHolotableMenu;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The Grid Holotable's window, with the map zoom on AE2's left toolbar. */
public class GridHolotableScreen extends AEBaseScreen<GridHolotableMenu> {
    private static final String[] ZOOM = {"1.0x", "1.5x", "2.0x"};
    private final SheetIconButton zoomButton;

    public GridHolotableScreen(GridHolotableMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        this.zoomButton = addToLeftToolbar(SheetIconButton.sheet(AppliedHardlightMod.id("textures/gui/holotable_zoom.png"), 48,
                () -> List.of(
                        Component.translatable("gui.tooltips.appliedhardlight.holotable_zoom"),
                        Component.translatable("gui.tooltips.appliedhardlight.holotable_zoom.value", ZOOM[level()]),
                        Component.translatable("gui.tooltips.appliedhardlight.holotable_zoom.hint").withStyle(ChatFormatting.GRAY)),
                backwards -> MenuButtons.press(menu, backwards ? GridHolotableMenu.BUTTON_PREV_ZOOM : GridHolotableMenu.BUTTON_NEXT_ZOOM)));
    }

    private int level() {
        return Math.floorMod(menu.zoomLevel, 3);
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        zoomButton.setCell(level());
        setTextContent("zoom_status", Component.translatable("gui.appliedhardlight.holotable_zoom_status", ZOOM[level()]));
    }
}

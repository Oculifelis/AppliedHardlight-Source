package dev.oculifelis.appliedhardlight.client.gui;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.Scrollbar;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import dev.oculifelis.appliedhardlight.menu.PrismThemeCardMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** The Prism Theme Card's color window: one button per color, eight in a row. It scrolls when packs add more rows. */
public class PrismThemeCardScreen extends AEBaseScreen<PrismThemeCardMenu> {
    private static final int COLUMNS = 8;
    private static final int ROWS = 3;
    private static final int COLUMN_WIDTH = 20;
    private static final int ROW_HEIGHT = 22;
    private static final int GRID_LEFT = 10;
    private static final int GRID_TOP = 19;
    /** Where the style file puts the scrollbar. */
    private static final int TRACK_LEFT = 167;
    private static final int TRACK_WIDTH = 7;
    private static final int TRACK_HEIGHT = ROWS * ROW_HEIGHT - 2;

    private final Scrollbar scrollbar;
    private final List<ColorButton> buttons = new ArrayList<>();

    public PrismThemeCardScreen(PrismThemeCardMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        this.scrollbar = widgets.addScrollBar("scrollbar", Scrollbar.SMALL);
        this.scrollbar.setHeight(TRACK_HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        buttons.clear();
        for (HardlightTheme theme : AHDataReload.allThemes()) {
            int id = buttons.size();
            String name = theme.id().toString();
            buttons.add(addRenderableWidget(new ColorButton(theme, () -> name.equals(menu.theme), () -> MenuButtons.press(menu, id))));
        }
        placeButtons();
    }

    private void placeButtons() {
        int hiddenRows = Math.max(0, (buttons.size() + COLUMNS - 1) / COLUMNS - ROWS);
        scrollbar.setRange(0, hiddenRows, 1);
        scrollbar.setVisible(hiddenRows > 0);
        for (int i = 0; i < buttons.size(); i++) {
            int row = i / COLUMNS - scrollbar.getCurrentScroll();
            ColorButton button = buttons.get(i);
            button.setX(leftPos + GRID_LEFT + i % COLUMNS * COLUMN_WIDTH);
            button.setY(topPos + GRID_TOP + row * ROW_HEIGHT);
            button.setVisibility(row >= 0 && row < ROWS);
        }
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        placeButtons();
        ResourceLocation theme = ResourceLocation.tryParse(menu.theme);
        if (theme != null) {
            setTextContent("color_status", Component.translatable("gui.appliedhardlight.theme_card_status", PrismDyeCardItem.themeName(theme)));
        }
    }

    @Override
    public void drawBG(GuiGraphics graphics, int offsetX, int offsetY, int mouseX, int mouseY, float partialTicks) {
        super.drawBG(graphics, offsetX, offsetY, mouseX, mouseY, partialTicks);
        if (!scrollbar.isVisible()) return;
        int x = offsetX + TRACK_LEFT;
        int y = offsetY + GRID_TOP;
        graphics.fill(x - 1, y - 1, x + TRACK_WIDTH + 1, y + TRACK_HEIGHT + 1, 0xFF5B5B69);
        graphics.fill(x, y, x + TRACK_WIDTH, y + TRACK_HEIGHT, 0xFF8B8B9B);
    }
}

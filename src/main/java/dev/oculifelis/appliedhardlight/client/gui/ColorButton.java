package dev.oculifelis.appliedhardlight.client.gui;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.IconButton;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** An AE2 button that shows the shades of one hardlight color. The picked color has a white frame. */
final class ColorButton extends IconButton {
    private static final int Z = 3;
    private final HardlightTheme theme;
    private final BooleanSupplier picked;

    ColorButton(HardlightTheme theme, BooleanSupplier picked, Runnable press) {
        super(b -> press.run());
        this.theme = theme;
        this.picked = picked;
        setMessage(PrismDyeCardItem.themeName(theme.id()));
        // AE2 draws whatever getIcon gives, so the background is drawn once.
        setDisableBackground(true);
    }

    /** The plain button. The color goes on top of it. */
    @Override
    protected Icon getIcon() {
        return Icon.TOOLBAR_BUTTON_BACKGROUND;
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.renderWidget(graphics, mouseX, mouseY, partial);
        if (!visible) return;
        int x = getX() + 2;
        int y = getY() + 2;
        if (picked.getAsBoolean()) fill(graphics, x - 1, y - 1, 14, 14, 0xFFFFFF);
        fill(graphics, x, y, 12, 12, theme.darkColor());
        fill(graphics, x + 1, y + 1, 10, 10, theme.glowColor());
        fill(graphics, x + 1, y + 1, 10, 2, theme.packetTrailColor());
        fill(graphics, x + 1, y + 1, 2, 10, theme.packetTrailColor());
        fill(graphics, x + 1, y + 1, 2, 2, theme.coreColor());
    }

    private static void fill(GuiGraphics graphics, int x, int y, int width, int height, int rgb) {
        graphics.fill(x, y, x + width, y + height, Z, 0xFF000000 | rgb);
    }

    @Override
    public List<Component> getTooltipMessage() {
        return List.of(getMessage());
    }
}

package dev.oculifelis.appliedhardlight.client.gui;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.Icon;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.widgets.IconButton;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * AE2 toolbar button on AE2's own button background. The icon is either one of AE2's icons or a 16x16 cell of one of
 * this mod's icon sheets. A right-click presses it backwards, the way AE2's setting buttons cycle.
 */
public class SheetIconButton extends IconButton {
    public interface Handler {
        void press(boolean backwards);
    }

    @Nullable private final ResourceLocation sheet;
    private final int sheetWidth;
    @Nullable private final Icon aeIcon;
    private final Supplier<List<Component>> tooltip;
    private int cell;

    private SheetIconButton(@Nullable ResourceLocation sheet, int sheetWidth, @Nullable Icon aeIcon,
                            Supplier<List<Component>> tooltip, Handler handler) {
        super(b -> handler.press(rightClick()));
        this.sheet = sheet;
        this.sheetWidth = sheetWidth;
        this.aeIcon = aeIcon;
        this.tooltip = tooltip;
        // AE2 draws whatever getIcon gives, so a sheet button gives it the button background and has it drawn once.
        setDisableBackground(sheet != null);
    }

    /** A button drawn from a cell of one of this mod's icon sheets (16 high, cells side by side). */
    public static SheetIconButton sheet(ResourceLocation sheet, int sheetWidth, Supplier<List<Component>> tooltip, Handler handler) {
        return new SheetIconButton(sheet, sheetWidth, null, tooltip, handler);
    }

    /** A button with one of AE2's own icons. */
    public static SheetIconButton ae(Icon icon, Supplier<List<Component>> tooltip, Handler handler) {
        return new SheetIconButton(null, 0, icon, tooltip, handler);
    }

    private static boolean rightClick() {
        return Minecraft.getInstance().screen instanceof AEBaseScreen<?> screen && screen.isHandlingRightClick();
    }

    public void setCell(int cell) {
        this.cell = cell;
    }

    @Override
    protected Icon getIcon() {
        return aeIcon != null ? aeIcon : Icon.TOOLBAR_BUTTON_BACKGROUND;
    }

    @Override
    public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partial) {
        super.renderWidget(guiGraphics, mouseX, mouseY, partial);
        if (!visible || sheet == null) return;
        Blitter.texture(sheet, sheetWidth, 16).src(cell * 16, 0, 16, 16)
                .dest(getX(), getY()).blit(guiGraphics);
    }

    @Override
    public List<Component> getTooltipMessage() {
        return tooltip.get();
    }
}

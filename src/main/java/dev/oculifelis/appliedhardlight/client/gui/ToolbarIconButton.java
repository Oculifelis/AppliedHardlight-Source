package dev.oculifelis.appliedhardlight.client.gui;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.widgets.IconButton;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * AE2 toolbar button, drawn by AE2 on its own button background. The icon is a GUI sprite, either one of AE2's or one
 * of this mod's (textures/gui/sprites/icon). A right-click presses it backwards, the way AE2's setting buttons cycle.
 */
public class ToolbarIconButton extends IconButton {
    public interface Handler {
        void press(boolean backwards);
    }

    private final Supplier<Identifier> icon;
    private final Supplier<List<Component>> tooltip;

    public ToolbarIconButton(Supplier<Identifier> icon, Supplier<List<Component>> tooltip, Handler handler) {
        super(b -> handler.press(rightClick()));
        this.icon = icon;
        this.tooltip = tooltip;
    }

    private static boolean rightClick() {
        return Minecraft.getInstance().gui.screen() instanceof AEBaseScreen<?> screen && screen.isHandlingRightClick();
    }

    @Override
    protected Identifier getIcon() {
        return icon.get();
    }

    @Override
    public List<Component> getTooltipMessage() {
        return tooltip.get();
    }
}

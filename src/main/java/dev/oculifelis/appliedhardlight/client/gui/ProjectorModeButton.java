package dev.oculifelis.appliedhardlight.client.gui;

import appeng.client.gui.Icon;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.widgets.IconButton;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity.Mode;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** AE2 toolbar button that cycles the Bridge Projector's mode, drawn on AE2's own button background. */
public class ProjectorModeButton extends IconButton {
    private static final ResourceLocation ICONS = AppliedHardlightMod.id("textures/gui/projector_modes.png");
    private Mode mode = Mode.BRIDGE;

    public ProjectorModeButton(OnPress onPress) {
        super(onPress);
    }

    public void set(Mode mode) {
        this.mode = mode;
    }

    @Override
    protected Icon getIcon() {
        return null;
    }

    @Override
    public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partial) {
        super.renderWidget(guiGraphics, mouseX, mouseY, partial);
        if (!visible) return;
        int yOffset = isHovered() ? 1 : 0;
        Blitter.texture(ICONS, 48, 16).src(mode.ordinal() * 16, 0, 16, 16)
                .dest(getX(), getY() + 1 + yOffset).zOffset(3).blit(guiGraphics);
    }

    @Override
    public List<Component> getTooltipMessage() {
        String key = "gui.tooltips.appliedhardlight.projector_mode." + mode.getSerializedName();
        return List.of(
                Component.translatable("gui.tooltips.appliedhardlight.projector_mode"),
                Component.translatable(key),
                Component.translatable(key + ".hint").withStyle(ChatFormatting.GRAY));
    }
}

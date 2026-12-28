package dev.oculifelis.appliedhardlight.client.gui;

import appeng.api.config.RedstoneMode;
import appeng.api.config.Settings;
import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.SettingToggleButton;
import appeng.core.definitions.AEItems;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity.Mode;
import dev.oculifelis.appliedhardlight.menu.BridgeProjectorMenu;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * The Bridge Projector's window: AE2's upgradeable machine screen with the mode button, the bridge pattern button in
 * bridge mode and, once a Redstone Card is installed, AE2's own redstone mode button on the left toolbar.
 */
public class BridgeProjectorScreen extends UpgradeableScreen<BridgeProjectorMenu> {
    private final ToolbarIconButton patternButton;
    private final SettingToggleButton<RedstoneMode> redstoneButton;

    public BridgeProjectorScreen(BridgeProjectorMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        addToLeftToolbar(new ToolbarIconButton(
                () -> AppliedHardlightMod.id("icon/projector_mode_" + menu.getProjectorMode().getSerializedName()),
                this::modeTooltip,
                backwards -> MenuButtons.press(menu, backwards ? BridgeProjectorMenu.BUTTON_PREV_MODE : BridgeProjectorMenu.BUTTON_NEXT_MODE)));
        this.patternButton = addToLeftToolbar(new ToolbarIconButton(
                () -> AppliedHardlightMod.id("icon/bridge_pattern_" + menu.getBridgePattern().folder()),
                this::patternTooltip,
                backwards -> MenuButtons.press(menu, backwards ? BridgeProjectorMenu.BUTTON_PREV_PATTERN : BridgeProjectorMenu.BUTTON_NEXT_PATTERN)));
        this.redstoneButton = addToLeftToolbar(new SettingToggleButton<>(Settings.REDSTONE_CONTROLLED,
                RedstoneMode.LOW_SIGNAL, rs -> rs != RedstoneMode.SIGNAL_PULSE,
                (button, backwards) -> MenuButtons.press(menu, backwards ? BridgeProjectorMenu.BUTTON_PREV_REDSTONE : BridgeProjectorMenu.BUTTON_NEXT_REDSTONE)));
    }

    private List<Component> modeTooltip() {
        Mode mode = menu.getProjectorMode();
        String key = "gui.tooltips.appliedhardlight.projector_mode." + mode.getSerializedName();
        return List.of(
                Component.translatable("gui.tooltips.appliedhardlight.projector_mode"),
                Component.translatable(key),
                Component.translatable(key + ".hint").withStyle(ChatFormatting.GRAY));
    }

    private List<Component> patternTooltip() {
        return List.of(
                Component.translatable("gui.appliedhardlight.bridge_pattern"),
                Component.translatable("gui.appliedhardlight.bridge_pattern." + menu.getBridgePattern().folder()).withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        patternButton.setVisibility(menu.getProjectorMode() == Mode.BRIDGE);
        redstoneButton.set(menu.getRedStoneMode());
        redstoneButton.setVisibility(menu.hasUpgrade(AEItems.REDSTONE_CARD));
    }
}

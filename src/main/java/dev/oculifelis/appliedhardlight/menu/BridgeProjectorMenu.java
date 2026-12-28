package dev.oculifelis.appliedhardlight.menu;

import appeng.api.config.RedstoneMode;
import appeng.api.config.Settings;
import appeng.api.util.IConfigManager;
import appeng.menu.MenuOpener;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.UpgradeableMenu;
import appeng.menu.locator.MenuLocators;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity.Mode;
import dev.oculifelis.appliedhardlight.config.BridgeTileStyle;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

/**
 * The Bridge Projector's window, built on AE2's upgradeable machine menu: Capacity Cards on the right, the mode,
 * bridge pattern and redstone buttons on the left toolbar. Button clicks reach the server as menu button clicks (ids below), the way vanilla menu buttons do.
 */
public final class BridgeProjectorMenu extends UpgradeableMenu<BridgeProjectorBlockEntity> {

    public static final int BUTTON_NEXT_MODE = 0;
    public static final int BUTTON_PREV_MODE = 1;
    public static final int BUTTON_NEXT_REDSTONE = 2;
    public static final int BUTTON_PREV_REDSTONE = 3;
    public static final int BUTTON_NEXT_PATTERN = 4;
    public static final int BUTTON_PREV_PATTERN = 5;

    @GuiSync(20)
    public Mode projectorMode = Mode.BRIDGE;
    @GuiSync(21)
    public BridgeTileStyle bridgePattern = BridgeTileStyle.CLASSIC;

    public BridgeProjectorMenu(MenuType<BridgeProjectorMenu> type, int id, Inventory inventory, BridgeProjectorBlockEntity host) {
        super(type, id, inventory, host);
    }

    public static void open(Player player, BridgeProjectorBlockEntity host) {
        if (!player.level().isClientSide()) {
            MenuOpener.open(HardlightUpgradeMenu.BRIDGE_PROJECTOR.get(), player, MenuLocators.forBlockEntity(host));
        }
    }

    @Override
    protected void loadSettingsFromHost(IConfigManager cm) {
        setRedStoneMode(cm.getSetting(Settings.REDSTONE_CONTROLLED));
        projectorMode = cm.getSetting(BridgeProjectorBlockEntity.PROJECTOR_MODE);
        bridgePattern = cm.getSetting(BridgeProjectorBlockEntity.BRIDGE_PATTERN);
    }

    public Mode getProjectorMode() { return projectorMode; }
    public BridgeTileStyle getBridgePattern() { return bridgePattern; }

    /** The redstone modes the projector offers, in button order. */
    public static final RedstoneMode[] REDSTONE_MODES = {RedstoneMode.LOW_SIGNAL, RedstoneMode.HIGH_SIGNAL, RedstoneMode.IGNORE};

    public static RedstoneMode stepRedstone(RedstoneMode current, boolean backwards) {
        int i = 0;
        for (int k = 0; k < REDSTONE_MODES.length; k++) if (REDSTONE_MODES[k] == current) i = k;
        int n = REDSTONE_MODES.length;
        return REDSTONE_MODES[((i + (backwards ? -1 : 1)) % n + n) % n];
    }

    public static Mode stepMode(Mode current, boolean backwards) {
        Mode[] all = Mode.values();
        int n = all.length;
        return all[((current.ordinal() + (backwards ? -1 : 1)) % n + n) % n];
    }

    public static BridgeTileStyle stepPattern(BridgeTileStyle current, boolean backwards) {
        BridgeTileStyle[] all = BridgeTileStyle.values();
        return all[Math.floorMod(current.ordinal() + (backwards ? -1 : 1), all.length)];
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        switch (id) {
            case BUTTON_NEXT_MODE -> cycleMode(false);
            case BUTTON_PREV_MODE -> cycleMode(true);
            case BUTTON_NEXT_REDSTONE -> cycleRedstone(false);
            case BUTTON_PREV_REDSTONE -> cycleRedstone(true);
            case BUTTON_NEXT_PATTERN -> cyclePattern(false);
            case BUTTON_PREV_PATTERN -> cyclePattern(true);
            default -> { return false; }
        }
        return true;
    }

    /** Server side: steps the projector's mode. */
    public void cycleMode(boolean backwards) {
        getHost().setMode(stepMode(getHost().getMode(), backwards));
    }

    /** Server side: steps the pattern on the bridge's tiles. */
    public void cyclePattern(boolean backwards) {
        getHost().setBridgePattern(stepPattern(getHost().getBridgePattern(), backwards));
    }

    /** Server side: steps the redstone mode through low signal, high signal and ignore. */
    public void cycleRedstone(boolean backwards) {
        getHost().setRedstoneMode(stepRedstone(getHost().getRedstoneMode(), backwards));
    }
}

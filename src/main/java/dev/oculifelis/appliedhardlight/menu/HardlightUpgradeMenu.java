package dev.oculifelis.appliedhardlight.menu;

import appeng.core.definitions.AEItems;
import appeng.menu.MenuOpener;
import appeng.menu.implementations.UpgradeableMenu;
import appeng.menu.locator.MenuLocators;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.UpgradableHardlightGridBE;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;

public final class HardlightUpgradeMenu extends UpgradeableMenu<UpgradableHardlightGridBE> {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, AppliedHardlightMod.MOD_ID);

    /** Registers the window only while its feature group is on; otherwise an unbound holder (isPresent() is false). */
    private static <M extends net.minecraft.world.inventory.AbstractContainerMenu> RegistryObject<MenuType<M>> menu(
            AHFeatures group, String name, java.util.function.Supplier<MenuType<M>> factory) {
        return group.on() ? MENUS.register(name, factory) : RegistryObject.create(AppliedHardlightMod.id(name), Registries.MENU, AppliedHardlightMod.MOD_ID);
    }

    public static final RegistryObject<MenuType<HardlightUpgradeMenu>> CAPACITY =
            menu(AHFeatures.OPTICAL_NETWORK, "capacity_upgrades", () -> HardlightMenuTypes.create(HardlightUpgradeMenu::new, UpgradableHardlightGridBE.class));

    public static final RegistryObject<MenuType<HoloCoreUpgradeMenu>> HOLO_CORE =
            menu(AHFeatures.HOLO_CRAFTING, "holo_core_upgrades", () -> HardlightMenuTypes.create(HoloCoreUpgradeMenu::new, HoloCoreBlockEntity.class));

    public static final RegistryObject<MenuType<BridgeProjectorMenu>> BRIDGE_PROJECTOR =
            menu(AHFeatures.HARDLIGHT_BRIDGES, "bridge_projector", () -> HardlightMenuTypes.create(BridgeProjectorMenu::new, dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity.class));

    public static final RegistryObject<MenuType<GridHolotableMenu>> GRID_HOLOTABLE =
            menu(AHFeatures.GRID_HOLOTABLE, "grid_holotable", () -> HardlightMenuTypes.create(GridHolotableMenu::new, dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity.class));

    public static final RegistryObject<MenuType<HoloPedestalMenu>> HOLO_PEDESTAL =
            menu(AHFeatures.HOLO_CRAFTING, "holo_pedestal", () -> HardlightMenuTypes.create(HoloPedestalMenu::new, dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity.class));

    public static final RegistryObject<MenuType<HoloGridProjectorMenu>> HOLO_GRID_PROJECTOR =
            menu(AHFeatures.HOLO_SIGNS, "holo_grid_projector", () -> HardlightMenuTypes.create(HoloGridProjectorMenu::new, dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity.class));

    public static final RegistryObject<MenuType<PrismThemeCardMenu>> PRISM_THEME_CARD =
            menu(AHFeatures.PRISM_DYE_CARD, "prism_theme_card", () -> HardlightMenuTypes.create(PrismThemeCardMenu::new,
                    appeng.api.implementations.menuobjects.ItemMenuHost.class,
                    host -> net.minecraft.network.chat.Component.translatable("item.appliedhardlight.prism_dye_card")));

    public HardlightUpgradeMenu(MenuType<HardlightUpgradeMenu> type, int id, Inventory inventory,
                                UpgradableHardlightGridBE host) {
        super(type, id, inventory, host);
    }

    public static void open(Player player, UpgradableHardlightGridBE host) {
        if (!player.level().isClientSide) {
            MenuOpener.open(CAPACITY.get(), player, MenuLocators.forBlockEntity(host));
        }
    }

    public static void openHoloCore(Player player, HoloCoreBlockEntity host) {
        if (!player.level().isClientSide) {
            MenuOpener.open(HOLO_CORE.get(), player, MenuLocators.forBlockEntity(host));
        }
    }

    public static void onCapacityCardUse(PlayerInteractEvent.RightClickBlock event) {
        // A plain right-click with a card opens the window; sneak-right-click installs it through AE2's own card use.
        // Another mod (a land claim) refused the use of the block. AE2's wrench stops there too.
        if (event.getUseBlock() == Event.Result.DENY || event.getEntity().isSpectator()) return;
        if (event.getEntity().isShiftKeyDown()) return;
        if (AEItems.SPEED_CARD.isSameAs(event.getItemStack())
                && event.getLevel().getBlockEntity(event.getPos()) instanceof HoloCoreBlockEntity core) {
            openHoloCore(event.getEntity(), core);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
            return;
        }
        if (AEItems.CAPACITY_CARD.isSameAs(event.getItemStack())
                && event.getLevel().getBlockEntity(event.getPos()) instanceof UpgradableHardlightGridBE host) {
            if (host instanceof dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity projector) {
                BridgeProjectorMenu.open(event.getEntity(), projector);
            } else {
                open(event.getEntity(), host);
            }
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
        }
    }
}

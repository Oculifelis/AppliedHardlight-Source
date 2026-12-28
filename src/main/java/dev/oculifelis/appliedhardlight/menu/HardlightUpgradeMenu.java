package dev.oculifelis.appliedhardlight.menu;

import appeng.core.definitions.AEItems;
import appeng.menu.MenuOpener;
import appeng.menu.implementations.MenuTypeBuilder;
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
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HardlightUpgradeMenu extends UpgradeableMenu<UpgradableHardlightGridBE> {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, AppliedHardlightMod.MOD_ID);

    /** Registers the window only while its feature group is on; otherwise an unbound holder (isBound() is false). */
    private static <M extends net.minecraft.world.inventory.AbstractContainerMenu> DeferredHolder<MenuType<?>, MenuType<M>> menu(
            AHFeatures group, String name, java.util.function.Supplier<MenuType<M>> factory) {
        return group.on() ? MENUS.register(name, factory) : DeferredHolder.create(Registries.MENU, AppliedHardlightMod.id(name));
    }

    public static final DeferredHolder<MenuType<?>, MenuType<HardlightUpgradeMenu>> CAPACITY =
            menu(AHFeatures.OPTICAL_NETWORK, "capacity_upgrades", () -> MenuTypeBuilder
                    .create(HardlightUpgradeMenu::new, UpgradableHardlightGridBE.class)
                    .withMenuTitle(host -> host.getBlockState().getBlock().getName())
                    .buildUnregistered(AppliedHardlightMod.id("capacity_upgrades")));

    public static final DeferredHolder<MenuType<?>, MenuType<HoloCoreUpgradeMenu>> HOLO_CORE =
            menu(AHFeatures.HOLO_CRAFTING, "holo_core_upgrades", () -> MenuTypeBuilder
                    .create(HoloCoreUpgradeMenu::new, HoloCoreBlockEntity.class)
                    .withMenuTitle(host -> host.getBlockState().getBlock().getName())
                    .buildUnregistered(AppliedHardlightMod.id("holo_core_upgrades")));

    public static final DeferredHolder<MenuType<?>, MenuType<BridgeProjectorMenu>> BRIDGE_PROJECTOR =
            menu(AHFeatures.HARDLIGHT_BRIDGES, "bridge_projector", () -> MenuTypeBuilder
                    .create(BridgeProjectorMenu::new, dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity.class)
                    .withMenuTitle(host -> host.getBlockState().getBlock().getName())
                    .buildUnregistered(AppliedHardlightMod.id("bridge_projector")));

    public static final DeferredHolder<MenuType<?>, MenuType<GridHolotableMenu>> GRID_HOLOTABLE =
            menu(AHFeatures.GRID_HOLOTABLE, "grid_holotable", () -> MenuTypeBuilder
                    .create(GridHolotableMenu::new, dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity.class)
                    .withMenuTitle(host -> host.getBlockState().getBlock().getName())
                    .buildUnregistered(AppliedHardlightMod.id("grid_holotable")));

    public static final DeferredHolder<MenuType<?>, MenuType<HoloPedestalMenu>> HOLO_PEDESTAL =
            menu(AHFeatures.HOLO_CRAFTING, "holo_pedestal", () -> MenuTypeBuilder
                    .create(HoloPedestalMenu::new, dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity.class)
                    .withMenuTitle(host -> host.getBlockState().getBlock().getName())
                    .buildUnregistered(AppliedHardlightMod.id("holo_pedestal")));

    public static final DeferredHolder<MenuType<?>, MenuType<HoloGridProjectorMenu>> HOLO_GRID_PROJECTOR =
            menu(AHFeatures.HOLO_SIGNS, "holo_grid_projector", () -> MenuTypeBuilder
                    .create(HoloGridProjectorMenu::new, dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity.class)
                    .withMenuTitle(host -> host.getBlockState().getBlock().getName())
                    .buildUnregistered(AppliedHardlightMod.id("holo_grid_projector")));

    public static final DeferredHolder<MenuType<?>, MenuType<PrismThemeCardMenu>> PRISM_THEME_CARD =
            menu(AHFeatures.PRISM_DYE_CARD, "prism_theme_card", () -> MenuTypeBuilder
                    .create(PrismThemeCardMenu::new, appeng.api.implementations.menuobjects.ItemMenuHost.class)
                    .withMenuTitle(host -> net.minecraft.network.chat.Component.translatable("item.appliedhardlight.prism_dye_card"))
                    .buildUnregistered(AppliedHardlightMod.id("prism_theme_card")));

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
        if (event.getUseBlock().isFalse() || event.getEntity().isSpectator()) return;
        // A plain right-click with a card opens the window; sneak-right-click installs it through AE2's own card use.
        if (event.getEntity().isShiftKeyDown()) return;
        if (AEItems.SPEED_CARD.is(event.getItemStack())
                && event.getLevel().getBlockEntity(event.getPos()) instanceof HoloCoreBlockEntity core) {
            openHoloCore(event.getEntity(), core);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
            return;
        }
        if (AEItems.CAPACITY_CARD.is(event.getItemStack())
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

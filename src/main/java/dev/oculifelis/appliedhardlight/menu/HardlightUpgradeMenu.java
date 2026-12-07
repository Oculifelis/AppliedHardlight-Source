package dev.oculifelis.appliedhardlight.menu;

import appeng.core.definitions.AEItems;
import appeng.menu.MenuOpener;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.UpgradeableMenu;
import appeng.menu.locator.MenuLocators;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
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

    public static final DeferredHolder<MenuType<?>, MenuType<HardlightUpgradeMenu>> CAPACITY =
            MENUS.register("capacity_upgrades", () -> MenuTypeBuilder
                    .create(HardlightUpgradeMenu::new, UpgradableHardlightGridBE.class)
                    .withMenuTitle(host -> host.getBlockState().getBlock().getName())
                    .buildUnregistered(AppliedHardlightMod.id("capacity_upgrades")));

    public static final DeferredHolder<MenuType<?>, MenuType<HoloCoreUpgradeMenu>> HOLO_CORE =
            MENUS.register("holo_core_upgrades", () -> MenuTypeBuilder
                    .create(HoloCoreUpgradeMenu::new, HoloCoreBlockEntity.class)
                    .withMenuTitle(host -> host.getBlockState().getBlock().getName())
                    .buildUnregistered(AppliedHardlightMod.id("holo_core_upgrades")));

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
        if (AEItems.SPEED_CARD.is(event.getItemStack())
                && event.getLevel().getBlockEntity(event.getPos()) instanceof HoloCoreBlockEntity core) {
            openHoloCore(event.getEntity(), core);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
            return;
        }
        if (AEItems.CAPACITY_CARD.is(event.getItemStack())
                && event.getLevel().getBlockEntity(event.getPos()) instanceof UpgradableHardlightGridBE host) {
            // Handle this before the card's AE2 sneak-use shortcut can install it directly.
            open(event.getEntity(), host);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
        }
    }
}

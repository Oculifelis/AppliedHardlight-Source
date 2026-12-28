package dev.oculifelis.appliedhardlight.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocator;
import appeng.menu.locator.MenuLocators;
import dev.oculifelis.appliedhardlight.client.ClientPackets;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkHooks;

/**
 * Menu types that open through AE2's {@link MenuOpener}. AE2's own MenuTypeBuilder on this version always registers
 * under the ae2 namespace, so this does the same work and leaves the id to this mod.
 */
final class HardlightMenuTypes {
    @FunctionalInterface
    interface Factory<M extends AEBaseMenu, H> {
        M create(MenuType<M> type, int id, Inventory inventory, H host);
    }

    private HardlightMenuTypes() {}

    static <M extends AEBaseMenu, H extends BlockEntity> MenuType<M> create(Factory<M, H> factory, Class<H> hostType) {
        return create(factory, hostType, host -> host.getBlockState().getBlock().getName());
    }

    /** For a window that is not a block's, such as a held item's, with the title it gives itself. */
    static <M extends AEBaseMenu, H> MenuType<M> create(Factory<M, H> factory, Class<H> hostType, Function<H, Component> title) {
        return new Builder<>(factory, hostType, title).type;
    }

    private static final class Builder<M extends AEBaseMenu, H> {
        private final Factory<M, H> factory;
        private final Class<H> hostType;
        private final Function<H, Component> title;
        private final MenuType<M> type;

        Builder(Factory<M, H> factory, Class<H> hostType, Function<H, Component> title) {
            this.factory = factory;
            this.hostType = hostType;
            this.title = title;
            this.type = IForgeMenuType.create(this::fromNetwork);
            MenuOpener.addOpener(type, this::open);
        }

        private M fromNetwork(int id, Inventory inventory, FriendlyByteBuf buf) {
            MenuLocator locator = MenuLocators.readFromPacket(buf);
            H host = locator.locate(inventory.player, hostType);
            if (host == null) {
                // The block is not on this client (yet, or any more), so tell the server its window never opened, as AE2 does.
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPackets.closeMenu(id));
                throw new IllegalStateException("No menu host at " + locator + ". Closing the menu.");
            }
            M menu = factory.create(type, id, inventory, host);
            menu.setReturnedFromSubScreen(buf.readBoolean());
            return menu;
        }

        private boolean open(Player player, MenuLocator locator, boolean fromSubMenu) {
            if (!(player instanceof ServerPlayer server)) return false;
            H host = locator.locate(player, hostType);
            if (host == null) return false;
            NetworkHooks.openScreen(server, new SimpleMenuProvider((id, inventory, opener) -> {
                M menu = factory.create(type, id, inventory, host);
                menu.setLocator(locator);
                return menu;
            }, title.apply(host)), buf -> {
                MenuLocators.writeToPacket(buf, locator);
                buf.writeBoolean(fromSubMenu);
            });
            return true;
        }
    }
}

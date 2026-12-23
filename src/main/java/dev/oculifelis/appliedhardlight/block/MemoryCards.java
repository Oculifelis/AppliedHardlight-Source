package dev.oculifelis.appliedhardlight.block;

import appeng.api.ids.AEComponents;
import appeng.api.implementations.items.IMemoryCard;
import appeng.api.implementations.items.MemoryCardMessages;
import appeng.items.tools.MemoryCardItem;
import dev.oculifelis.appliedhardlight.block.entity.AbstractHardlightGridBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * AE2 Memory Card on Applied Hardlight blocks, the same way AE2 machines take it: sneak-right-click saves the
 * block's settings to the card, right-click pastes them. A card saved from another kind of block pastes only what
 * the two share (cards, AE2 settings), with AE2's own message.
 */
public final class MemoryCards {
    private MemoryCards() {}

    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getUseBlock().isFalse() || event.getEntity().isSpectator()) return;
        ItemStack held = event.getItemStack();
        if (!(held.getItem() instanceof IMemoryCard)) return;
        Level level = event.getLevel();
        if (!(level.getBlockEntity(event.getPos()) instanceof AbstractHardlightGridBE)) return;
        if (!level.isClientSide) use(level, event.getPos(), event.getEntity(), held);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        event.setCanceled(true);
    }

    /** Server side: a sneaking player saves the block's settings to the card, otherwise the card's are pasted. */
    public static void use(Level level, BlockPos pos, Player player, ItemStack held) {
        if (!(held.getItem() instanceof IMemoryCard memoryCard)
                || !(level.getBlockEntity(pos) instanceof AbstractHardlightGridBE be)) return;
        Component source = level.getBlockState(pos).getBlock().getName();
        if (player.isShiftKeyDown()) {
            DataComponentMap.Builder builder = DataComponentMap.builder();
            be.exportSettings(builder);
            builder.set(AEComponents.EXPORTED_SETTINGS_SOURCE, source);
            MemoryCardItem.clearCard(held);
            held.applyComponents(builder.build());
            memoryCard.notifyUser(player, MemoryCardMessages.SETTINGS_SAVED);
        } else if (source.equals(held.get(AEComponents.EXPORTED_SETTINGS_SOURCE))) {
            be.importSettings(held.getComponents(), player);
            memoryCard.notifyUser(player, MemoryCardMessages.SETTINGS_LOADED);
        } else {
            MemoryCardItem.importGenericSettingsAndNotify(be, held.getComponents(), player);
        }
    }
}

package dev.oculifelis.appliedhardlight.item;

import appeng.api.implementations.menuobjects.IMenuItem;
import appeng.api.implementations.menuobjects.ItemMenuHost;
import appeng.helpers.IMouseWheelItem;

import dev.oculifelis.appliedhardlight.block.entity.AbstractHardlightGridBE;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.menu.PrismThemeCardMenu;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Prism Theme Card. A click in the air opens its color window, as AE2's handheld items open theirs. As with AE2's Color
 * Applicator, a sneak click on a block that takes no theme steps to the next one, and the mouse-wheel modifier key with
 * the wheel steps both ways. A click on any Applied Hardlight block or Fluix Mirror applies the theme.
 */
public class PrismDyeCardItem extends Item implements IMouseWheelItem, IMenuItem {
    public PrismDyeCardItem(Properties props) {
        super(props);
    }

    public static ResourceLocation getThemeId(ItemStack stack) {
        ResourceLocation id = AHDataComponents.THEME_ID.get(stack);
        return id != null ? id : HardlightTheme.DEFAULT_ID;
    }

    public static Component themeName(ResourceLocation id) {
        String path = id.getPath();
        String fallback = path.isEmpty() ? path : Character.toUpperCase(path.charAt(0)) + path.substring(1).replace('_', ' ');
        return Component.translatableWithFallback("theme." + id.getNamespace() + "." + path, fallback);
    }

    public static void setThemeId(ItemStack stack, ResourceLocation id) {
        AHDataComponents.THEME_ID.set(stack, id);
    }

    private static void step(ItemStack stack, int step) {
        setThemeId(stack, AHDataReload.stepTheme(getThemeId(stack), step));
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().append(" - ").append(themeName(getThemeId(stack)));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        PrismThemeCardMenu.open(player, hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public ItemMenuHost getMenuHost(Player player, int inventorySlot, ItemStack stack, @Nullable BlockPos pos) {
        return new ItemMenuHost(player, inventorySlot, stack) {
            /** The window closes once the card leaves its slot. */
            @Override
            public boolean onBroadcastChanges(AbstractContainerMenu menu) {
                return ensureItemStillInSlot();
            }
        };
    }

    @Override
    public void onWheel(ItemStack stack, boolean up) {
        step(stack, up ? 1 : -1);
    }

    /** Runs before the block's own click handling, so a plain right-click dyes any Applied Hardlight block. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        return apply(ctx);
    }

    /** A click on a block that takes no theme fails, as with the Color Applicator, so it does not step the theme as a click in the air. */
    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        InteractionResult result = apply(ctx);
        return result == InteractionResult.PASS ? InteractionResult.FAIL : result;
    }

    private static InteractionResult apply(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockEntity be = level.getBlockEntity(ctx.getClickedPos());
        ResourceLocation theme = getThemeId(ctx.getItemInHand());
        if (be instanceof AbstractHardlightGridBE gridBe) {
            if (!level.isClientSide) {
                gridBe.setThemeId(theme);
                level.playSound(null, ctx.getClickedPos(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5f, 1.55f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        } else if (be instanceof FluixMirrorBlockEntity mirror) {
            if (!level.isClientSide) {
                mirror.setThemeId(theme);
                level.playSound(null, ctx.getClickedPos(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5f, 1.55f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        Player player = ctx.getPlayer();
        if (player != null && player.isShiftKeyDown()) {
            step(ctx.getItemInHand(), 1);
            if (level.isClientSide) player.displayClientMessage(ctx.getItemInHand().getHoverName(), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.appliedhardlight.theme_card", themeName(getThemeId(stack))));
        tooltip.add(Component.translatable("tooltip.appliedhardlight.theme_card.hint").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}

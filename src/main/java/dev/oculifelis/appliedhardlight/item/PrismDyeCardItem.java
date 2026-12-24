package dev.oculifelis.appliedhardlight.item;

import appeng.helpers.IMouseWheelItem;
import dev.oculifelis.appliedhardlight.block.entity.AbstractHardlightGridBE;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.function.Consumer;

/**
 * Prism Dye Card. Handled like AE2's Color Applicator: a click in the air steps to the next theme (the item name shows
 * the theme), a sneak click on a block that takes no theme also steps, and the mouse-wheel modifier key with the wheel
 * steps both ways. A click on any Applied Hardlight block or Fluix Mirror applies the theme.
 */
public class PrismDyeCardItem extends Item implements IMouseWheelItem {
    public PrismDyeCardItem(Properties props) {
        super(props);
    }

    public static Identifier getThemeId(ItemStack stack) {
        Identifier id = stack.get(AHDataComponents.THEME_ID);
        return id != null ? id : HardlightTheme.DEFAULT_ID;
    }

    public static Component themeName(Identifier id) {
        String path = id.getPath();
        String fallback = path.isEmpty() ? path : Character.toUpperCase(path.charAt(0)) + path.substring(1).replace('_', ' ');
        return Component.translatableWithFallback("theme." + id.getNamespace() + "." + path, fallback);
    }

    private static void step(ItemStack stack, int step) {
        stack.set(AHDataComponents.THEME_ID, AHDataReload.stepTheme(getThemeId(stack), step));
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().append(" - ").append(themeName(getThemeId(stack)));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        step(stack, 1);
        if (level.isClientSide()) {
            player.sendOverlayMessage(stack.getHoverName());
        } else {
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.4f, 1.5f);
        }
        return InteractionResult.SUCCESS;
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
        Identifier theme = getThemeId(ctx.getItemInHand());
        if (be instanceof AbstractHardlightGridBE gridBe) {
            if (!level.isClientSide()) {
                gridBe.setThemeId(theme);
                level.playSound(null, ctx.getClickedPos(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5f, 1.55f);
            }
            return InteractionResult.SUCCESS;
        } else if (be instanceof FluixMirrorBlockEntity mirror) {
            if (!level.isClientSide()) {
                mirror.setThemeId(theme);
                level.playSound(null, ctx.getClickedPos(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5f, 1.55f);
            }
            return InteractionResult.SUCCESS;
        }
        Player player = ctx.getPlayer();
        if (player != null && player.isShiftKeyDown()) {
            step(ctx.getItemInHand(), 1);
            if (level.isClientSide()) player.sendOverlayMessage(ctx.getItemInHand().getHoverName());
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.appliedhardlight.theme_card", themeName(getThemeId(stack))));
        tooltip.accept(Component.translatable("tooltip.appliedhardlight.theme_card.hint").withStyle(ChatFormatting.GRAY));
    }
}

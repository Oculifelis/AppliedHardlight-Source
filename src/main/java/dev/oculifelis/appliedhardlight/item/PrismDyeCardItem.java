package dev.oculifelis.appliedhardlight.item;

import dev.oculifelis.appliedhardlight.block.entity.AbstractHardlightGridBE;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

public class PrismDyeCardItem extends Item {
    public PrismDyeCardItem(Properties props) {
        super(props);
    }

    public static ResourceLocation getThemeId(ItemStack stack) {
        ResourceLocation id = stack.get(AHDataComponents.THEME_ID);
        return id != null ? id : HardlightTheme.DEFAULT_ID;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            ResourceLocation next = AHDataReload.nextTheme(getThemeId(stack));
            stack.set(AHDataComponents.THEME_ID, next);
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.appliedhardlight.theme_selected", next.getPath()), true);
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.4f, 1.5f);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return super.use(level, player, hand);
    }

    /** Runs before the block's own click handling, so a plain right-click dyes any Applied Hardlight block. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        return useOn(ctx);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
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
        return super.useOn(ctx);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.appliedhardlight.theme_card", getThemeId(stack).getPath()));
    }
}

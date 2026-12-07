package dev.oculifelis.appliedhardlight.item;

import dev.oculifelis.appliedhardlight.block.entity.AbstractHardlightGridBE;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

public class OpticLinkerItem extends Item {
    public OpticLinkerItem(Properties props) {
        super(props);
    }

    /** What a plain click with a bound linker did. */
    public enum LinkResult { LINKED, THEME_SYNCED, TOO_FAR, NO_SOURCE, NO_TARGET, SAME_BLOCK }

    /** Beam blocks link to a target; every other pair copies the source colour theme to the target. */
    public static boolean isBeamBlock(BlockEntity be) {
        return be instanceof HardlightEmitterBlockEntity || be instanceof FluixMirrorBlockEntity;
    }

    /** Blocks the linker can bind as a source: anything with a hardlight colour theme. */
    public static boolean isThemedBlock(BlockEntity be) {
        return be instanceof AbstractHardlightGridBE || be instanceof FluixMirrorBlockEntity;
    }

    @Nullable
    public static Identifier themeOf(BlockEntity be) {
        if (be instanceof AbstractHardlightGridBE grid) return grid.getThemeId();
        if (be instanceof FluixMirrorBlockEntity mirror) return mirror.getThemeId();
        return null;
    }

    private static void setTheme(BlockEntity be, Identifier id) {
        if (be instanceof AbstractHardlightGridBE grid) grid.setThemeId(id);
        else if (be instanceof FluixMirrorBlockEntity mirror) mirror.setThemeId(id);
    }

    /** Server-side link from a bound source to a clicked target in the same level. */
    public static LinkResult applyLink(Level level, BlockPos source, BlockPos target) {
        if (source.equals(target)) return LinkResult.SAME_BLOCK;
        BlockEntity srcBe = level.getBlockEntity(source);
        if (!isThemedBlock(srcBe)) return LinkResult.NO_SOURCE;
        BlockEntity targetBe = level.getBlockEntity(target);
        boolean beamLink = isBeamBlock(srcBe) && (targetBe == null || !isThemedBlock(targetBe) || isBeamBlock(targetBe));
        if (beamLink) {
            int maxRange = AHConfig.MAX_BEAM_RANGE.get();
            if (source.distSqr(target) > (double) maxRange * maxRange) return LinkResult.TOO_FAR;
            if (srcBe instanceof HardlightEmitterBlockEntity emitter) emitter.setNextHopPos(target.immutable());
            else if (srcBe instanceof FluixMirrorBlockEntity mirror) mirror.setNextTargetPos(target.immutable());
            return LinkResult.LINKED;
        }
        if (!isThemedBlock(targetBe)) return LinkResult.NO_TARGET;
        setTheme(targetBe, themeOf(srcBe));
        return LinkResult.THEME_SYNCED;
    }

    /** Runs before the block's own click handling, so a Holo-Core or Holo-Pedestal does not take the linker as a shown item. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        BlockEntity be = ctx.getLevel().getBlockEntity(ctx.getClickedPos());
        if (!isThemedBlock(be) && !isBeamBlock(be)) return InteractionResult.PASS;
        return useOn(ctx);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos clicked = ctx.getClickedPos();
        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();
        if (player == null) return InteractionResult.PASS;

        BlockEntity be = level.getBlockEntity(clicked);
        boolean hasBinding = stack.has(AHDataComponents.BOUND_ORIGIN) || stack.has(AHDataComponents.BOUND_POS);

        if (player.isShiftKeyDown()) {
            if (isThemedBlock(be)) {
                stack.remove(AHDataComponents.BOUND_POS);
                stack.set(AHDataComponents.BOUND_ORIGIN, GlobalPos.of(level.dimension(), clicked.immutable()));
                if (!level.isClientSide()) {
                    player.sendOverlayMessage(Component.translatable("message.appliedhardlight.linker_bound",
                            clicked.getX(), clicked.getY(), clicked.getZ()));
                    level.playSound(null, clicked, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.6f, 1.3f);
                }
                return InteractionResult.SUCCESS;
            }
            if (hasBinding) {
                stack.remove(AHDataComponents.BOUND_POS);
                stack.remove(AHDataComponents.BOUND_ORIGIN);
                if (!level.isClientSide()) {
                    player.sendOverlayMessage(Component.translatable("message.appliedhardlight.linker_cleared"));
                }
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }

        GlobalPos origin = stack.get(AHDataComponents.BOUND_ORIGIN);
        if (origin == null) {
            if (!isThemedBlock(be)) return InteractionResult.PASS;
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable("message.appliedhardlight.linker_need_source"));
            }
            return InteractionResult.SUCCESS;
        }

        if (!origin.dimension().equals(level.dimension())) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable("message.appliedhardlight.linker_wrong_dimension"));
            }
            return InteractionResult.FAIL;
        }
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        LinkResult result = applyLink(level, origin.pos(), clicked);
        switch (result) {
            case LINKED -> {
                player.sendOverlayMessage(Component.translatable("message.appliedhardlight.linker_linked"));
                level.playSound(null, clicked, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7f, 1.6f);
                return InteractionResult.SUCCESS;
            }
            case THEME_SYNCED -> {
                player.sendOverlayMessage(Component.translatable("message.appliedhardlight.linker_theme_synced"));
                level.playSound(null, clicked, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7f, 1.2f);
                return InteractionResult.SUCCESS;
            }
            case TOO_FAR -> {
                player.sendOverlayMessage(Component.translatable("message.appliedhardlight.linker_too_far", AHConfig.MAX_BEAM_RANGE.get()));
                return InteractionResult.FAIL;
            }
            case NO_SOURCE -> {
                stack.remove(AHDataComponents.BOUND_ORIGIN);
                player.sendOverlayMessage(Component.translatable("message.appliedhardlight.linker_source_gone"));
                return InteractionResult.FAIL;
            }
            case NO_TARGET -> {
                player.sendOverlayMessage(Component.translatable("message.appliedhardlight.linker_need_themed_target"));
                return InteractionResult.FAIL;
            }
            default -> {
                return InteractionResult.FAIL;
            }
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        GlobalPos bound = stack.get(AHDataComponents.BOUND_ORIGIN);
        if (bound != null) {
            BlockPos pos = bound.pos();
            tooltip.accept(Component.translatable("tooltip.appliedhardlight.bound_dimension", bound.dimension().identifier()));
            tooltip.accept(Component.translatable("tooltip.appliedhardlight.bound_pos", pos.getX(), pos.getY(), pos.getZ()));
        } else {
            tooltip.accept(Component.translatable("tooltip.appliedhardlight.optic_linker"));
        }
    }
}

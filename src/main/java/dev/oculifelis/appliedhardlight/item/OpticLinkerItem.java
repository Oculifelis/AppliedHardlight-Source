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
    public enum LinkResult { LINKED, THEME_SYNCED, TOO_FAR, NO_SOURCE, NO_TARGET, SAME_BLOCK, SOURCE_UNLOADED }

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

    /**
     * What a click from a bound source onto a target would do. The server click and the held preview both
     * use this, so the preview always matches what the click will accept. A blocked beam link is still
     * accepted: the beam lights as soon as the way is clear.
     */
    public enum LinkCheck {
        BEAM_CLEAR(true), BEAM_BLOCKED(true), THEME(true), TOO_FAR(false), NO_TARGET(false), SAME_BLOCK(false), NO_SOURCE(false), SOURCE_UNLOADED(false);

        public final boolean accepted;

        LinkCheck(boolean accepted) { this.accepted = accepted; }
    }

    /** Beam range in blocks; the default when the server config has not reached this side yet. */
    public static int maxBeamRange() {
        return AHConfig.SERVER_SPEC.isLoaded() ? AHConfig.MAX_BEAM_RANGE.get() : AHConfig.MAX_BEAM_RANGE.getDefault();
    }

    /** Centre-to-centre distance in blocks, the same measure the range rule uses. */
    public static double linkDistance(BlockPos source, BlockPos target) {
        return Math.sqrt(source.distSqr(target));
    }

    private static boolean isBeamLink(BlockEntity srcBe, @Nullable BlockEntity targetBe) {
        return isBeamBlock(srcBe) && targetBe != null && isBeamBlock(targetBe);
    }

    public static LinkCheck checkLink(Level level, BlockPos source, BlockPos target) {
        if (source.equals(target)) return LinkCheck.SAME_BLOCK;
        // A bound block in an unloaded chunk is not loaded just to check it.
        if (!level.isLoaded(source)) return LinkCheck.SOURCE_UNLOADED;
        BlockEntity srcBe = level.getBlockEntity(source);
        if (!isThemedBlock(srcBe)) return LinkCheck.NO_SOURCE;
        BlockEntity targetBe = level.getBlockEntity(target);
        if (isBeamLink(srcBe, targetBe)) {
            int maxRange = maxBeamRange();
            if (source.distSqr(target) > (double) maxRange * maxRange) return LinkCheck.TOO_FAR;
            return HardlightEmitterBlockEntity.hasClearLineOfSight(level, source, target)
                    ? LinkCheck.BEAM_CLEAR : LinkCheck.BEAM_BLOCKED;
        }
        return isThemedBlock(targetBe) ? LinkCheck.THEME : LinkCheck.NO_TARGET;
    }

    /** Server-side link from a bound source to a clicked target in the same level. */
    public static LinkResult applyLink(Level level, BlockPos source, BlockPos target) {
        switch (checkLink(level, source, target)) {
            case SAME_BLOCK -> { return LinkResult.SAME_BLOCK; }
            case NO_SOURCE -> { return LinkResult.NO_SOURCE; }
            case SOURCE_UNLOADED -> { return LinkResult.SOURCE_UNLOADED; }
            case TOO_FAR -> { return LinkResult.TOO_FAR; }
            case NO_TARGET -> { return LinkResult.NO_TARGET; }
            case BEAM_CLEAR, BEAM_BLOCKED -> {
                BlockEntity srcBe = level.getBlockEntity(source);
                if (srcBe instanceof HardlightEmitterBlockEntity emitter) emitter.setNextHopPos(target.immutable());
                else if (srcBe instanceof FluixMirrorBlockEntity mirror) mirror.setNextTargetPos(target.immutable());
                return LinkResult.LINKED;
            }
            default -> {
                setTheme(level.getBlockEntity(target), themeOf(level.getBlockEntity(source)));
                return LinkResult.THEME_SYNCED;
            }
        }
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
            case SOURCE_UNLOADED -> {
                // The block may still be there, so the linker stays bound to it.
                player.sendOverlayMessage(Component.translatable("message.appliedhardlight.linker_source_unloaded"));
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

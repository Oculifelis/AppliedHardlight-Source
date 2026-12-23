package dev.oculifelis.appliedhardlight.block;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.WrenchContents;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * Wrench on any Applied Hardlight machine, as AE2's WrenchHook does it: a sneak click picks the machine up into the
 * inventory with its cards; a plain click turns a machine that has a facing clockwise around the clicked face.
 * Wall-mounted Holo Signs and the cable-mounted Flux Conduit Lens only come off, like AE2's cable parts. Runs before
 * the block and item handlers, since vanilla skips the block for a sneaking player holding an item.
 */
public final class Wrenching {
    private Wrenching() {}

    public static void onWrenchUse(PlayerInteractEvent.RightClickBlock event) {
        // Another mod (a land claim) refused the use of the block. AE2's wrench stops there too.
        if (event.getUseBlock() == Event.Result.DENY) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        ItemStack held = event.getItemStack();
        if (!AHTags.isWrench(held)) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || !AppliedHardlightMod.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace())) return;
        Player player = event.getEntity();
        if (player.isSpectator() || !level.mayInteract(player, pos)) return;
        Direction face = event.getHitVec().getDirection();
        if (player.isShiftKeyDown()) {
            // Picking a machine up breaks it, so a player who may not break blocks (adventure mode) cannot.
            if (!player.mayBuild()) return;
            if (level instanceof ServerLevel server) dismantle(server, pos, state, be, player, held);
        } else if (!rotate(level, pos, state, be, face)) {
            return;
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        event.setCanceled(true);
    }

    /** Turns the machine; false when it has no facing a wrench may change (the click then opens its window). */
    private static boolean rotate(Level level, BlockPos pos, BlockState state, BlockEntity be, Direction face) {
        if (be instanceof BridgeProjectorBlockEntity projector) {
            if (level instanceof ServerLevel server) projector.rotateAround(server, face);
            return true;
        }
        Block block = state.getBlock();
        if (block instanceof HoloSignBlock || block instanceof FluxConduitLensBlock) return false;
        BlockState next = null;
        if (state.hasProperty(BlockStateProperties.FACING)) {
            next = state.setValue(BlockStateProperties.FACING, turn(state.getValue(BlockStateProperties.FACING), face));
        } else if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Direction turned = turn(state.getValue(BlockStateProperties.HORIZONTAL_FACING), face);
            if (turned.getAxis() == Direction.Axis.Y) return true;
            next = state.setValue(BlockStateProperties.HORIZONTAL_FACING, turned);
        }
        if (next == null) return false;
        if (!level.isClientSide && next != state && next.canSurvive(level, pos)) {
            level.setBlockAndUpdate(pos, next);
        }
        return true;
    }

    /** AE2's BlockOrientation.rotateClockwiseAround for the front face only. */
    public static Direction turn(Direction facing, Direction clicked) {
        if (facing.getAxis() == clicked.getAxis()) return facing;
        return clicked.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? facing.getClockWise(clicked.getAxis()) : facing.getCounterClockWise(clicked.getAxis());
    }

    private static void dismantle(ServerLevel level, BlockPos pos, BlockState state, BlockEntity be, Player player, ItemStack tool) {
        List<ItemStack> drops = new ArrayList<>(Block.getDrops(state, level, pos, be, player, tool));
        // Cards and other contents go to the player with the block, as AE2's wrench does.
        if (be instanceof WrenchContents contents) drops.addAll(contents.takeWrenchContents());
        level.removeBlock(pos, false);
        for (ItemStack drop : drops) player.getInventory().placeItemBackInInventory(drop);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.7f, 1.0f);
    }
}

package dev.oculifelis.appliedhardlight.block;

import com.mojang.serialization.MapCodec;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

public class HoloPedestalBlock extends BaseEntityBlock {
    public static final MapCodec<HoloPedestalBlock> CODEC = simpleCodec(HoloPedestalBlock::new);
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 11, 14);

    public HoloPedestalBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HoloPedestalBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, AHBlockEntities.HOLO_PEDESTAL.get(), HoloPedestalBlockEntity::serverTick);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof HoloPedestalBlockEntity be) {
            if (be.handleRightClick(player, stack, player.isShiftKeyDown())) {
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof HoloPedestalBlockEntity be) {
            if (be.handleRightClick(player, ItemStack.EMPTY, player.isShiftKeyDown())) {
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof HoloPedestalBlockEntity be) {
            be.handleLeftClick(player);
        }
        super.attack(state, level, pos, player);
    }

    /**
     * Vanilla skips the block when a sneaking player holds an item, so the bucket would be poured instead.
     * A sneak click with a filled bucket on an empty pedestal shows the bucket item itself.
     */
    public static void onSneakBucketUse(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        if (player.isShiftKeyDown()
                && held.getItem() instanceof BucketItem bucket && bucket.content != Fluids.EMPTY
                && event.getLevel().getBlockEntity(event.getPos()) instanceof HoloPedestalBlockEntity be
                && be.getConfiguredKey() == null) {
            if (!event.getLevel().isClientSide) {
                be.handleRightClick(player, held, true);
            }
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
        }
    }
}

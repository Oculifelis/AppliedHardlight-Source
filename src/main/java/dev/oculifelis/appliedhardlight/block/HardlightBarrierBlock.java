package dev.oculifelis.appliedhardlight.block;

import com.mojang.serialization.MapCodec;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightBarrierBlockEntity;
import dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

/**
 * ME Hardlight Barrier. Placed like a piston; it projects toward its front. Right-click opens the Capacity Card
 * slots, sneak-right-click with an empty hand switches between flat wall and room seal, a wrench turns it and a
 * sneaking wrench picks it up.
 */
public class HardlightBarrierBlock extends BaseEntityBlock {
    public static final MapCodec<HardlightBarrierBlock> CODEC = simpleCodec(HardlightBarrierBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final EnumProperty<BridgeProjectorBlockEntity.Status> STATUS = BridgeProjectorBlock.STATUS;

    public HardlightBarrierBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(STATUS, BridgeProjectorBlockEntity.Status.UNPOWERED));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STATUS);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getNearestLookingDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof Player player && level.getBlockEntity(pos) instanceof HardlightBarrierBlockEntity be) {
            be.setPlacedBy(player);
        }
    }

    private static final Direction[] WRENCH_ORDER = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN};

    /** Wrench: a click turns the barrier to its next facing, a sneak click picks it up with its cards. */
    public static void onWrenchUse(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!AHTags.isWrench(held)) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof HardlightBarrierBlock)
                || !(level.getBlockEntity(pos) instanceof HardlightBarrierBlockEntity be)) return;
        Player player = event.getEntity();
        if (level instanceof ServerLevel server) {
            if (player.isShiftKeyDown()) {
                List<ItemStack> drops = Block.getDrops(state, server, pos, be, player, held);
                server.removeBlock(pos, false);
                for (ItemStack drop : drops) {
                    if (!player.getInventory().add(drop)) Block.popResource(server, pos, drop);
                }
                SoundType sound = state.getSoundType(server, pos, player);
                server.playSound(null, pos, sound.getBreakSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0f) / 2.0f, sound.getPitch() * 0.8f);
            } else {
                Direction current = state.getValue(FACING);
                Direction next = Direction.NORTH;
                for (int i = 0; i < WRENCH_ORDER.length; i++) {
                    if (WRENCH_ORDER[i] == current) next = WRENCH_ORDER[(i + 1) % WRENCH_ORDER.length];
                }
                be.clearCells(server);
                server.setBlock(pos, state.setValue(FACING, next), Block.UPDATE_ALL);
            }
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        event.setCanceled(true);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean movedByPiston) {
        if (!state.is(replacement.getBlock()) && level.getBlockEntity(pos) instanceof HardlightBarrierBlockEntity be) {
            if (level instanceof ServerLevel server) be.clearCells(server);
            be.dropCapacityCards(level, pos);
        }
        super.onRemove(state, level, pos, replacement, movedByPiston);
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HardlightBarrierBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, AHBlockEntities.HARDLIGHT_BARRIER.get(), HardlightBarrierBlockEntity::serverTick);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return stack.isEmpty() ? super.useItemOn(stack, state, level, pos, player, hand, hit) : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof HardlightBarrierBlockEntity be) {
            if (player.isShiftKeyDown()) {
                if (!level.isClientSide) be.toggleMode(player);
            } else {
                HardlightUpgradeMenu.open(player, be);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }
}

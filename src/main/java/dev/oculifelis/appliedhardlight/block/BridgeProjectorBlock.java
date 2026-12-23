package dev.oculifelis.appliedhardlight.block;

import com.mojang.serialization.MapCodec;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.menu.BridgeProjectorMenu;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import dev.oculifelis.appliedhardlight.registry.AHTags;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.SoundType;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

public class BridgeProjectorBlock extends BaseEntityBlock {
    public static final MapCodec<BridgeProjectorBlock> CODEC = simpleCodec(BridgeProjectorBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final EnumProperty<BridgeProjectorBlockEntity.Status> STATUS =
            EnumProperty.create("status", BridgeProjectorBlockEntity.Status.class);

    public BridgeProjectorBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(STATUS, BridgeProjectorBlockEntity.Status.UNPOWERED));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STATUS);
    }

    /**
     * Faces the player like a piston: looking down at a floor makes it project up, looking up at a ceiling makes it
     * project down, otherwise it projects along the nearest horizontal direction back toward the player.
     */
    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getNearestLookingDirection().getOpposite());
    }

    /** A vertical bridge spreads its width across the placer's view, so the wall faces them. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer != null && level.getBlockEntity(pos) instanceof BridgeProjectorBlockEntity be) {
            be.setWallAxis(placer.getDirection().getClockWise().getAxis());
            if (placer instanceof Player player) be.setPlacedBy(player);
        }
    }

    /** Wrench order: the four sides, then up, then down. */
    private static final Direction[] WRENCH_ORDER = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN};

    public static Direction nextFacing(Direction current) {
        for (int i = 0; i < WRENCH_ORDER.length; i++) {
            if (WRENCH_ORDER[i] == current) return WRENCH_ORDER[(i + 1) % WRENCH_ORDER.length];
        }
        return Direction.NORTH;
    }

    /**
     * The width direction of a bridge. A level bridge widens to the projector's right; an up or down bridge widens
     * along its wall axis (X or Z), which is set at placement or kept from the last level facing when wrenched.
     */
    public static Direction sideDir(Direction facing, Direction.Axis wallAxis) {
        if (facing.getAxis() != Direction.Axis.Y) return facing.getClockWise();
        return wallAxis == Direction.Axis.Z ? Direction.SOUTH : Direction.EAST;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean movedByPiston) {
        if (!state.is(replacement.getBlock()) && level.getBlockEntity(pos) instanceof BridgeProjectorBlockEntity projector) {
            projector.clearProjectedTiles();
            projector.dropCapacityCards(level, pos);
        }
        super.onRemove(state, level, pos, replacement, movedByPiston);
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BridgeProjectorBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, AHBlockEntities.BRIDGE_PROJECTOR.get(), BridgeProjectorBlockEntity::serverTick);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // As on AE2 machines, a right-click opens the window whatever is in hand (sneak to place blocks against it).
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Right-click opens the projector's window: Capacity Cards, mode and redstone mode. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof BridgeProjectorBlockEntity be) {
            BridgeProjectorMenu.open(player, be);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    /** Structures and other placed-by-template copies turn the block with them. */
    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}

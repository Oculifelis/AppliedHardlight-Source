package dev.oculifelis.appliedhardlight.block;

import com.mojang.serialization.MapCodec;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Holo Sign: a thin screen panel on a wall. FACING is the way its screen looks. UP, DOWN, LEFT and RIGHT (seen from
 * the front) record a neighbouring panel on the same wall, so joined panels drop their bezel between them.
 * The four corner flags mark an inside corner: both neighbours on that corner's sides are panels but the diagonal one
 * is not, so a one pixel bezel piece closes the gap where the two bezels around the corner meet.
 * Left-clicks on the screen face go through {@link HoloSignClicks}.
 */
public class HoloSignBlock extends BaseEntityBlock {
    public static final MapCodec<HoloSignBlock> CODEC = simpleCodec(HoloSignBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    public static final BooleanProperty CORNER_UL = BooleanProperty.create("corner_ul");
    public static final BooleanProperty CORNER_UR = BooleanProperty.create("corner_ur");
    public static final BooleanProperty CORNER_DL = BooleanProperty.create("corner_dl");
    public static final BooleanProperty CORNER_DR = BooleanProperty.create("corner_dr");
    private static final Map<Direction, VoxelShape> SHAPES = Map.of(
            Direction.NORTH, Block.box(0, 0, 14, 16, 16, 16),
            Direction.SOUTH, Block.box(0, 0, 0, 16, 16, 2),
            Direction.WEST, Block.box(14, 0, 0, 16, 16, 16),
            Direction.EAST, Block.box(0, 0, 0, 2, 16, 16));

    public HoloSignBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(UP, false).setValue(DOWN, false).setValue(LEFT, false).setValue(RIGHT, false)
                .setValue(CORNER_UL, false).setValue(CORNER_UR, false).setValue(CORNER_DL, false).setValue(CORNER_DR, false));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, UP, DOWN, LEFT, RIGHT, CORNER_UL, CORNER_UR, CORNER_DL, CORNER_DR);
    }

    /** Right as seen by someone reading the screen. */
    public static Direction right(Direction facing) {
        return facing.getCounterClockWise();
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        Direction facing = face.getAxis().isHorizontal() ? face : ctx.getHorizontalDirection().getOpposite();
        return connect(defaultBlockState().setValue(FACING, facing), ctx.getLevel(), ctx.getClickedPos());
    }

    /** Sets the four side flags and the four inside corner flags from the panels around {@code pos}. */
    public BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
        Direction f = state.getValue(FACING);
        Direction r = right(f), l = r.getOpposite();
        boolean up = joins(level.getBlockState(pos.above()), f);
        boolean down = joins(level.getBlockState(pos.below()), f);
        boolean left = joins(level.getBlockState(pos.relative(l)), f);
        boolean right = joins(level.getBlockState(pos.relative(r)), f);
        return state.setValue(UP, up).setValue(DOWN, down).setValue(LEFT, left).setValue(RIGHT, right)
                .setValue(CORNER_UL, up && left && !joins(level.getBlockState(pos.above().relative(l)), f))
                .setValue(CORNER_UR, up && right && !joins(level.getBlockState(pos.above().relative(r)), f))
                .setValue(CORNER_DL, down && left && !joins(level.getBlockState(pos.below().relative(l)), f))
                .setValue(CORNER_DR, down && right && !joins(level.getBlockState(pos.below().relative(r)), f));
    }

    private boolean joins(BlockState other, Direction facing) {
        return other.is(this) && other.getValue(FACING) == facing;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction dir, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        // A side neighbour changing can also mean its diagonal neighbour changed (that changes the side panel's own
        // flags), so every flag is read again from the level.
        Direction f = state.getValue(FACING);
        if (dir.getAxis() == f.getAxis()) return state;
        return connect(state, level, pos);
    }

    /** Placed by a command, a structure or other code instead of by hand: the joins are worked out here too. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        BlockState joined = connect(state, level, pos);
        if (joined != state) level.setBlock(pos, joined, Block.UPDATE_CLIENTS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HoloSignBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, AHBlockEntities.HOLO_SIGN.get(), HoloSignBlockEntity::serverTick);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof HoloSignBlockEntity be && be.onUseItemOn(stack, player)) {
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof HoloSignBlockEntity be && be.onUseWithoutItem(player)) {
            return InteractionResult.SUCCESS;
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

    /** The placer owns the machine on the network, as with AE2's own. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable net.minecraft.world.entity.LivingEntity placer,
                            net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof net.minecraft.world.entity.player.Player player
                && level.getBlockEntity(pos) instanceof dev.oculifelis.appliedhardlight.block.entity.AbstractHardlightGridBE be) {
            be.setPlacedBy(player);
        }
    }
}

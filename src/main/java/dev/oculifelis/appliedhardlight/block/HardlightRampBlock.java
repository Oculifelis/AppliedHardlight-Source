package dev.oculifelis.appliedhardlight.block;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One cell of a hardlight ramp: a ribbon that rises half a block across the cell, one pixel up every two pixels out,
 * so players and mobs walk up it without jumping. A ramp climbs one block every two cells. FACING is the uphill
 * direction; HALF says whether the ribbon runs through the lower or the upper half of the cell. LEFT and RIGHT
 * (seen walking uphill) say whether another ramp cell sits beside it, so wide ramps draw their edge rail only outside.
 */
public class HardlightRampBlock extends HalfTransparentBlock {
    public enum Half implements StringRepresentable {
        LOWER, UPPER;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Half> HALF = EnumProperty.create("half", Half.class);
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");

    /** Ribbon steps per cell; each step is one pixel high and two pixels long. */
    public static final int STEPS = 8;
    private static final VoxelShape[][] SHAPES = new VoxelShape[4][2];

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (Half h : Half.values()) {
                SHAPES[d.get2DDataValue()][h.ordinal()] = buildShape(d, h);
            }
        }
    }

    public HardlightRampBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, Half.LOWER)
                .setValue(LEFT, false).setValue(RIGHT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF, LEFT, RIGHT);
    }

    /** Top of step {@code i} (0..7) in pixels above the cell floor. */
    public static int stepTop(Half half, int i) {
        return (half == Half.UPPER ? 8 : 0) + i + 1;
    }

    /** Steps run from the downhill edge to the uphill edge; each is a two-pixel-thick slab of the ribbon. */
    private static VoxelShape buildShape(Direction uphill, Half half) {
        VoxelShape shape = Shapes.empty();
        for (int i = 0; i < STEPS; i++) {
            int top = stepTop(half, i);
            int bottom = Math.max(0, top - 2);
            // In the north-facing frame the ribbon climbs toward -z: step 0 sits at z 14..16.
            double z0 = 16 - 2 * (i + 1), z1 = 16 - 2 * i;
            double[] box = rotate(uphill, 0, z0, 16, z1);
            shape = Shapes.or(shape, Block.box(box[0], bottom, box[1], box[2], top, box[3]));
        }
        return shape.optimize();
    }

    /** Rotates a north-frame x/z rectangle (pixels) to face {@code dir}. */
    private static double[] rotate(Direction dir, double x0, double z0, double x1, double z1) {
        return switch (dir) {
            case SOUTH -> new double[]{16 - x1, 16 - z1, 16 - x0, 16 - z0};
            case WEST -> new double[]{z0, 16 - x1, z1, 16 - x0};
            case EAST -> new double[]{16 - z1, x0, 16 - z0, x1};
            default -> new double[]{x0, z0, x1, z1};
        };
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(FACING).get2DDataValue()][state.getValue(HALF).ordinal()];
    }

    /** The state for a cell at {@code pos}, joined to ramp cells beside it that climb the same way. */
    public BlockState connectedState(BlockGetter level, BlockPos pos, Direction uphill, Half half) {
        BlockState left = level.getBlockState(pos.relative(uphill.getCounterClockWise()));
        BlockState right = level.getBlockState(pos.relative(uphill.getClockWise()));
        return defaultBlockState().setValue(FACING, uphill).setValue(HALF, half)
                .setValue(LEFT, joins(left, uphill, half)).setValue(RIGHT, joins(right, uphill, half));
    }

    private boolean joins(BlockState other, Direction uphill, Half half) {
        return other.is(this) && other.getValue(FACING) == uphill && other.getValue(HALF) == half;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction dir, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        Direction uphill = state.getValue(FACING);
        Half half = state.getValue(HALF);
        if (dir == uphill.getCounterClockWise()) return state.setValue(LEFT, joins(neighborState, uphill, half));
        if (dir == uphill.getClockWise()) return state.setValue(RIGHT, joins(neighborState, uphill, half));
        return super.updateShape(state, level, ticks, pos, dir, neighborPos, neighborState, random);
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentState, Direction side) {
        return adjacentState.is(this) || super.skipRendering(state, adjacentState, side);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return true;
    }
}

package dev.oculifelis.appliedhardlight.block;

import appeng.api.networking.IInWorldGridNodeHost;
import com.mojang.serialization.MapCodec;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class FluxConduitLensBlock extends BaseEntityBlock {
    public static final MapCodec<FluxConduitLensBlock> CODEC = simpleCodec(FluxConduitLensBlock::new);
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;

    // Collar ring (walls 4..12, 4 px tall) plus the crystal spindle (8 px long), one shape per axis.
    private static final VoxelShape SHAPE_Y = Shapes.or(
            Block.box(4, 6, 4, 12, 10, 12), Block.box(6.5, 4, 6.5, 9.5, 12, 9.5));
    private static final VoxelShape SHAPE_Z = Shapes.or(
            Block.box(4, 4, 6, 12, 12, 10), Block.box(6.5, 6.5, 4, 9.5, 9.5, 12));
    private static final VoxelShape SHAPE_X = Shapes.or(
            Block.box(6, 4, 4, 10, 12, 12), Block.box(4, 6.5, 6.5, 12, 9.5, 9.5));

    public FluxConduitLensBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.Y));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        // Follow an attached cable run: an axis with grid hosts on both sides wins, then one side, then the clicked face.
        Direction.Axis best = null;
        int bestScore = 0;
        for (Direction.Axis axis : Direction.Axis.values()) {
            int score = 0;
            for (Direction.AxisDirection ad : Direction.AxisDirection.values()) {
                Direction d = Direction.fromAxisAndDirection(axis, ad);
                if (level.getBlockEntity(pos.relative(d)) instanceof IInWorldGridNodeHost) score++;
            }
            if (score > bestScore) {
                bestScore = score;
                best = axis;
            }
        }
        if (best == null) best = ctx.getClickedFace().getAxis();
        return defaultBlockState().setValue(AXIS, best);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return RotatedPillarBlock.rotatePillar(state, rotation);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(AXIS)) {
            case X -> SHAPE_X;
            case Z -> SHAPE_Z;
            default -> SHAPE_Y;
        };
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluxConduitLensBlockEntity(pos, state);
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

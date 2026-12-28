package dev.oculifelis.appliedhardlight.block;

import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One cell of a Bridge Projector's barrier or room seal: a flat hex pane across the cell, AXIS being the pane's
 * normal. It stops mobs, arrows and every other entity; players the projector's ME network lets through (anyone who
 * owns a part of that network) pass it. The answer comes from the projector that owns the cell, on both sides.
 */
public class HardlightBarrierBlock extends HalfTransparentBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
    private static final VoxelShape PANE_X = Block.box(6, 0, 0, 10, 16, 16);
    private static final VoxelShape PANE_Y = Block.box(0, 6, 0, 16, 10, 16);
    private static final VoxelShape PANE_Z = Block.box(0, 0, 6, 16, 16, 10);

    public HardlightBarrierBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.Z).setValue(HardlightTileBlock.PAINTED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, HardlightTileBlock.PAINTED);
    }

    public static VoxelShape pane(Direction.Axis axis) {
        return switch (axis) {
            case X -> PANE_X;
            case Y -> PANE_Y;
            case Z -> PANE_Z;
        };
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return pane(state.getValue(AXIS));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (ctx instanceof EntityCollisionContext ec) {
            Entity entity = ec.getEntity();
            if (entity != null && BridgeProjectorBlockEntity.lets(pos, entity)) return Shapes.empty();
        }
        return pane(state.getValue(AXIS));
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentState, Direction side) {
        return (adjacentState.is(this) && adjacentState.getValue(AXIS) == state.getValue(AXIS) && side.getAxis() != state.getValue(AXIS))
                || super.skipRendering(state, adjacentState, side);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}

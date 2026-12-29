package dev.oculifelis.appliedhardlight.client;

import appeng.api.util.AECableType;
import appeng.api.util.AEColor;
import appeng.client.render.cablebus.CableBusRenderState;
import appeng.client.render.cablebus.CableCoreType;
import appeng.core.definitions.AEBlocks;
import dev.oculifelis.appliedhardlight.block.FluxConduitLensBlock;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelDataManager;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Flux Conduit Lens shows the kind and color of each cable that joins it. The piece is AE2's own cable drawing: its
 * cable model is asked for a straight cable, and the part inside the lens block is cut off. A machine next to the lens
 * keeps the plain glass piece of the block model.
 */
public final class LensCables extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<List<Arm>> ARMS = new ModelProperty<>();
    private static final int VERTEX = 8, U = 4, V = 5;
    private static final float NEAR = 1.0e-3f;

    private final BakedModel cables;
    private final BlockState cableBus;
    private final Map<Arm, List<BakedQuad>> drawn;

    private LensCables(BakedModel lens, BakedModel cables, BlockState cableBus, Map<Arm, List<BakedQuad>> drawn) {
        super(lens);
        this.cables = cables;
        this.cableBus = cableBus;
        this.drawn = drawn;
    }

    public static void onModels(ModelEvent.ModifyBakingResult event) {
        BlockState cableBus = AEBlocks.CABLE_BUS.block().defaultBlockState();
        BakedModel cables = event.getModels().get(BlockModelShaper.stateToModelLocation(cableBus));
        if (cables == null) return;
        Map<Arm, List<BakedQuad>> drawn = new ConcurrentHashMap<>();
        for (BlockState state : AHBlocks.FLUX_CONDUIT_LENS.get().getStateDefinition().getPossibleStates()) {
            event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                    (id, lens) -> new LensCables(lens, cables, cableBus, drawn));
        }
    }

    /** One piece of cable, as AE2 draws it on the block next to the lens. */
    private record Arm(Direction side, AECableType type, AEColor color, int channels, boolean end) {
        /** The cable that joins the lens on this side, or null for a machine. */
        static Arm of(@Nullable CableBusRenderState cable, Direction side, BlockState lens) {
            if (cable == null || cable.getCableType() == AECableType.NONE) return null;
            AECableType type = cable.getConnectionTypes().get(side.getOpposite());
            if (type == null || type == AECableType.NONE) return null;
            int channels = type.isSmart() ? cable.getChannelsOnSide().getOrDefault(side.getOpposite(), 0) : 0;
            return new Arm(side, type, cable.getCableColor(), channels, side.getAxis() == lens.getValue(FluxConduitLensBlock.AXIS));
        }

        /** A straight cable through the whole block: AE2 draws it in one piece, without a middle part. */
        CableBusRenderState straight() {
            CableBusRenderState state = new CableBusRenderState();
            state.setCableType(type);
            state.setCoreType(CableCoreType.fromCableType(type));
            state.setCableColor(color);
            for (Direction d : new Direction[] {side, side.getOpposite()}) {
                state.getConnectionTypes().put(d, type);
                state.getChannelsOnSide().put(d, channels);
            }
            return state;
        }

        /** Where the piece starts, measured from the far side of the block: on the collar or at its edge. */
        float start() { return (end ? 10 : 12) / 16.0f; }

        /** How far a point is from the far side of the block. */
        float along(float x, float y, float z) {
            float at = (float) side.getAxis().choose(x, y, z);
            return side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? at : 1 - at;
        }

        float cut() { return side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? start() : 1 - start(); }
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData lens = super.getModelData(level, pos, state, data);
        List<Arm> arms = new ArrayList<>();
        for (Direction side : Direction.values()) {
            if (!state.getValue(FluxConduitLensBlock.CONNECTED.get(side))) continue;
            Arm arm = Arm.of(cableAt(level, pos.relative(side)), side, state);
            if (arm != null && !quads(arm).isEmpty()) arms.add(arm);
        }
        return arms.isEmpty() ? lens : lens.derive().with(ARMS, List.copyOf(arms)).build();
    }

    @Nullable
    private static CableBusRenderState cableAt(BlockAndTintGetter level, BlockPos pos) {
        ModelDataManager manager = level.getModelDataManager();
        ModelData data = manager == null ? null : manager.getAt(pos);
        if (data == null) {
            BlockEntity be = level.getBlockEntity(pos);
            data = be == null ? null : be.getModelData();
        }
        return data == null ? null : data.get(CableBusRenderState.PROPERTY);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        ChunkRenderTypeSet types = super.getRenderTypes(state, rand, data);
        return data.has(ARMS) ? ChunkRenderTypeSet.union(types, ChunkRenderTypeSet.of(RenderType.cutout())) : types;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data,
                                    @Nullable RenderType renderType) {
        List<Arm> arms = state == null ? null : data.get(ARMS);
        if (arms == null) return super.getQuads(state, side, rand, data, renderType);
        // The matching piece takes the place of the glass one
        BlockState rest = state;
        for (Arm arm : arms) rest = rest.setValue(FluxConduitLensBlock.CONNECTED.get(arm.side()), false);
        List<BakedQuad> all = super.getQuads(rest, side, rand, data, renderType);
        if (side != null || renderType != null && renderType != RenderType.cutout()) return all;
        all = new ArrayList<>(all);
        for (Arm arm : arms) all.addAll(quads(arm));
        return all;
    }

    private List<BakedQuad> quads(Arm arm) {
        return drawn.computeIfAbsent(arm, a -> {
            ModelData cable = ModelData.builder().with(CableBusRenderState.PROPERTY, a.straight()).build();
            List<BakedQuad> out = new ArrayList<>();
            for (BakedQuad quad : cables.getQuads(cableBus, null, RandomSource.create(0), cable, RenderType.cutout())) {
                if (quad.getDirection() != a.side()) out.add(cut(quad, a));
            }
            return List.copyOf(out);
        });
    }

    /** Moves the corners inside the lens out to the start of the piece, and the texture with them. */
    private static BakedQuad cut(BakedQuad quad, Arm arm) {
        int[] from = quad.getVertices(), to = from.clone();
        int axis = arm.side().getAxis().ordinal();
        for (int i = 0; i < 4; i++) {
            float at = along(from, i, arm);
            if (at >= arm.start()) continue;
            to[i * VERTEX + axis] = Float.floatToRawIntBits(arm.cut());
            for (int j = 0; j < 4; j++) {
                float other = along(from, j, arm);
                if (other <= at + NEAR || !sameEdge(from, i, j, axis)) continue;
                float share = (arm.start() - at) / (other - at);
                for (int t : new int[] {U, V}) {
                    float a = value(from, i, t), b = value(from, j, t);
                    to[i * VERTEX + t] = Float.floatToRawIntBits(a + (b - a) * share);
                }
                break;
            }
        }
        return new BakedQuad(to, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    private static float value(int[] v, int corner, int at) { return Float.intBitsToFloat(v[corner * VERTEX + at]); }

    private static float along(int[] v, int corner, Arm arm) {
        return arm.along(value(v, corner, 0), value(v, corner, 1), value(v, corner, 2));
    }

    private static boolean sameEdge(int[] v, int i, int j, int axis) {
        for (int k = 0; k < 3; k++) if (k != axis && Math.abs(value(v, i, k) - value(v, j, k)) > NEAR) return false;
        return true;
    }
}

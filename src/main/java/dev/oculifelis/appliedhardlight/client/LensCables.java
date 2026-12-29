package dev.oculifelis.appliedhardlight.client;

import appeng.api.util.AECableType;
import appeng.api.util.AEColor;
import appeng.block.networking.CableBusRenderState;
import appeng.block.networking.CableCoreType;
import appeng.core.definitions.AEBlocks;
import dev.oculifelis.appliedhardlight.block.FluxConduitLensBlock;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Flux Conduit Lens shows the kind and color of each cable that joins it. The piece is AE2's own cable drawing: its
 * cable model is asked for a straight cable, and the part inside the lens block is cut off. A machine next to the lens
 * keeps the plain glass piece of the block model.
 */
public final class LensCables extends DelegateBlockStateModel {
    private static final float NEAR = 1.0e-3f;

    /** The lens models of the block states and AE2's cable model, shared by all states of the lens. */
    private record Models(Map<BlockState, BlockStateModel> lens, BlockStateModel cables, BlockState cableBus,
                          Map<Arm, List<BlockStateModelPart>> drawn) {}

    private final Models models;

    private LensCables(BlockStateModel lens, Models models) {
        super(lens);
        this.models = models;
    }

    public static void onModels(ModelEvent.ModifyBakingResult event) {
        Map<BlockState, BlockStateModel> all = event.getBakingResult().blockStateModels();
        BlockState cableBus = AEBlocks.CABLE_BUS.block().defaultBlockState();
        BlockStateModel cables = all.get(cableBus);
        if (cables == null) return;
        Models models = new Models(new HashMap<>(), cables, cableBus, new ConcurrentHashMap<>());
        for (BlockState state : AHBlocks.FLUX_CONDUIT_LENS.get().getStateDefinition().getPossibleStates()) {
            BlockStateModel lens = all.get(state);
            if (lens == null) return;
            models.lens().put(state, lens);
        }
        models.lens().forEach((state, lens) -> all.put(state, new LensCables(lens, models)));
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
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
        BlockState rest = state;
        List<BlockStateModelPart> cables = new ArrayList<>();
        for (Direction side : Direction.values()) {
            if (!state.hasProperty(FluxConduitLensBlock.CONNECTED.get(side)) || !state.getValue(FluxConduitLensBlock.CONNECTED.get(side))) continue;
            List<BlockStateModelPart> piece = piece(level, pos, side, state);
            if (piece.isEmpty()) continue;
            // The matching piece takes the place of the glass one
            rest = rest.setValue(FluxConduitLensBlock.CONNECTED.get(side), false);
            cables.addAll(piece);
        }
        models.lens().getOrDefault(rest, delegate).collectParts(level, pos, rest, random, parts);
        parts.addAll(cables);
    }

    @Override
    @BakedQuad.MaterialFlags
    public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        int flags = super.materialFlags(level, pos, state);
        for (Direction side : Direction.values()) {
            if (!state.hasProperty(FluxConduitLensBlock.CONNECTED.get(side)) || !state.getValue(FluxConduitLensBlock.CONNECTED.get(side))) continue;
            for (BlockStateModelPart part : piece(level, pos, side, state)) flags |= part.materialFlags();
        }
        return flags;
    }

    private List<BlockStateModelPart> piece(BlockAndTintGetter level, BlockPos pos, Direction side, BlockState state) {
        Arm arm = Arm.of(level.getModelData(pos.relative(side)).get(CableBusRenderState.PROPERTY), side, state);
        return arm == null ? List.of() : models.drawn().computeIfAbsent(arm, this::draw);
    }

    private List<BlockStateModelPart> draw(Arm arm) {
        List<BlockStateModelPart> cable = new ArrayList<>(), out = new ArrayList<>();
        models.cables().collectParts(new OneCable(ModelData.builder().with(CableBusRenderState.PROPERTY, arm.straight()).build()),
                BlockPos.ZERO, models.cableBus(), RandomSource.create(0), cable);
        for (BlockStateModelPart part : cable) {
            QuadCollection.Builder quads = new QuadCollection.Builder();
            for (BakedQuad quad : part.getQuads(null)) if (quad.direction() != arm.side()) quads.addUnculledFace(cut(quad, arm));
            QuadCollection built = quads.build();
            if (!built.getAll().isEmpty()) out.add(new SimpleModelWrapper(built, part.useAmbientOcclusion(), part.particleMaterial()));
        }
        return List.copyOf(out);
    }

    /** Moves the corners inside the lens out to the start of the piece, and the texture with them. */
    private static BakedQuad cut(BakedQuad quad, Arm arm) {
        Vector3fc[] at = new Vector3fc[4];
        long[] uv = new long[4];
        for (int i = 0; i < 4; i++) {
            Vector3fc p = quad.position(i);
            at[i] = p;
            uv[i] = quad.packedUV(i);
            float along = arm.along(p.x(), p.y(), p.z());
            if (along >= arm.start()) continue;
            Vector3f moved = new Vector3f(p);
            moved.setComponent(arm.side().getAxis().ordinal(), arm.cut());
            at[i] = moved;
            for (int j = 0; j < 4; j++) {
                Vector3fc q = quad.position(j);
                float other = arm.along(q.x(), q.y(), q.z());
                if (other <= along + NEAR || !sameEdge(p, q, arm.side().getAxis())) continue;
                float share = (arm.start() - along) / (other - along);
                float u0 = UVPair.unpackU(uv[i]), v0 = UVPair.unpackV(uv[i]);
                float u1 = UVPair.unpackU(quad.packedUV(j)), v1 = UVPair.unpackV(quad.packedUV(j));
                uv[i] = UVPair.pack(u0 + (u1 - u0) * share, v0 + (v1 - v0) * share);
                break;
            }
        }
        return new BakedQuad(at[0], at[1], at[2], at[3], uv[0], uv[1], uv[2], uv[3], quad.direction(), quad.materialInfo(),
                quad.bakedNormals(), quad.bakedColors());
    }

    private static boolean sameEdge(Vector3fc p, Vector3fc q, Direction.Axis axis) {
        return (axis == Direction.Axis.X || Math.abs(p.x() - q.x()) < NEAR) && (axis == Direction.Axis.Y || Math.abs(p.y() - q.y()) < NEAR)
                && (axis == Direction.Axis.Z || Math.abs(p.z() - q.z()) < NEAR);
    }

    /** An empty level that holds nothing but the data of one cable, because AE2's model reads it from the level. */
    private record OneCable(ModelData data) implements BlockAndTintGetter {
        @Override public ModelData getModelData(BlockPos pos) { return data; }
        @Override public CardinalLighting cardinalLighting() { return EMPTY.cardinalLighting(); }
        @Override public int getBlockTint(BlockPos pos, ColorResolver color) { return EMPTY.getBlockTint(pos, color); }
        @Override public LevelLightEngine getLightEngine() { return EMPTY.getLightEngine(); }
        @Override @Nullable public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return EMPTY.getBlockState(pos); }
        @Override public FluidState getFluidState(BlockPos pos) { return EMPTY.getFluidState(pos); }
        @Override public int getHeight() { return EMPTY.getHeight(); }
        @Override public int getMinY() { return EMPTY.getMinY(); }
    }
}

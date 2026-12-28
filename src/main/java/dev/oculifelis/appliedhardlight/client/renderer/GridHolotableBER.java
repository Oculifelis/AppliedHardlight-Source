package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class GridHolotableBER implements BlockEntityRenderer<GridHolotableBlockEntity, GridHolotableBER.State> {
    private static final int TIER_OK = 0x3CDCFF;
    private static final int TIER_BUSY = 0xFFC233;
    private static final int TIER_FULL = 0xFF3857;

    private final Font font;

    public static final class State extends BlockEntityRenderState {
        int[] packed = new int[0];
        int[] edges = new int[0];
        HardlightTheme theme = HardlightTheme.DEFAULT;
        float time;
        float zoom = 1.0f;
        int totalChannels;
        boolean moreNodes;
    }

    public GridHolotableBER(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.font();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(GridHolotableBlockEntity be, State s, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, breakProgress);
        s.packed = be.getPackedNodes().clone();
        s.edges = be.getPackedEdges().clone();
        s.theme = be.getTheme();
        s.time = be.getLevel() != null ? (be.getLevel().getGameTime() % 24000L) + partialTick : 0f;
        s.zoom = be.getZoomMultiplier();
        s.totalChannels = be.getTotalGridChannels();
        s.moreNodes = be.hasMoreNodes();
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        HardlightTheme theme = s.theme;
        double time = s.time;
        double sweepR = 0.12 + ((time * 0.015) % 0.34);
        int glow = theme.glowColor();
        int core = HardlightVfx.whiten(theme.coreColor(), 0.3f);
        int[] packed = s.packed;
        int[] edges = s.edges;
        if (packed.length < 4) {
            HardlightGlow.submit(collector, 0, pose, (p, vc) -> {
                HardlightVfx.projectionCone(p, vc, 0.5, 0.62, 1.05, 0.5, 0.36, 0.46, glow, 0.2f, time);
                if (DisplayFx.rings()) {
                    DisplayFx.ring(p, vc, 0.5, 0.66, 0.5, 0.44, 24, 0.2f, 1.0f, time * 0.01, glow, 0.85f);
                    DisplayFx.ring(p, vc, 0.5, 0.68, 0.5, sweepR, 1, 0.0f, 1.0f, 0.0, core, 0.75f);
                }
            });
            return;
        }

        double scale = HoloBounds.MAP_SCALE * s.zoom;
        int nodeCount = packed.length / 4;

        HardlightGlow.submit(collector, 0, pose, (p, vc) -> {
            // Floor radar rings
            if (DisplayFx.rings()) {
                DisplayFx.ring(p, vc, 0.5, 0.66, 0.5, 0.44, 24, 0.2f, 1.0f, time * 0.01, glow, 0.8f);
                DisplayFx.ring(p, vc, 0.5, 0.67, 0.5, sweepR, 1, 0.0f, 1.0f, 0.0, core, 0.7f);
            }

            // Network links as thin bars
            double barHalf = Math.max(HardlightVfx.PX * 0.15, scale * 0.14);
            for (int i = 0; i + 2 < edges.length; i += 3) {
                int a = edges[i];
                int b = edges[i + 1];
                if (a < 0 || a >= nodeCount || b < 0 || b >= nodeCount) continue;
                HardlightVfx.bar(p, vc,
                        0.5 + packed[a * 4] * scale, HoloBounds.MAP_Y + packed[a * 4 + 1] * scale, 0.5 + packed[a * 4 + 2] * scale,
                        0.5 + packed[b * 4] * scale, HoloBounds.MAP_Y + packed[b * 4 + 1] * scale, 0.5 + packed[b * 4 + 2] * scale,
                        barHalf, HardlightVfx.rgba(tierColor(edges[i + 2]), 0.7f));
            }

            // Node voxels coloured by channel load
            for (int i = 0; i + 3 < packed.length; i += 4) {
                double nx = 0.5 + packed[i] * scale, ny = HoloBounds.MAP_Y + packed[i + 1] * scale, nz = 0.5 + packed[i + 2] * scale;
                int nodeRgb = tierColor(packed[i + 3]);
                double nodeHalf = HoloBounds.mapNodeHalf(scale);
                HardlightVfx.wireCube(p, vc, nx, ny, nz, nodeHalf, Math.max(HardlightVfx.PX * 0.12, nodeHalf * 0.14),
                        HardlightVfx.rgba(HardlightVfx.whiten(nodeRgb, 0.25f), 0.95f));
                HardlightVfx.cube(p, vc, nx, ny, nz, nodeHalf * 0.45, HardlightVfx.rgba(HardlightVfx.whiten(nodeRgb, 0.5f), 0.9f));
            }
        });

        String header = Component.translatable("gui.appliedhardlight.hologram.map_header",
                nodeCount + (s.moreNodes ? "+" : ""), s.totalChannels).getString();
        pose.pushPose();
        pose.translate(0.5, HoloBounds.MAP_HEADER_Y, 0.5);
        pose.mulPose(camera.orientation);
        float ts = HoloBounds.MAP_HEADER_SCALE;
        pose.scale(ts, -ts, ts);
        collector.submitText(pose, -font.width(header) / 2.0f, 0, Component.literal(header).getVisualOrderText(),
                false, Font.DisplayMode.NORMAL, HardlightVfx.fullBright(), 0xFF000000 | theme.coreColor(), 0x55000000, 0);
        pose.popPose();
    }

    private static int tierColor(int tier) {
        if (tier == 2) return TIER_FULL;
        if (tier == 1) return TIER_BUSY;
        return TIER_OK;
    }

    /** The map and its header float above the table. Widest case is the largest scan radius at 2.0x zoom. */
    @Override
    public AABB getRenderBoundingBox(GridHolotableBlockEntity be) {
        return HoloBounds.holotable(be.getBlockPos());
    }
}

package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloBounds;
import dev.oculifelis.appliedhardlight.client.DisplayFx;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;

public class GridHolotableBER implements BlockEntityRenderer<GridHolotableBlockEntity> {
    private static final int TIER_OK = 0x3CDCFF;
    private static final int TIER_BUSY = 0xFFC233;
    private static final int TIER_FULL = 0xFF3857;

    private final Font font;

    public GridHolotableBER(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(GridHolotableBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) return;
        int[] packed = be.getPackedNodes();
        int[] edges = be.getPackedEdges();
        HardlightTheme theme = be.getTheme();
        double time = (be.getLevel().getGameTime() % 24000L) + partialTick;
        double sweepR = 0.12 + ((time * 0.015) % 0.34);
        int glow = theme.glowColor();
        int core = HardlightVfx.whiten(theme.coreColor(), 0.3f);
        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);

        if (packed.length < 4) {
            HardlightVfx.projectionCone(p, vc, 0.5, 0.62, 1.05, 0.5, 0.36, 0.46, glow, 0.2f, time);
            if (DisplayFx.rings()) {
                DisplayFx.ring(p, vc, 0.5, 0.66, 0.5, 0.44, 24, 0.2f, 1.0f, time * 0.01, glow, 0.85f);
                DisplayFx.ring(p, vc, 0.5, 0.68, 0.5, sweepR, 1, 0.0f, 1.0f, 0.0, core, 0.75f);
            }
            return;
        }

        float zoom = be.getZoomMultiplier();
        double scale = HoloBounds.MAP_SCALE * zoom;

        // Floor radar rings
        if (DisplayFx.rings()) {
            DisplayFx.ring(p, vc, 0.5, 0.66, 0.5, 0.44, 24, 0.2f, 1.0f, time * 0.01, glow, 0.8f);
            DisplayFx.ring(p, vc, 0.5, 0.67, 0.5, sweepR, 1, 0.0f, 1.0f, 0.0, core, 0.7f);
        }

        // Network links as thin bars
        int nodeCount = packed.length / 4;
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

        // Network header
        String header = Component.translatable("gui.appliedhardlight.hologram.map_header",
                nodeCount + (be.hasMoreNodes() ? "+" : ""), be.getTotalGridChannels()).getString();
        pose.pushPose();
        pose.translate(0.5, HoloBounds.MAP_HEADER_Y, 0.5);
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        float ts = HoloBounds.MAP_HEADER_SCALE;
        pose.scale(ts, -ts, ts);
        // Backing plate first, then the text again with polygon offset so it never z-fights the plate.
        float hx = -font.width(header) / 2.0f;
        int hc = 0xFF000000 | theme.coreColor();
        font.drawInBatch(header, hx, 0, hc, false, pose.last().pose(), buf, Font.DisplayMode.NORMAL, 0x55000000, HardlightVfx.fullBright());
        font.drawInBatch(header, hx, 0, hc, false, pose.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, HardlightVfx.fullBright());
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

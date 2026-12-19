package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.HoloGridProjectorBlock;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloStock;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.HoloPanels;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** The hovering grid of stock holograms above a Holo Grid Projector, with a soft beam up from its lens. */
public class HoloGridProjectorBER implements BlockEntityRenderer<HoloGridProjectorBlockEntity> {
    public static final double CELL = 0.8, GAP = 0.1, BOTTOM = 0.75;
    private static final double LENS_Y = 7.0 / 16.0 - 0.5;
    private static final int PAGE_TICKS = 100;
    private final Font font;

    public HoloGridProjectorBER(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(HoloGridProjectorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null) return;
        List<HoloStock.Line> lines = be.getLines();
        if (lines.isEmpty()) return;
        HardlightTheme theme = be.getTheme();
        Direction facing = be.getBlockState().getValue(HoloGridProjectorBlock.FACING);
        int perPage = HoloGridProjectorBlockEntity.COLUMNS * HoloGridProjectorBlockEntity.ROWS;
        int pages = (lines.size() + perPage - 1) / perPage;
        int page = (int) ((level.getGameTime() / PAGE_TICKS) % pages);
        int shown = Math.min(perPage, lines.size() - page * perPage);
        int cols = lines.size() > perPage ? HoloGridProjectorBlockEntity.COLUMNS : Math.min(HoloGridProjectorBlockEntity.COLUMNS, shown);
        int rows = (shown + cols - 1) / cols;
        double time = (level.getGameTime() % 24000L) + partialTick;
        double bob = Math.sin(time * 0.06) * 0.02;

        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
        double width = cols * CELL + (cols - 1) * GAP;
        double height = rows * CELL + (rows - 1) * GAP;
        double left = -width / 2, bottom = BOTTOM + bob, top = bottom + height;
        int glow = theme.glowColor();

        // Beam fanning up from the lens to the grid's lower edge.
        int c0 = HardlightVfx.rgba(HardlightVfx.whiten(glow, 0.3f), 0.32f), c1 = HardlightVfx.rgba(glow, 0.03f);
        HardlightVfx.quad4(p, vc, -0.12, LENS_Y, 0, 0.12, LENS_Y, 0, -left, bottom, 0, left, bottom, 0, c0, c0, c1, c1);

        for (int i = 0; i < shown; i++) {
            HoloStock.Line line = lines.get(page * perPage + i);
            int c = i % cols, r = i / cols;
            double x0 = left + c * (CELL + GAP), y1 = top - r * (CELL + GAP);
            double x1 = x0 + CELL, y0 = y1 - CELL;
            // Item and text drawing end the glow buffer, so fetch it again for each cell.
            vc = buf.getBuffer(HardlightVfx.GLOW);
            HoloPanels.rect(p, vc, x0, y0, x1, y1, 0, HardlightVfx.rgba(glow, 0.16f));
            HoloPanels.frame(p, vc, x0, y0, x1, y1, 0.002, 0.02, HardlightVfx.rgba(HardlightVfx.whiten(glow, 0.45f), 0.8f));
            double cx = (x0 + x1) / 2;
            HoloPanels.icon(line.key(), cx, y0 + CELL * 0.6, 0.02, 0.4f, pose, buf, level);
            HoloPanels.count(font, line.amount(), cx, y0 + CELL * 0.2, 0.012, 0.13f, HardlightVfx.whiten(theme.coreColor(), 0.3f), pose, buf);
        }
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(HoloGridProjectorBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(2.5, 0, 2.5).expandTowards(0, 3, 0);
    }
}

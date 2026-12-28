package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.HoloGridProjectorBlock;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloStock;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.HoloPanels;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The hovering grid of stock holograms above a Holo Grid Projector, with a soft beam up from its lens. */
public class HoloGridProjectorBER implements BlockEntityRenderer<HoloGridProjectorBlockEntity, HoloGridProjectorBER.State> {
    public static final double CELL = 0.8, GAP = 0.1, BOTTOM = 0.75;
    private static final double LENS_Y = 7.0 / 16.0 - 0.5;
    private static final int PAGE_TICKS = 100;
    private final Font font;

    public static final class State extends BlockEntityRenderState {
        float yRot;
        int core, glow, cols, rows;
        double bob;
        final List<HoloPanels.Cell> cells = new ArrayList<>();
    }

    public HoloGridProjectorBER(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.font();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(HoloGridProjectorBlockEntity be, State s, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, breakProgress);
        s.cells.clear();
        Level level = be.getLevel();
        List<HoloStock.Line> lines = be.getLines();
        if (level == null || lines.isEmpty()) return;
        s.core = be.getTheme().coreColor();
        s.glow = be.getTheme().glowColor();
        Direction facing = be.getBlockState().getValue(HoloGridProjectorBlock.FACING);
        s.yRot = -facing.toYRot();
        int perPage = HoloGridProjectorBlockEntity.COLUMNS * HoloGridProjectorBlockEntity.ROWS;
        int pages = (lines.size() + perPage - 1) / perPage;
        int page = (int) ((level.getGameTime() / PAGE_TICKS) % pages);
        int shown = Math.min(perPage, lines.size() - page * perPage);
        s.cols = lines.size() > perPage ? HoloGridProjectorBlockEntity.COLUMNS : Math.min(HoloGridProjectorBlockEntity.COLUMNS, shown);
        s.rows = (shown + s.cols - 1) / s.cols;
        double time = (level.getGameTime() % 24000L) + partialTick;
        s.bob = Math.sin(time * 0.06) * 0.02;
        for (int i = 0; i < shown; i++) {
            HoloStock.Line line = lines.get(page * perPage + i);
            HoloPanels.Cell cell = new HoloPanels.Cell();
            HoloPanels.extract(cell.icon, line.key(), level);
            cell.label = HoloStock.format(line.key(), line.amount());
            s.cells.add(cell);
        }
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (s.cells.isEmpty()) return;
        int cols = s.cols, rows = s.rows, glow = s.glow, shown = s.cells.size();
        double width = cols * CELL + (cols - 1) * GAP;
        double height = rows * CELL + (rows - 1) * GAP;
        double left = -width / 2, bottom = BOTTOM + s.bob, top = bottom + height;

        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(s.yRot));
        HardlightGlow.submit(collector, 0, pose, (p, vc) -> {
            // Beam fanning up from the lens to the grid's lower edge.
            int c0 = HardlightVfx.rgba(HardlightVfx.whiten(glow, 0.3f), 0.32f), c1 = HardlightVfx.rgba(glow, 0.03f);
            HardlightVfx.quad4(p, vc, -0.12, LENS_Y, 0, 0.12, LENS_Y, 0, -left, bottom, 0, left, bottom, 0, c0, c0, c1, c1);
            for (int i = 0; i < shown; i++) {
                int c = i % cols, r = i / cols;
                double x0 = left + c * (CELL + GAP), y1 = top - r * (CELL + GAP);
                double x1 = x0 + CELL, y0 = y1 - CELL;
                HoloPanels.rect(p, vc, x0, y0, x1, y1, 0, HardlightVfx.rgba(glow, 0.16f));
                HoloPanels.frame(p, vc, x0, y0, x1, y1, 0.002, 0.02, HardlightVfx.rgba(HardlightVfx.whiten(glow, 0.45f), 0.8f));
            }
        });
        for (int i = 0; i < shown; i++) {
            HoloPanels.Cell cell = s.cells.get(i);
            int c = i % cols, r = i / cols;
            double x0 = left + c * (CELL + GAP), y1 = top - r * (CELL + GAP);
            double y0 = y1 - CELL, cx = x0 + CELL / 2;
            HoloPanels.icon(cell.icon, cx, y0 + CELL * 0.6, 0.02, 0.4f, pose, collector);
            HoloPanels.count(font, cell.label, cx, y0 + CELL * 0.2, 0.012, 0.13f, HardlightVfx.whiten(s.core, 0.3f), pose, collector);
        }
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(HoloGridProjectorBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(2.5, 0, 2.5).expandTowards(0, 3, 0);
    }
}

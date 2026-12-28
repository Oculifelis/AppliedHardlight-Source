package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloStock;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.HoloPanels;
import dev.oculifelis.appliedhardlight.client.PaintParts;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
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
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Single-item signs and joined stock screens, drawn on the panel's screen face. */
public class HoloSignBER implements BlockEntityRenderer<HoloSignBlockEntity, HoloSignBER.State> {
    /** Screen face in the panel frame: the plate is 2 px thick against the wall. */
    private static final double FACE = -0.5 + 2.0 / 16.0 + 0.004;
    private static final int PAGE_TICKS = 100;
    private final Font font;

    public static final class State extends BlockEntityRenderState {
        float yRot;
        int text, glow;
        /** The theme of a painted sign, or null. */
        @Nullable HardlightTheme paint;
        boolean single, screen, scrollBar, online, locked;
        final HoloPanels.Cell item = new HoloPanels.Cell();
        int trend;
        int width, height, page, pages;
        final List<HoloPanels.Cell> cells = new ArrayList<>();
    }

    public HoloSignBER(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.font();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(HoloSignBlockEntity be, State s, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, breakProgress);
        s.single = false;
        s.screen = false;
        s.locked = false;
        s.paint = null;
        Level level = be.getLevel();
        if (level == null) return;
        Direction facing = be.getBlockState().getValue(HoloSignBlock.FACING);
        s.yRot = -facing.toYRot();
        HardlightTheme theme = be.getTheme();
        s.paint = HoloPanels.painted(theme) ? theme : null;
        s.text = HoloPanels.signText(theme);
        s.glow = theme.glowColor();
        s.locked = be.isLocked();
        if (be.getKey() != null) {
            s.single = true;
            // As on an AE2 monitor, nothing shows without power and a channel, and an empty stock that can be crafted reads Craft.
            s.online = be.isOnline();
            HoloPanels.extract(s.item.icon, be.getKey(), level);
            s.item.label = be.getAmount() == 0 && be.canCraft() ? Component.translatable("gui.appliedhardlight.hologram.craft").getString() : HoloStock.format(be.getKey(), be.getAmount());
            s.trend = be.getTrend();
        } else if (be.isScreenOrigin()) {
            int w = be.getScreenWidth(), h = be.getScreenHeight();
            List<HoloStock.Line> lines = be.getLines();
            // A page fills the whole screen; this rectangle draws its own stretch of it.
            int perPage = Math.max(be.getScreenTotal(), w * h);
            if (lines.isEmpty() || perPage <= 0) return;
            s.screen = true;
            s.width = w;
            s.height = h;
            s.pages = (lines.size() + perPage - 1) / perPage;
            s.page = (int) ((level.getGameTime() / PAGE_TICKS) % s.pages);
            s.scrollBar = s.pages > 1 && be.hasPageBar();
            int first = s.page * perPage + be.getScreenOffset();
            int shown = Math.max(0, Math.min(w * h, lines.size() - first));
            while (s.cells.size() < shown) s.cells.add(new HoloPanels.Cell());
            while (s.cells.size() > shown) s.cells.removeLast();
            for (int i = 0; i < shown; i++) {
                HoloStock.Line line = lines.get(first + i);
                HoloPanels.extract(s.cells.get(i).icon, line.key(), level);
                s.cells.get(i).label = HoloStock.format(line.key(), line.amount());
            }
        }
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        HardlightTheme paint = s.paint;
        if (!s.single && !s.screen && !s.locked && paint == null) return;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(s.yRot));
        if (paint != null) PaintParts.sign(pose, collector, paint, FACE - 0.001, s.lightCoords);
        if (s.single) {
            boolean online = s.online;
            if (online) {
                HoloPanels.icon(s.item.icon, 0, 0.1, FACE + 0.02, 0.48f, pose, collector);
                HoloPanels.count(font, s.item.label, 0, -0.25, FACE + 0.01, 0.15f, s.text, pose, collector);
            }
            int trend = s.trend;
            int frame = paint != null ? HardlightVfx.rgba(HoloPanels.paint(paint), 1.0f) : HardlightVfx.rgba(s.glow, 0.55f);
            HardlightGlow.submit(collector, 0, pose, (p, vc) -> {
                if (online) HoloPanels.trend(p, vc, trend, 0.3, 0.32, FACE + 0.01, 0.06);
                // A thin frame keeps a one item sign apart from a screen or other signs beside it.
                HoloPanels.frame(p, vc, -0.47, -0.47, 0.47, 0.47, FACE + 0.003, paint != null ? 0.035 : 0.02, frame);
            });
        } else if (s.screen) {
            int w = s.width, h = s.height;
            for (int i = 0; i < s.cells.size(); i++) {
                HoloPanels.Cell cell = s.cells.get(i);
                double x = i % w;
                double y = h - 1 - i / w;
                HoloPanels.icon(cell.icon, x, y + 0.1, FACE + 0.02, 0.46f, pose, collector);
                HoloPanels.count(font, cell.label, x, y - 0.25, FACE + 0.01, 0.15f, s.text, pose, collector);
            }
            if (s.scrollBar) {
                // Scroll bar down the right edge of the screen, with the shown page lit.
                int page = s.page, pages = s.pages, glow = s.glow;
                HardlightGlow.submit(collector, 0, pose, (p, vc) -> {
                    double x1 = w - 1 + 0.44, x0 = x1 - 0.035;
                    double top = h - 1 + 0.4, bottom = -0.4, len = top - bottom;
                    HoloPanels.rect(p, vc, x0, bottom, x1, top, FACE + 0.006, HardlightVfx.rgba(glow, 0.25f));
                    double t0 = top - len * (page + 1) / pages, t1 = top - len * page / pages;
                    HoloPanels.rect(p, vc, x0, t0, x1, t1, FACE + 0.008, HardlightVfx.rgba(HardlightVfx.whiten(glow, 0.4f), 0.9f));
                });
            }
        }
        if (s.locked) {
            int lock = HardlightVfx.rgba(s.glow, 0.95f);
            collector.submitCustomGeometry(pose, HardlightVfx.MONITOR_LOCK, (p, vc) -> HoloPanels.lock(p, vc, 0, 0, FACE + 0.01, lock));
        }
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(HoloSignBlockEntity be) {
        var p = be.getBlockPos();
        return new AABB(p).inflate(HoloSignBlockEntity.MAX_WIDTH, HoloSignBlockEntity.MAX_HEIGHT, HoloSignBlockEntity.MAX_WIDTH);
    }
}

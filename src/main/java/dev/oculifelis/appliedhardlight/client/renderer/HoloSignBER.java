package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloStock;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.HoloPanels;
import dev.oculifelis.appliedhardlight.client.PaintParts;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** Single-item signs and joined stock screens, drawn on the panel's screen face. */
public class HoloSignBER implements BlockEntityRenderer<HoloSignBlockEntity> {
    /** Screen face in the panel frame: the plate is 2 px thick against the wall. */
    private static final double FACE = -0.5 + 2.0 / 16.0 + 0.004;
    private static final int PAGE_TICKS = 100;
    private final Font font;

    public HoloSignBER(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(HoloSignBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null) return;
        Direction facing = be.getBlockState().getValue(HoloSignBlock.FACING);
        HardlightTheme theme = be.getTheme();
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        if (HoloPanels.painted(theme)) PaintParts.sign(pose.last(), buf, theme, FACE - 0.001, light);
        if (be.getKey() != null) {
            // As on an AE2 monitor, nothing shows without power and a channel, and an empty stock that can be crafted reads Craft.
            boolean online = be.isOnline();
            if (online) {
                HoloPanels.icon(be.getKey(), 0, 0.1, FACE + 0.02, 0.48f, pose, buf, level);
                String label = be.getAmount() == 0 && be.canCraft() ? Component.translatable("gui.appliedhardlight.hologram.craft").getString() : HoloStock.format(be.getKey(), be.getAmount());
                HoloPanels.text(font, label, 0, -0.25, FACE + 0.01, 0.15f, HoloPanels.signText(theme), pose, buf);
            }
            VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
            if (online) HoloPanels.trend(pose.last(), vc, be.getTrend(), 0.3, 0.32, FACE + 0.01, 0.06);
            // A thin frame keeps a one item sign apart from a screen or other signs beside it.
            boolean painted = HoloPanels.painted(theme);
            HoloPanels.frame(pose.last(), vc, -0.47, -0.47, 0.47, 0.47, FACE + 0.003, painted ? 0.035 : 0.02,
                    painted ? HardlightVfx.rgba(HoloPanels.paint(theme), 1.0f) : HardlightVfx.rgba(theme.glowColor(), 0.55f));
        } else if (be.isScreenOrigin()) {
            drawScreen(be, level, theme, pose, buf);
        }
        if (be.isLocked()) {
            HoloPanels.lock(pose.last(), buf.getBuffer(HardlightVfx.MONITOR_LOCK), 0, 0, FACE + 0.01,
                    HardlightVfx.rgba(theme.glowColor(), 0.95f));
        }
        pose.popPose();
    }

    private void drawScreen(HoloSignBlockEntity be, Level level, HardlightTheme theme, PoseStack pose, MultiBufferSource buf) {
        int w = be.getScreenWidth(), h = be.getScreenHeight();
        List<HoloStock.Line> lines = be.getLines();
        // A page fills the whole screen; this rectangle draws its own stretch of it.
        int perPage = Math.max(be.getScreenTotal(), w * h);
        if (lines.isEmpty() || perPage <= 0) return;
        int pages = (lines.size() + perPage - 1) / perPage;
        int page = (int) ((level.getGameTime() / PAGE_TICKS) % pages);
        for (int i = 0; i < w * h; i++) {
            int idx = page * perPage + be.getScreenOffset() + i;
            if (idx >= lines.size()) break;
            HoloStock.Line line = lines.get(idx);
            double x = i % w;
            double y = h - 1 - i / w;
            HoloPanels.icon(line.key(), x, y + 0.1, FACE + 0.02, 0.46f, pose, buf, level);
            HoloPanels.count(font, line, x, y - 0.25, FACE + 0.01, 0.15f, HoloPanels.signText(theme), pose, buf);
        }
        if (pages > 1 && be.hasPageBar()) {
            // Scroll bar down the right edge of the screen, with the shown page lit.
            VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
            double x1 = w - 1 + 0.44, x0 = x1 - 0.035;
            double top = h - 1 + 0.4, bottom = -0.4, len = top - bottom;
            HoloPanels.rect(pose.last(), vc, x0, bottom, x1, top, FACE + 0.006, HardlightVfx.rgba(theme.glowColor(), 0.25f));
            double t0 = top - len * (page + 1) / pages, t1 = top - len * page / pages;
            HoloPanels.rect(pose.last(), vc, x0, t0, x1, t1, FACE + 0.008, HardlightVfx.rgba(HardlightVfx.whiten(theme.glowColor(), 0.4f), 0.9f));
        }
    }

    @Override
    public AABB getRenderBoundingBox(HoloSignBlockEntity be) {
        var p = be.getBlockPos();
        return new AABB(p).inflate(HoloSignBlockEntity.MAX_WIDTH, HoloSignBlockEntity.MAX_HEIGHT, HoloSignBlockEntity.MAX_WIDTH);
    }
}

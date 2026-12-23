package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.item.OpticLinkerItem;
import dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.Locale;

/**
 * Held Optic Linker preview: a ray from the bound block to the looked-at block, coloured by what a click
 * there would do, plus a floating distance readout. Drawn only for the local player. The link check
 * (range, line of sight, block types) is {@link OpticLinkerItem#checkLink}, the same one the server click
 * uses; it is re-run only when the target changes or every few ticks, not every frame.
 */
public final class LinkerPreview {
    private static final int BLOCKED_RGB = 0xFFB347;
    private static final int BAD_RGB = 0xFF5A5A;
    private static final int RECHECK_TICKS = 5;

    private static BlockPos cachedSource;
    private static BlockPos cachedTarget;
    private static long cachedTick = Long.MIN_VALUE;
    private static LinkCheck cachedCheck;
    private static BlockPos cachedBlocker;
    private static HardlightTheme cachedTheme;
    private static String cachedLine1 = "";
    private static String cachedLine2 = "";

    private LinkerPreview() {}

    /**
     * @param source bound block
     * @param target looked-at block, or null when the player looks at nothing
     * @param free   camera-relative end point used when {@code target} is null
     * @param cam    camera position
     */
    public static void render(PoseStack pose, MultiBufferSource.BufferSource buf, Quaternionf cameraRotation,
                              ClientLevel level, BlockPos source, BlockPos target, Vec3 free, Vec3 cam) {
        refresh(level, source, target);
        HardlightTheme theme = cachedTheme;
        int glow = theme.glowColor();
        double sx = source.getX() + 0.5 - cam.x, sy = source.getY() + 0.5 - cam.y, sz = source.getZ() + 0.5 - cam.z;
        double thin = HardlightVfx.PX * 0.3;
        double edge = HardlightVfx.PX * 0.4;

        VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
        PoseStack.Pose p = pose.last();
        int sourceRgb = cachedCheck == LinkCheck.NO_SOURCE ? BAD_RGB : glow;
        HardlightVfx.wireCube(p, vc, sx, sy, sz, 0.54, edge, HardlightVfx.rgba(sourceRgb, 0.85f));

        if (target == null) {
            HardlightVfx.bar(p, vc, sx, sy, sz, free.x, free.y, free.z, thin, HardlightVfx.rgba(glow, 0.45f));
            buf.endBatch(HardlightVfx.GLOW);
            return;
        }

        double tx = target.getX() + 0.5 - cam.x, ty = target.getY() + 0.5 - cam.y, tz = target.getZ() + 0.5 - cam.z;
        int stateRgb = colour(cachedCheck, glow);
        switch (cachedCheck) {
            case BEAM_CLEAR, THEME -> HardlightVfx.bar(p, vc, sx, sy, sz, tx, ty, tz, thin, HardlightVfx.rgba(stateRgb, 0.9f));
            case BEAM_BLOCKED -> {
                BlockPos b = cachedBlocker;
                if (b != null) {
                    double bx = b.getX() + 0.5 - cam.x, by = b.getY() + 0.5 - cam.y, bz = b.getZ() + 0.5 - cam.z;
                    HardlightVfx.bar(p, vc, sx, sy, sz, bx, by, bz, thin, HardlightVfx.rgba(glow, 0.9f));
                    HardlightVfx.bar(p, vc, bx, by, bz, tx, ty, tz, thin, HardlightVfx.rgba(BLOCKED_RGB, 0.5f));
                    HardlightVfx.wireCube(p, vc, bx, by, bz, 0.51, edge, HardlightVfx.rgba(BLOCKED_RGB, 0.9f));
                } else {
                    HardlightVfx.bar(p, vc, sx, sy, sz, tx, ty, tz, thin, HardlightVfx.rgba(BLOCKED_RGB, 0.7f));
                }
            }
            case TOO_FAR -> {
                double dx = tx - sx, dy = ty - sy, dz = tz - sz;
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double k = len > 1.0e-4 ? Math.min(1.0, OpticLinkerItem.maxBeamRange() / len) : 1.0;
                double mx = sx + dx * k, my = sy + dy * k, mz = sz + dz * k;
                HardlightVfx.bar(p, vc, sx, sy, sz, mx, my, mz, thin, HardlightVfx.rgba(glow, 0.9f));
                HardlightVfx.bar(p, vc, mx, my, mz, tx, ty, tz, thin, HardlightVfx.rgba(BAD_RGB, 0.6f));
            }
            default -> HardlightVfx.bar(p, vc, sx, sy, sz, tx, ty, tz, thin, HardlightVfx.rgba(stateRgb, 0.5f));
        }
        if (cachedCheck != LinkCheck.SAME_BLOCK) {
            HardlightVfx.wireCube(p, vc, tx, ty, tz, 0.52, edge, HardlightVfx.rgba(stateRgb, 0.85f));
        }
        buf.endBatch(HardlightVfx.GLOW);

        Font font = Minecraft.getInstance().font;
        int textArgb = 0xFF000000 | HardlightVfx.whiten(stateRgb, 0.35f);
        drawLabel(pose, buf, font, cameraRotation, tx, ty + 0.95, tz, cachedLine1, textArgb);
        drawLabel(pose, buf, font, cameraRotation, tx, ty + 0.72, tz, cachedLine2, textArgb);
        buf.endBatch();
    }

    private static void drawLabel(PoseStack pose, MultiBufferSource buf, Font font, Quaternionf rot,
                                  double x, double y, double z, String text, int argb) {
        if (text.isEmpty()) return;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(rot);
        float s = 0.022f;
        pose.scale(s, -s, s);
        float xOff = -font.width(text) / 2.0f;
        font.drawInBatch(text, xOff, 0, argb, false, pose.last().pose(), buf, Font.DisplayMode.SEE_THROUGH,
                0x55000000, HardlightVfx.fullBright());
        pose.popPose();
    }

    private static int colour(LinkCheck check, int glow) {
        return switch (check) {
            case BEAM_CLEAR -> glow;
            case THEME -> HardlightVfx.whiten(glow, 0.45f);
            case BEAM_BLOCKED, SOURCE_UNLOADED -> BLOCKED_RGB;
            default -> BAD_RGB;
        };
    }

    private static void refresh(ClientLevel level, BlockPos source, BlockPos target) {
        long tick = level.getGameTime();
        if (source.equals(cachedSource) && java.util.Objects.equals(target, cachedTarget)
                && tick - cachedTick < RECHECK_TICKS && tick >= cachedTick) {
            return;
        }
        cachedSource = source.immutable();
        cachedTarget = target == null ? null : target.immutable();
        cachedTick = tick;

        BlockEntity srcBe = level.getBlockEntity(source);
        ResourceLocation themeId = OpticLinkerItem.themeOf(srcBe);
        cachedTheme = AHDataReload.getTheme(themeId != null ? themeId : HardlightTheme.DEFAULT_ID);

        if (target == null) {
            cachedCheck = !level.isLoaded(source) ? LinkCheck.SOURCE_UNLOADED
                    : OpticLinkerItem.isThemedBlock(srcBe) ? LinkCheck.BEAM_CLEAR : LinkCheck.NO_SOURCE;
            cachedBlocker = null;
            cachedLine1 = "";
            cachedLine2 = "";
            return;
        }
        cachedCheck = OpticLinkerItem.checkLink(level, source, target);
        cachedBlocker = cachedCheck == LinkCheck.BEAM_BLOCKED
                ? HardlightEmitterBlockEntity.firstBlocker(level, source, target) : null;

        String dist = String.format(Locale.ROOT, "%.1f", OpticLinkerItem.linkDistance(source, target));
        boolean beam = cachedCheck == LinkCheck.BEAM_CLEAR || cachedCheck == LinkCheck.BEAM_BLOCKED
                || cachedCheck == LinkCheck.TOO_FAR;
        cachedLine1 = cachedCheck == LinkCheck.SAME_BLOCK ? ""
                : beam ? Component.translatable("hud.appliedhardlight.linker_preview.range", dist, OpticLinkerItem.maxBeamRange()).getString()
                : Component.translatable("hud.appliedhardlight.linker_preview.distance", dist).getString();
        cachedLine2 = Component.translatable("hud.appliedhardlight.linker_preview." + cachedCheck.name().toLowerCase(Locale.ROOT)).getString();
    }
}

package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.item.OpticLinkerItem;
import dev.oculifelis.appliedhardlight.item.OpticLinkerItem.LinkCheck;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.context.ContextKey;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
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

    static final ContextKey<State> STATE = new ContextKey<>(AppliedHardlightMod.id("linker_preview"));

    /** What one frame draws. {@code free} is the camera-relative end point used when {@code target} is null. */
    record State(BlockPos source, @Nullable BlockPos target, Vec3 free, Vec3 cam, Quaternionf rotation,
                 LinkCheck check, @Nullable BlockPos blocker, int glow, String line1, String line2) {}

    /**
     * @param source bound block
     * @param target looked-at block, or null when the player looks at nothing
     * @param free   camera-relative end point used when {@code target} is null
     * @param cam    camera position
     */
    static State extract(ClientLevel level, BlockPos source, @Nullable BlockPos target, Vec3 free, Vec3 cam, Quaternionf rotation) {
        refresh(level, source, target);
        return new State(source, target, free, cam, new Quaternionf(rotation), cachedCheck, cachedBlocker,
                cachedTheme.glowColor(), cachedLine1, cachedLine2);
    }

    static void submit(PoseStack pose, SubmitNodeCollector collector, State s) {
        collector.submitCustomGeometry(pose, HardlightVfx.GLOW, (p, vc) -> draw(p, vc, s));
        if (s.target() == null) return;
        Vec3 at = Vec3.atCenterOf(s.target()).subtract(s.cam());
        int textArgb = 0xFF000000 | HardlightVfx.whiten(colour(s.check(), s.glow()), 0.35f);
        label(pose, collector, s, at.add(0, 0.95, 0), s.line1(), textArgb);
        label(pose, collector, s, at.add(0, 0.72, 0), s.line2(), textArgb);
    }

    private static void draw(PoseStack.Pose p, VertexConsumer vc, State s) {
        BlockPos source = s.source(), target = s.target();
        Vec3 free = s.free(), cam = s.cam();
        int glow = s.glow();
        double sx = source.getX() + 0.5 - cam.x, sy = source.getY() + 0.5 - cam.y, sz = source.getZ() + 0.5 - cam.z;
        double thin = HardlightVfx.PX * 0.3;
        double edge = HardlightVfx.PX * 0.4;

        int sourceRgb = s.check() == LinkCheck.NO_SOURCE ? BAD_RGB : glow;
        HardlightVfx.wireCube(p, vc, sx, sy, sz, 0.54, edge, HardlightVfx.rgba(sourceRgb, 0.85f));

        if (target == null) {
            HardlightVfx.bar(p, vc, sx, sy, sz, free.x, free.y, free.z, thin, HardlightVfx.rgba(glow, 0.45f));
            return;
        }

        double tx = target.getX() + 0.5 - cam.x, ty = target.getY() + 0.5 - cam.y, tz = target.getZ() + 0.5 - cam.z;
        int stateRgb = colour(s.check(), glow);
        switch (s.check()) {
            case BEAM_CLEAR, THEME -> HardlightVfx.bar(p, vc, sx, sy, sz, tx, ty, tz, thin, HardlightVfx.rgba(stateRgb, 0.9f));
            case BEAM_BLOCKED -> {
                BlockPos b = s.blocker();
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
        if (s.check() != LinkCheck.SAME_BLOCK) {
            HardlightVfx.wireCube(p, vc, tx, ty, tz, 0.52, edge, HardlightVfx.rgba(stateRgb, 0.85f));
        }
    }

    private static void label(PoseStack pose, SubmitNodeCollector collector, State s, Vec3 at, String text, int argb) {
        if (text.isEmpty()) return;
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(s.rotation());
        float k = 0.022f;
        pose.scale(k, -k, k);
        collector.submitText(pose, -Minecraft.getInstance().font.width(text) / 2.0f, 0,
                Component.literal(text).getVisualOrderText(), false, Font.DisplayMode.SEE_THROUGH,
                HardlightVfx.fullBright(), argb, 0x55000000, 0);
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
        Identifier themeId = OpticLinkerItem.themeOf(srcBe);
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

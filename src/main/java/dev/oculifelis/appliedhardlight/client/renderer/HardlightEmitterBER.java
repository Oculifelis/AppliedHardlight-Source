package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.client.HardlightSparks;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.KeyRender;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

import java.util.List;

public class HardlightEmitterBER implements BlockEntityRenderer<HardlightEmitterBlockEntity> {
    private double[] pts = new double[48];
    private double[] cum = new double[16];
    private final double[] at = new double[3];

    public HardlightEmitterBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(HardlightEmitterBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int packedLight, int packedOverlay) {
        if (!be.isBeamActive() || be.getLevel() == null) return;
        List<BlockPos> path = be.getResolvedPath();
        int n = path.size();
        if (n < 2) return;

        HardlightTheme theme = be.getTheme();
        float bloom = AHConfig.BEAM_BLOOM_INTENSITY.get().floatValue();
        BlockPos origin = be.getBlockPos();
        long gameTime = be.getLevel().getGameTime();
        double time = (gameTime % 24000L) + partialTick;
        double scroll = time * 0.03 * theme.scanlineSpeed();
        float breath = 0.93f + 0.07f * (float) Math.sin(time * 0.2 * theme.scanlineSpeed());
        float sheath = (0.05f + 0.02f * bloom) * breath;
        float core = 0.026f * breath;

        if (pts.length < n * 3) {
            pts = new double[n * 3];
            cum = new double[n];
        }
        for (int i = 0; i < n; i++) {
            BlockPos b = path.get(i);
            pts[i * 3] = b.getX() - origin.getX() + 0.5;
            pts[i * 3 + 1] = b.getY() - origin.getY() + 0.5;
            pts[i * 3 + 2] = b.getZ() - origin.getZ() + 0.5;
        }
        double total = HardlightVfx.cumulate(pts, n, cum);

        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
        for (int i = 0; i < n - 1; i++) {
            double ax = pts[i * 3], ay = pts[i * 3 + 1], az = pts[i * 3 + 2];
            double bx = pts[i * 3 + 3], by = pts[i * 3 + 4], bz = pts[i * 3 + 5];
            HardlightVfx.beam(p, vc, ax, ay, az, bx, by, bz, theme, core, sheath, 1.0f, scroll, cum[i], true);
            double len = cum[i + 1] - cum[i];
            if (len > 1.05) {
                double dx = (bx - ax) / len, dy = (by - ay) / len, dz = (bz - az) / len;
                HardlightVfx.beamCollar(p, vc, ax + dx * 0.5, ay + dy * 0.5, az + dz * 0.5, dx, dy, dz, sheath, theme, 1.0f);
                HardlightVfx.beamCollar(p, vc, bx - dx * 0.5, by - dy * 0.5, bz - dz * 0.5, -dx, -dy, -dz, sheath, theme, 1.0f);
            }
        }

        HardlightSparks.Slot slot = HardlightSparks.slot(be);
        if (HardlightSparks.newTick(slot, gameTime)) {
            double ox = origin.getX(), oy = origin.getY(), oz = origin.getZ();
            spawnEndSpark(ox, oy, oz, 0, theme);
            spawnEndSpark(ox, oy, oz, n - 1, theme);
        }

        if (total < 0.1) return;
        long now = gameTime;
        for (HardlightEmitterBlockEntity.FlyingPacket pkt : be.getClientPackets()) {
            float t = ((now - pkt.spawnGameTime()) + partialTick) / (float) pkt.durationTicks();
            if (t < 0f || t > 1f) continue;
            HardlightVfx.packet(p, vc, pts, cum, n, t * total, theme);
        }

        // Ghost items go last: item rendering switches buffers.
        double[] at = this.at;
        for (HardlightEmitterBlockEntity.FlyingPacket pkt : be.getClientPackets()) {
            if (pkt.stack().isEmpty()) continue;
            float t = ((now - pkt.spawnGameTime()) + partialTick) / (float) pkt.durationTicks();
            if (t < 0f || t > 1f) continue;
            HardlightVfx.pointAt(pts, cum, n, t * total, at);
            pose.pushPose();
            pose.translate(at[0], at[1], at[2]);
            pose.mulPose(Axis.YP.rotationDegrees((float) (time * 14.0 % 360.0)));
            pose.scale(0.38f, 0.38f, 0.38f);
            KeyRender.render(pkt.stack(), pose, buf, be.getLevel());
            pose.popPose();
        }
    }

    /** Sparks shed where the beam leaves the emitter and where it lands. */
    private void spawnEndSpark(double ox, double oy, double oz, int node, HardlightTheme theme) {
        int other = node == 0 ? 1 : node - 1;
        double x = pts[node * 3], y = pts[node * 3 + 1], z = pts[node * 3 + 2];
        double dx = pts[other * 3] - x, dy = pts[other * 3 + 1] - y, dz = pts[other * 3 + 2] - z;
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1.0) return;
        double k = 0.55 / l;
        HardlightSparks.maybe(ox + x + dx * k, oy + y + dy * k, oz + z + dz * k, 0.35f, 0.05, theme.glowColor());
    }

    @Override
    public boolean shouldRenderOffScreen(HardlightEmitterBlockEntity be) {
        return be.isBeamActive();
    }

    /** Same reach as the 26.1.2 port. */
    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(HardlightEmitterBlockEntity be) {
        return AABB.INFINITE;
    }

    /**
     * The beam is measured along its whole path, not from the source block, so a player beside a far mirror or
     * receiver still sees it while the source chunk is loaded.
     */
    @Override
    public boolean shouldRender(HardlightEmitterBlockEntity be, Vec3 camera) {
        double max = getViewDistance();
        var path = be.getResolvedPath();
        if (!be.isBeamActive() || path.size() < 2) {
            return Vec3.atCenterOf(be.getBlockPos()).closerThan(camera, max);
        }
        return HardlightEmitterBlockEntity.pathWithin(path, camera, max);
    }
}

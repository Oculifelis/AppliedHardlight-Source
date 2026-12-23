package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.client.HardlightSparks;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.KeyRender;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class HardlightEmitterBER implements BlockEntityRenderer<HardlightEmitterBlockEntity, HardlightEmitterBER.State> {
    public static final class PacketRender {
        double dist;
        final double[] at = new double[3];
        final KeyRender.Slot item = new KeyRender.Slot();
        int tint = -1;
    }

    public static final class State extends BlockEntityRenderState {
        boolean active;
        HardlightTheme theme = HardlightTheme.DEFAULT;
        double time;
        float bloom = 1.0f;
        int count;
        double total;
        double[] pts = new double[0];
        double[] cum = new double[0];
        final List<PacketRender> packets = new ArrayList<>();
    }

    public HardlightEmitterBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(HardlightEmitterBlockEntity be, State s, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, breakProgress);
        s.packets.clear();
        s.count = 0;
        s.active = be.isBeamActive() && be.getLevel() != null;
        if (!s.active) return;

        List<BlockPos> path = be.getResolvedPath();
        int n = path.size();
        if (n < 2) {
            s.active = false;
            return;
        }
        s.theme = be.getTheme();
        s.bloom = AHConfig.BEAM_BLOOM_INTENSITY.get().floatValue();
        long gameTime = be.getLevel().getGameTime();
        s.time = (gameTime % 24000L) + partialTick;

        // Fresh arrays each frame: the geometry callbacks read them after extraction.
        BlockPos origin = be.getBlockPos();
        double[] pts = new double[n * 3];
        double[] cum = new double[n];
        for (int i = 0; i < n; i++) {
            BlockPos b = path.get(i);
            pts[i * 3] = b.getX() - origin.getX() + 0.5;
            pts[i * 3 + 1] = b.getY() - origin.getY() + 0.5;
            pts[i * 3 + 2] = b.getZ() - origin.getZ() + 0.5;
        }
        s.pts = pts;
        s.cum = cum;
        s.count = n;
        s.total = HardlightVfx.cumulate(pts, n, cum);

        HardlightSparks.Slot slot = HardlightSparks.slot(be);
        if (HardlightSparks.newTick(slot, gameTime)) {
            double ox = origin.getX(), oy = origin.getY(), oz = origin.getZ();
            spawnEndSpark(pts, ox, oy, oz, 0, s.theme);
            spawnEndSpark(pts, ox, oy, oz, n - 1, s.theme);
        }

        if (s.total < 0.1) return;
        for (HardlightEmitterBlockEntity.FlyingPacket pkt : be.getClientPackets()) {
            float t = ((gameTime - pkt.spawnGameTime()) + partialTick) / (float) pkt.durationTicks();
            if (t < 0f || t > 1f) continue;
            PacketRender pr = new PacketRender();
            pr.dist = t * s.total;
            HardlightVfx.pointAt(pts, cum, n, pr.dist, pr.at);
            KeyRender.extractKey(pr.item, pkt.key(), be.getLevel());
            pr.tint = pkt.tint();
            s.packets.add(pr);
        }
    }

    /** Sparks shed where the beam leaves the emitter and where it lands. */
    private static void spawnEndSpark(double[] pts, double ox, double oy, double oz, int node, HardlightTheme theme) {
        int other = node == 0 ? 1 : node - 1;
        double x = pts[node * 3], y = pts[node * 3 + 1], z = pts[node * 3 + 2];
        double dx = pts[other * 3] - x, dy = pts[other * 3 + 1] - y, dz = pts[other * 3 + 2] - z;
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1.0) return;
        double k = 0.55 / l;
        HardlightSparks.maybe(ox + x + dx * k, oy + y + dy * k, oz + z + dz * k, 0.35f, 0.05, theme.glowColor());
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!s.active || s.count < 2) return;
        HardlightTheme theme = s.theme;
        double time = s.time;
        double scroll = time * 0.03 * theme.scanlineSpeed();
        float breath = 0.93f + 0.07f * (float) Math.sin(time * 0.2 * theme.scanlineSpeed());
        float sheath = (0.05f + 0.02f * s.bloom) * breath;
        float core = 0.026f * breath;
        int n = s.count;
        double[] pts = s.pts;
        double[] cum = s.cum;
        int pc = s.packets.size();
        double[] pktDist = new double[pc];
        HardlightTheme[] pktTheme = new HardlightTheme[pc];
        for (int i = 0; i < pc; i++) {
            pktDist[i] = s.packets.get(i).dist;
            // Packets of a stack type with a datapack color (essentia by aspect) glow in that color.
            pktTheme[i] = theme.tinted(s.packets.get(i).tint);
        }

        collector.submitCustomGeometry(pose, HardlightVfx.GLOW, (p, vc) -> {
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
            for (int i = 0; i < pktDist.length; i++) {
                HardlightVfx.packet(p, vc, pts, cum, n, pktDist[i], pktTheme[i]);
            }
        });

        float spin = (float) (time * 14.0 % 360.0);
        for (PacketRender pr : s.packets) {
            if (pr.item.isEmpty()) continue;
            pose.pushPose();
            pose.translate(pr.at[0], pr.at[1], pr.at[2]);
            pose.mulPose(Axis.YP.rotationDegrees(spin));
            pose.scale(0.38f, 0.38f, 0.38f);
            KeyRender.submit(pr.item, pose, collector);
            pose.popPose();
        }
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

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

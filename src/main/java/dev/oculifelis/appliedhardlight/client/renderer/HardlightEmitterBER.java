package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.client.HardlightSparks;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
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
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import dev.oculifelis.appliedhardlight.block.HardlightEmitterBlock;
import dev.oculifelis.appliedhardlight.client.LightBeam;
import dev.oculifelis.appliedhardlight.client.SoftBeam;
import dev.oculifelis.appliedhardlight.client.BeamFloor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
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
        double camX, camY, camZ;
        /** Lit ground, {@link BeamFloor#STRIDE} values each with the bloom applied. */
        double[] floor = new double[0];
        /** Position and facing of the emitters at the ends of the beam, six values each. */
        double[] faces = new double[0];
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
        s.active = be.isBeamLit() && be.getLevel() != null;
        if (!s.active) return;

        List<BlockPos> path = be.getResolvedPath();
        int n = path.size();
        if (n < 2) {
            s.active = false;
            return;
        }
        s.theme = be.getTheme();
        long gameTime = be.getLevel().getGameTime();
        s.time = (gameTime % 24000L) + partialTick;

        // Fresh arrays each frame: the geometry callbacks read them after extraction.
        BlockPos origin = be.getBlockPos();
        s.camX = LightBeam.cameraX(be, camera);
        s.camY = camera.y - origin.getY();
        s.camZ = camera.z - origin.getZ();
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

        slot.floor.update(be.getLevel(), origin, path, gameTime);
        s.floor = Arrays.copyOf(slot.floor.strips(), slot.floor.count() * BeamFloor.STRIDE);
        double bloom = AHConfig.BEAM_BLOOM_INTENSITY.get();
        for (int i = BeamFloor.STRIDE - 1; i < s.floor.length; i += BeamFloor.STRIDE) s.floor[i] *= bloom;
        double[] faces = new double[12];
        int f = face(faces, 0, be.getLevel(), path.get(0), origin);
        f = face(faces, f, be.getLevel(), path.get(n - 1), origin);
        s.faces = Arrays.copyOf(faces, f);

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

    /** Notes the lens and recess of an emitter at either end of the beam, which light up. */
    private static int face(double[] out, int at, Level level, BlockPos pos, BlockPos origin) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof HardlightEmitterBlock)) return at;
        Direction f = state.getValue(HardlightEmitterBlock.FACING);
        out[at++] = pos.getX() - origin.getX();
        out[at++] = pos.getY() - origin.getY();
        out[at++] = pos.getZ() - origin.getZ();
        out[at++] = f.getStepX();
        out[at++] = f.getStepY();
        out[at++] = f.getStepZ();
        return at;
    }

    private static void segment(double[] pts, double[] cum, int i) {
        int k = i * 3;
        LightBeam.line(pts[k], pts[k + 1], pts[k + 2], pts[k + 3], pts[k + 4], pts[k + 5], cum[i]);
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
        double beat = time * theme.scanlineSpeed();
        double camX = s.camX, camY = s.camY, camZ = s.camZ;
        double[] floor = s.floor, faces = s.faces;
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

        HardlightGlow.submit(collector, 0, pose, (p, vc) -> {
            LightBeam.camera(camX, camY, camZ, p);
            LightBeam.colors(theme);
            for (int i = 0; i < n - 1; i++) {
                segment(pts, cum, i);
                LightBeam.body(p, vc, 1.0, 1.0f, beat);
            }
            for (int i = 0; i + 5 < faces.length; i += 6) {
                LightBeam.emitterFace(p, vc, (int) faces[i], (int) faces[i + 1], (int) faces[i + 2],
                        (int) faces[i + 3], (int) faces[i + 4], (int) faces[i + 5], 1.0f);
            }
        });
        // Soft light goes over the beams.
        collector.order(1).submitCustomGeometry(pose, SoftBeam.ADD, (p, add) -> {
            LightBeam.camera(camX, camY, camZ, p);
            LightBeam.colors(theme);
            for (int o = 0; o + BeamFloor.STRIDE <= floor.length; o += BeamFloor.STRIDE) {
                LightBeam.floor(p, add, floor[o], floor[o + 1], floor[o + 2], floor[o + 3], floor[o + 4], (float) floor[o + 5]);
            }
            for (int i = 0; i < n - 1; i++) {
                segment(pts, cum, i);
                LightBeam.halo(p, add, 1.0, 1.0f);
            }
            for (int i = 1; i < n - 1; i++) {
                LightBeam.glint(p, add, pts[i * 3], pts[i * 3 + 1], pts[i * 3 + 2], 1.0f);
            }
            for (int k = 0; k < pktDist.length; k++) {
                LightBeam.colors(pktTheme[k]);
                for (int i = 0; i < n - 1; i++) {
                    segment(pts, cum, i);
                    LightBeam.tail(p, add, pktDist[k], 1.0f);
                }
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
        if (!be.isBeamLit() || path.size() < 2) {
            return Vec3.atCenterOf(be.getBlockPos()).closerThan(camera, max);
        }
        return HardlightEmitterBlockEntity.pathWithin(path, camera, max);
    }
}

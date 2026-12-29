package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.data.CraftOverride;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * How the Holo-Core makes an item: pixels of light leave the busy Molecular Assemblers, fly in and lock together from the
 * bottom up, over a square of light held by the four crystals.
 */
public final class CraftPixels {
    private static final double PX = HardlightVfx.PX, SIZE = 9 * PX, TAU = Math.PI * 2;
    private static final double[][] CRYSTALS = {{0.14, 0.14}, {0.86, 0.14}, {0.86, 0.86}, {0.14, 0.86}};
    private static final double TIP = 0.64;
    /** Ticks a pixel is in the air, and ticks its white flash lasts once it has locked. */
    private static final double FLIGHT = 18, LOCK = 5;
    /** One round of the looping display item, and the part of it spent building. */
    private static final double LOOP = 144, BUILD = 0.8;
    private static final double WAITING = Double.NaN, LANDED = Double.NEGATIVE_INFINITY;
    /** Ticks after which the caught item model is read again (resource reloads, changing models). */
    private static final int REFRESH_TICKS = 100;
    /** A build drawn this short a time ago never left the screen. */
    private static final long IN_VIEW_MS = 1000;
    private static final double[] LENS = {0.5, TIP, 0.5};

    /** One core's build, kept between frames. A pixel that took off always lands, however unevenly the job moves. */
    public static final class Build {
        private ItemStack stack = ItemStack.EMPTY;
        private double size;
        private ItemPieces item;
        private double readAt;
        /** When each cell's pixel took off, and from where. */
        private double[] start = {};
        private double[][] from = {};
        private double lastFrame = Double.NaN;
        private long lastDrawn;
        private double startedAt;
        private double doneAt = Double.NaN;
        private long round = Long.MIN_VALUE;
        private float real, step = 0.5f;
        private double shown;
        private boolean burst;

        /** Ticks since the last pixel locked, or -1 while building. */
        public double sinceDone(double now) { return Double.isNaN(doneAt) ? -1 : Math.max(0, now - doneAt); }

        /** True once, when a build that was watched comes together. */
        public boolean takeBurst() {
            boolean b = burst;
            burst = false;
            return b;
        }
    }

    private static PoseStack.Pose p;
    private static VertexConsumer vc;

    private CraftPixels() {}

    /** The clock of the build. Guide scenes have a level of their own whose time can stand still. */
    public static double clock(Level level, float partialTick) {
        return level == Minecraft.getInstance().level ? level.getGameTime() + (double) partialTick : Util.getMillis() / 50.0;
    }

    /** Height of the middle of the item. */
    public static double centerY(double now) { return 1.32 + Math.sin(TAU * (now % 72) / 72) * 0.03; }

    /** One frame of a build, taken while the level is read and drawn later. */
    public record Frame(ItemPieces item, double[] start, double[][] from, double startedAt, double done, double size, double shown,
                        boolean loop, boolean second, double now, double beat, HardlightTheme theme,
                        boolean preview, double camX, double camY, double camZ) {}

    /** Moves the build on and takes this frame of it. The camera counts from the corner of the core. */
    public static Frame extract(Build b, HoloCoreBlockEntity be, ItemStack shown, CraftOverride ov, HardlightTheme theme, double now,
                                double camX, double camY, double camZ) {
        boolean job = !be.getActiveOutput().isEmpty();
        boolean loop = !job && !be.isHoldingFinished();
        advance(b, be, shown, SIZE * ov.scale(), now, job, loop);
        return new Frame(b.item, b.start.clone(), b.from.clone(), b.startedAt, b.sinceDone(now), b.size, b.shown, loop, ov.extraBeamArcs(),
                now, now % 24000 * theme.scanlineSpeed(), theme, be.getLevel() != Minecraft.getInstance().level, camX, camY, camZ);
    }

    /** @param whole the item, for a model that can not be taken apart */
    public static void submit(Frame f, KeyRender.Slot whole, PoseStack pose, SubmitNodeCollector out) {
        ItemPieces item = f.item;
        double now = f.now, done = f.done, cy = centerY(now);
        if (item.empty()) {
            // A model that can not be taken apart grows instead.
            float s = (float) (f.size * Math.max(0.05, f.shown));
            pose.pushPose();
            pose.translate(0.5, cy, 0.5);
            pose.scale(s, s, s);
            KeyRender.submit(whole, pose, out);
            pose.popPose();
        } else if (done >= 0) {
            double turn = f.loop ? Math.PI / 2 * ease(Math.min(1, done / (LOOP * (1 - BUILD) * 0.7))) : Math.toRadians(turned(done) % 360);
            double left = f.loop ? LOOP - now % LOOP : LOOP;
            double size = ease(Math.min(1, left / 7));
            if (size > 0.02) item.all(pose, out, 0.5, cy, 0.5, turn, size);
        } else {
            item.cells(pose, out, 0.5, cy, 0.5, c -> now - f.start[c] >= FLIGHT);
        }

        // the crystals hold up a square of light the item stands on
        float a = (float) Math.min(1, Math.min((now - f.startedAt) / 6, done < 0 ? 1 : 1 - done / 8));
        double r = Math.max(SIZE / 2, Math.max(item.hx, item.hz)) + PX * 1.5, y = cy - item.hy - PX * 1.5;
        // a second square above the item, for items whose craft override asks for more light
        double top = cy + item.hy + PX * 1.5;
        List<double[]> lines = new ArrayList<>();
        if (a > 0.03f) {
            for (double[] q : CRYSTALS) lines.add(new double[] {q[0], TIP, q[1], corner(q[0], r), y, corner(q[1], r)});
            if (f.second) {
                for (double[] q : CRYSTALS) lines.add(new double[] {corner(q[0], r), y + PX, corner(q[1], r), corner(q[0], r), top - PX, corner(q[1], r)});
            }
        }
        HardlightGlow.submit(out, pose, (at, buffer) -> {
            begin(f, at);
            p = at;
            vc = buffer;
            if (!item.empty()) pixels(f, item, cy, now);
            if (lines.isEmpty()) return;
            square(y, r, c('m', a));
            if (f.second) square(top, r, c('m', a));
            for (double[] l : lines) {
                LightBeam.line(l[0], l[1], l[2], l[3], l[4], l[5], 0);
                LightBeam.trace(p, vc, true, a, f.beat);
            }
        });
        if (lines.isEmpty()) return;
        out.order(1).submitCustomGeometry(pose, SoftBeam.ADD, (at, add) -> {
            begin(f, at);
            for (double[] l : lines) {
                LightBeam.line(l[0], l[1], l[2], l[3], l[4], l[5], 0);
                LightBeam.halo(at, add, 0.6, a * 0.8f);
            }
        });
    }

    private static void begin(Frame f, PoseStack.Pose at) {
        LightBeam.camera(f.preview, f.camX, f.camY, f.camZ, at);
        LightBeam.colors(f.theme);
    }

    /** Moves the build on to this frame and lets pixels take off. */
    private static void advance(Build b, HoloCoreBlockEntity be, ItemStack shown, double size, double now, boolean job, boolean loop) {
        double dt = now - b.lastFrame;
        b.lastFrame = now;
        long drawn = Util.getMillis();
        boolean watched = drawn - b.lastDrawn < IN_VIEW_MS;
        b.lastDrawn = drawn;
        if (!loop && watched && (dt < 0 || dt >= 20)) {
            // The server set the clock after a lag. The build was on screen all along, so it moves with the clock.
            for (int c = 0; c < b.start.length; c++) b.start[c] += dt;
            b.startedAt += dt;
            b.doneAt += dt;
            b.readAt += dt;
            dt = 0;
        }
        long round = loop ? (long) Math.floor(now / LOOP) : -1;
        float real = job ? be.getProgress() : 1;
        boolean other = !ItemStack.isSameItemSameComponents(b.stack, shown) || b.size != size;
        boolean away = !(dt >= 0 && dt < 20);
        boolean fresh = other || away || round != b.round || job && (real < b.real - 0.05f || !Double.isNaN(b.doneAt));
        if (other || b.item == null || Math.abs(now - b.readAt) >= REFRESH_TICKS) {
            b.stack = shown.copy();
            b.size = size;
            b.item = new ItemPieces(shown, be.getLevel(), size);
            b.readAt = now;
            if (b.start.length != b.item.count()) fresh = true;
        }
        if (fresh) {
            b.start = new double[b.item.count()];
            b.from = new double[b.start.length][];
            Arrays.fill(b.start, WAITING);
            b.round = round;
            b.doneAt = Double.NaN;
            b.startedAt = loop ? round * LOOP : now;
            b.step = 0.5f;
            b.real = real;
            b.burst = false;
            // A build first seen half way, or already over, is there at once.
            b.shown = loop || job && !away && !other ? 0 : real;
            if (loop && now % LOOP > 20) b.startedAt = now - 6;
        } else {
            if (real > b.real + 1.0e-4f) b.step = real - b.real;
            b.real = real;
        }
        if (loop) {
            b.shown = Math.min(1, now % LOOP / (LOOP * BUILD - FLIGHT));
        } else if (b.shown < real) {
            b.shown = Math.min(real, b.shown + Math.max(0, Math.min(1, dt)) * Math.max(0.02, Math.min(0.07, (real - b.shown) * 0.15)));
        } else if (job && !fresh) {
            // Between two finished parts of the job the next few pixels already come in.
            double ahead = real + Math.min(b.step, (1 - real) * 0.6);
            if (ahead > b.shown) b.shown += (ahead - b.shown) * Math.min(1, dt * 0.012);
        }

        double[][] sources = null;
        boolean all = b.shown >= 1;
        ItemPieces item = b.item;
        for (int c = 0; c < b.start.length; c++) {
            if (!item.filled(c)) continue;
            if (Double.isNaN(b.start[c]) && b.shown >= order(item, c)) {
                if (fresh && !loop && b.shown > 0) {
                    b.start[c] = LANDED;
                } else {
                    if (sources == null) sources = sources(be, job);
                    // In the loop the take-off is worked out, so a core that comes into view is in step.
                    b.start[c] = loop ? b.round * LOOP + order(item, c) * (LOOP * BUILD - FLIGHT) : now;
                    b.from[c] = sources[(int) (chance(c, 5, 7) * sources.length)];
                }
            }
            all &= now - b.start[c] >= FLIGHT;
        }
        if (all && Double.isNaN(b.doneAt)) {
            b.doneAt = loop ? b.round * LOOP + LOOP * BUILD : fresh ? now - 1000 : now;
            b.burst = !fresh && be.isHoldingFinished();
        }
        // A job whose last part is still being made waits as a whole item in its frame.
        if (job) b.doneAt = Double.NaN;
    }

    /** The busy assemblers, or the lens of the core itself without any. */
    private static double[][] sources(HoloCoreBlockEntity be, boolean job) {
        List<BlockPos> busy = be.getAssemblerArcs();
        if (!job || busy.isEmpty() || !AHConfig.ENABLE_ASSEMBLER_ARCS.get()) return new double[][] {LENS};
        BlockPos o = be.getBlockPos();
        double[][] out = new double[busy.size()][];
        for (int i = 0; i < out.length; i++) {
            BlockPos q = busy.get(i);
            out[i] = new double[] {q.getX() - o.getX() + 0.5, q.getY() - o.getY() + 0.5, q.getZ() - o.getZ() + 0.5};
        }
        return out;
    }

    private static void pixels(Frame b, ItemPieces item, double cy, double now) {
        float share = HardlightSparks.share();
        if (share <= 0) return;
        for (int c = 0; c < b.start.length; c++) {
            double age = now - b.start[c];
            if (!(age > 0 && age < FLIGHT + LOCK)) continue;
            // With fewer particles the other texels are simply there when they land
            if (share < 1 && chance(c, 11, 4) >= share) continue;
            double x = 0.5 + item.cellX(c), y = cy + item.cellY(c), z = 0.5 + item.cellZ(c);
            if (age >= FLIGHT) { // locked: a white texel that fades into the item
                HardlightVfx.cube(p, vc, x, y, z, PX * 0.53, c('w', (float) (1 - (age - FLIGHT) / LOCK) * 0.9f));
                continue;
            }
            double[] g = b.from[c] == null ? LENS : b.from[c];
            double f = age / FLIGHT;
            char own = chance(c, 3, 1) < 0.5 ? 'm' : 'v';
            for (int n = 4; n >= 0; n--) {
                double u = f - n * 0.03;
                if (u <= 0) continue;
                double e = ease(u), lift = 0.55 * 4 * e * (1 - e);
                HardlightVfx.cube(p, vc, g[0] + (x - g[0]) * e, g[1] + (y - g[1]) * e + lift, g[2] + (z - g[2]) * e,
                        PX * (n == 0 ? 0.5 : 0.46 - n * 0.05), n == 0 && f > 0.8 ? c('c', 1) : c(own, 1.0f - n * 0.18f));
            }
        }
    }

    /** When a cell's pixel takes off, from 0 to 1: the item grows from the bottom, a little ragged. */
    private static double order(ItemPieces item, int c) {
        return 0.72 * item.row(c) / Math.max(1, item.ny) + 0.28 * chance(c, 1, 0);
    }

    private static double chance(int a, int b, int c) {
        int h = a * 73856093 ^ b * 19349663 ^ c * 83492791;
        h = (h ^ h >>> 13) * 0x5bd1e995;
        return ((h ^ h >>> 15) & 0xFFFF) / 65536.0;
    }

    /** Degrees a finished item has turned: it starts slowly. */
    private static double turned(double done) {
        return done < 20 ? done * done * 2.5 / 40 : (done - 10) * 2.5;
    }

    private static double ease(double x) { return x * x * (3 - 2 * x); }

    private static double corner(double q, double r) { return 0.5 + Math.signum(q - 0.5) * r; }

    private static int c(char tint, float alpha) { return HardlightVfx.rgba(LightBeam.tint(tint), alpha); }

    /** Texel-thick square bars around the middle of the block. */
    private static void square(double y, double half, int argb) {
        double a = 0.5 - half, b = 0.5 + half;
        bar(a, y, a, b, y, a, argb);
        bar(a, y, b, b, y, b, argb);
        bar(a, y, a + PX, a, y, b - PX, argb);
        bar(b, y, a + PX, b, y, b - PX, argb);
    }

    private static void bar(double x0, double y0, double z0, double x1, double y1, double z1, int argb) {
        double h = PX / 2;
        HardlightVfx.box(p, vc, x0 - h, y0 - h, z0 - h, x1 + h, y1 + h, z1 + h, argb);
    }
}

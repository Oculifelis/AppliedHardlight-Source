package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.BeamStyle;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The one beam every hardlight block draws: network links, the Holo-Core's pylon beams and craft arcs, and the
 * Bridge Projector. Each look is pixel art laid along the beam, one texel per 1/16 block times the scale, with
 * all colors taken from a theme or a single tint. Use: set {@link #camera}, {@link #colors}, then a shape
 * ({@link #line} or {@link #arc}), then {@link #body} into a {@link HardlightVfx#GLOW} consumer and
 * {@link #halo} into a {@link SoftBeam#ADD} consumer. Render thread only.
 *
 * <p>Pieces of one body never overlap, because the translucent pass sorts its quads by distance.
 */
public final class LightBeam {
    private static final double PX = HardlightVfx.PX;
    private static final int ARC_SEGMENTS = 14;
    private static final int MAX_NODES = ARC_SEGMENTS + 1;

    // ------------------------------------------------------------------ pixel art

    /** One rectangle of texels: columns x0 to x1 along the beam, rows y0 to y1 across it. */
    private record Texels(int x0, int x1, int y0, int y1, char color) {}

    private static final int LINES_LENGTH = 48;
    /** The lit run on each channel line comes round every this many texels. */
    private static final int LIGHT_PERIOD = 24;
    private static final List<Texels> LINES = merge(channelLines());

    private static final int RAY_LENGTH = 64;
    private static final List<Texels> RAY = merge(ray());

    private static final int ROD_LENGTH = 16;
    private static final List<Texels> ROD = merge(new String[] {"cccwccccmcccwccc", "vmvvvvvmvvpvvvvv", "ggvggggggvgggggg"});

    /** The run of light behind an item riding the beam. Its last column is at the item. */
    private static final List<Texels> TAIL = merge(new String[] {
            "................", "................", "................", "................", "................",
            "..........dgvmm.", "....dgggvvvmmcc.", "dggvvvmmmcccwww.", "dggvvvmmmcccwww.", "....dgggvvvmmcc.", "..........dgvmm."});

    /** Small square glint where a beam turns at a mirror. */
    private static final List<Texels> GLINT = merge(new String[] {
            "...vv...", "..vccv..", ".vcwwcv.", ".vcwwcv.", "..vccv..", "...vv..."});

    /** Brightness of the halo by row, from the outside to the middle. */
    private static final float[] HALO = {8 / 255f, 16 / 255f, 28 / 255f, 44 / 255f, 64 / 255f, 84 / 255f, 100 / 255f, 108 / 255f};

    /** Two lines that jog together with square corners, like the light traces on an ME Controller. */
    private static String[] channelLines() {
        int n = LINES_LENGTH;
        char[][] g = new char[16][n];
        for (char[] row : g) java.util.Arrays.fill(row, '.');
        for (int x = 0; x < n; x++) {
            int next = (x + 1) % n;
            int a0 = Math.min(jog(x + 2), jog(next + 2)), a1 = Math.max(jog(x + 2), jog(next + 2));
            for (int y = a0; y <= a1; y++) g[y][x] = 'm';
            int b0 = Math.min(jog(x), jog(next)) + 3, b1 = Math.max(jog(x), jog(next)) + 3;
            for (int y = b0; y <= b1; y++) g[y][x] = 'v';
        }
        char[][] out = new char[16][];
        for (int y = 0; y < 16; y++) out[y] = g[y].clone();
        for (int x = 0; x < n; x++) {
            for (int y = 0; y < 16; y++) {
                if (g[y][x] == '.') continue;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        int qx = Math.floorMod(x + dx, n);
                        if (g[y + dy][qx] == '.') out[y + dy][qx] = 'k';
                    }
                }
            }
            for (int y = jog(x + 2); y < jog(x) + 3; y++) {
                if (g[y][x] == '.') out[y][x] = 'k';
            }
        }
        return rows(out);
    }

    private static int jog(int x) {
        int q = x % LINES_LENGTH;
        return q >= 10 && q < 34 ? 5 : 7;
    }

    /** One line of the pair on its own, for places too small for both. Same texels, same colors. */
    private static final int TRACE_LENGTH = 24;

    private static List<Texels> trace(char on) {
        int n = TRACE_LENGTH;
        char[][] g = new char[16][n];
        for (char[] row : g) java.util.Arrays.fill(row, '.');
        for (int x = 0; x < n; x++) {
            int y = x >= 7 && x < 19 ? 7 : 8;
            g[y][x] = on;
            if (x == 7 || x == 18) g[15 - y][x] = on;
        }
        for (int x = 0; x < n; x++) {
            for (int y = 6; y < 10; y++) {
                if (g[y][x] == '.' && (g[y - 1][x] == on || g[y + 1][x] == on)) g[y][x] = 'k';
            }
        }
        return merge(rows(g));
    }

    /** Both lines of the beam, side by side with less dark between them. */
    private static List<Texels> pair() {
        int n = TRACE_LENGTH;
        char[][] g = new char[16][n];
        for (char[] row : g) java.util.Arrays.fill(row, '.');
        for (int x = 0; x < n; x++) {
            int y = x >= 7 && x < 19 ? 6 : 7;
            g[y][x] = 'm';
            g[y + 2][x] = 'v';
            if (x == 7 || x == 18) g[15 - y][x] = 'v';
        }
        for (int y = 6; y < 10; y++) for (int x = 0; x < n; x++) if (g[y][x] == '.') g[y][x] = 'k';
        return merge(rows(g));
    }

    private static final List<Texels> TRACE_LIGHT = trace('m'), TRACE_DEEP = trace('v'), TRACE_PAIR = pair();

    /** A single line of the network beam at its own texel size, into a {@link HardlightVfx#GLOW} consumer. */
    public static void trace(PoseStack.Pose p, VertexConsumer vc, boolean deep, float alpha, double time) {
        trace(p, vc, deep ? TRACE_DEEP : TRACE_LIGHT, alpha, time);
    }

    /** Both lines at the network beam's own texel size. */
    public static void pair(PoseStack.Pose p, VertexConsumer vc, float alpha, double time) {
        trace(p, vc, TRACE_PAIR, alpha, time);
    }

    private static void trace(PoseStack.Pose p, VertexConsumer vc, List<Texels> art, float alpha, double time) {
        if (to - from < 0.01 || alpha <= 0.02f) return;
        faceCamera();
        double phase = time * 0.4, s = PX, offset = startDist / s, whole = Math.floor(phase);
        int step = (int) Math.floorMod((long) whole, (long) LIGHT_PERIOD);
        float fade = (float) (phase - whole);
        for (double base = Math.floor(offset / TRACE_LENGTH) * TRACE_LENGTH - offset; base * s < to; base += TRACE_LENGTH) {
            for (Texels r : art) {
                double v0 = (r.y0 - 8) * s, v1 = (r.y1 - 8) * s;
                for (int x = r.x0; x < r.x1; x++) {
                    int c = color(r.color);
                    if (r.color != 'k') {
                        int q = Math.floorMod(x - step, LIGHT_PERIOD);
                        c = HardlightVfx.mix(lit(r.color, q), lit(r.color, q - 1), fade);
                    }
                    patch(p, vc, (base + x) * s, (base + x + 1) * s, v0, v1, HardlightVfx.rgba(c, alpha * opacity(r.color)));
                }
            }
        }
    }

    /** Color of the beam art by its letter, dark to white: k d g v m c w. */
    public static int tint(char c) {
        return color(c);
    }

    private static String[] ray() {
        String edge = "1111111100011111111110001111110011111111111000111111100111111110";
        int n = RAY_LENGTH;
        char[][] g = new char[16][n];
        for (char[] row : g) java.util.Arrays.fill(row, '.');
        for (int x = 0; x < n; x++) {
            for (int s = -1; s <= 1; s += 2) {
                int c = s < 0 ? 7 : 8;
                int o = s < 0 ? x : (x + 23) % n;
                g[c][x] = (x + (s > 0 ? 5 : 0)) % 16 > 2 ? 'w' : 'c';
                g[c + s][x] = edge.charAt((o + 9) % n) == '1' ? 'm' : 'v';
                g[c + 2 * s][x] = edge.charAt(o) == '1' ? 'g' : 'd';
            }
        }
        return rows(g);
    }

    private static String[] rows(char[][] g) {
        String[] out = new String[g.length];
        for (int i = 0; i < g.length; i++) out[i] = new String(g[i]);
        return out;
    }

    /** Joins texels of one color into rectangles, so a beam needs few quads. */
    private static List<Texels> merge(String[] rows) {
        List<Texels> out = new ArrayList<>();
        int h = rows.length, w = rows[0].length();
        boolean[][] used = new boolean[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                char c = rows[y].charAt(x);
                if (c == '.' || used[y][x]) continue;
                int x1 = x + 1;
                while (x1 < w && !used[y][x1] && rows[y].charAt(x1) == c) x1++;
                int y1 = y + 1;
                grow:
                while (y1 < h) {
                    for (int i = x; i < x1; i++) {
                        if (used[y1][i] || rows[y1].charAt(i) != c) break grow;
                    }
                    y1++;
                }
                for (int j = y; j < y1; j++) java.util.Arrays.fill(used[j], x, x1, true);
                out.add(new Texels(x, x1, y, y1, c));
            }
        }
        return List.copyOf(out);
    }

    // ------------------------------------------------------------------ state of the beam being drawn

    private static double camX, camY, camZ;
    private static int dark, deep, glow, line, light, pale, spark;

    private static final double[] POS = new double[MAX_NODES * 3];
    private static final double[] CUM = new double[MAX_NODES];
    /** Direction along the beam at each node. */
    private static final double[] DIR = new double[MAX_NODES * 3];
    /** What one unit across the beam means at each node. */
    private static final double[] ACROSS = new double[MAX_NODES * 3];
    /** Shift of the face being drawn from the middle of the beam. */
    private static final double[] OUT = new double[MAX_NODES * 3];
    private static final double[] SCRATCH = new double[6];
    private static final boolean[] HIDDEN = new boolean[MAX_NODES];
    private static int nodes;
    private static double from, to, startDist;

    private LightBeam() {}

    public static BeamStyle style() {
        // Guide pages can be open before a world, and with it the server config, is there.
        return AHConfig.SERVER_SPEC.isLoaded() ? AHConfig.BEAM_STYLE.get() : BeamStyle.CHANNEL_LINES;
    }

    /**
     * Camera for a beam drawn by a block entity, whose pose starts at the corner of its block. Call it inside the
     * geometry callback. {@link BridgeTiles#NO_CAMERA} as x means a guide scene.
     */
    public static void camera(double x, double y, double z, PoseStack.Pose p) {
        if (!Double.isNaN(x)) {
            camera(x, y, z);
            return;
        }
        // A guide scene has a flat camera of its own, so only the direction toward the viewer counts.
        Vector3f toViewer = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(p.pose()).invert()
                .transformDirection(new Vector3f(0, 0, 1)).normalize(1000.0f);
        camera(toViewer.x, toViewer.y, toViewer.z);
    }

    /** The camera's x relative to a block entity's corner, or {@link BridgeTiles#NO_CAMERA} outside the player's world. */
    public static double cameraX(BlockEntity be, Vec3 camera) {
        return be.getLevel() == Minecraft.getInstance().level ? camera.x - be.getBlockPos().getX() : BridgeTiles.NO_CAMERA;
    }

    /** Camera position in the space the beam is drawn in. */
    public static void camera(double x, double y, double z) {
        camX = x; camY = y; camZ = z;
    }

    public static void colors(HardlightTheme theme) {
        ramp(theme.glowColor(), theme.coreColor(), theme.packetTrailColor());
    }

    /** Colors made from a single tint. */
    public static void colors(int tint) {
        ramp(tint, HardlightVfx.whiten(tint, 0.88f), HardlightVfx.whiten(tint, 0.3f));
    }

    private static void ramp(int glowColor, int core, int trail) {
        dark = HardlightVfx.mix(0, glowColor, 0.25f);
        deep = HardlightVfx.mix(0, glowColor, 0.52f);
        glow = HardlightVfx.mix(0, glowColor, 0.86f);
        line = HardlightVfx.mix(glowColor, trail, 0.4f);
        // The core color is close to white. Its own hue, made stronger, colors the lighter line.
        int hue = strengthen(core);
        light = HardlightVfx.mix(hue, glowColor, 0.4f);
        pale = HardlightVfx.mix(light, core, 0.7f);
        spark = HardlightVfx.whiten(trail, 0.35f);
    }

    private static int strengthen(int rgb) {
        int r = Math.max(0, 255 - (255 - ((rgb >> 16) & 0xFF)) * 4);
        int g = Math.max(0, 255 - (255 - ((rgb >> 8) & 0xFF)) * 4);
        int b = Math.max(0, 255 - (255 - (rgb & 0xFF)) * 4);
        return (r << 16) | (g << 8) | b;
    }

    private static int color(char c) {
        return switch (c) {
            case 'k' -> dark;
            case 'd' -> deep;
            case 'g' -> glow;
            case 'v' -> line;
            case 'm' -> light;
            case 'c' -> pale;
            case 'p' -> spark;
            default -> 0xFFFFFF;
        };
    }

    private static float opacity(char c) {
        return switch (c) {
            case 'k' -> 0.67f;
            case 'd' -> 0.88f;
            case 'g' -> 0.94f;
            default -> 1.0f;
        };
    }

    // ------------------------------------------------------------------ shapes

    /** Straight beam. {@code start} is the distance of its first end along the whole path, so the pattern runs on. */
    public static void line(double ax, double ay, double az, double bx, double by, double bz, double start) {
        nodes = 2;
        set(0, ax, ay, az);
        set(1, bx, by, bz);
        measure(start);
    }

    /** Curved beam that rises by {@code height} on the way, without its last {@code cut} blocks. */
    public static void arc(double ax, double ay, double az, double bx, double by, double bz, double height, double cut) {
        double mx = (ax + bx) * 0.5, my = (ay + by) * 0.5 + height, mz = (az + bz) * 0.5;
        nodes = MAX_NODES;
        for (int i = 0; i < nodes; i++) {
            double t = (double) i / ARC_SEGMENTS, u = 1.0 - t;
            set(i, ax * u * u + mx * 2 * u * t + bx * t * t,
                    ay * u * u + my * 2 * u * t + by * t * t,
                    az * u * u + mz * 2 * u * t + bz * t * t);
        }
        measure(0.0);
        to = Math.max(0.0, to - cut);
    }

    private static void set(int i, double x, double y, double z) {
        POS[i * 3] = x; POS[i * 3 + 1] = y; POS[i * 3 + 2] = z;
    }

    private static void measure(double start) {
        HardlightVfx.cumulate(POS, nodes, CUM);
        from = 0.0;
        to = CUM[nodes - 1];
        startDist = start;
        for (int i = 0; i < nodes; i++) {
            int a = Math.max(0, i - 1) * 3, b = Math.min(nodes - 1, i + 1) * 3;
            double x = POS[b] - POS[a], y = POS[b + 1] - POS[a + 1], z = POS[b + 2] - POS[a + 2];
            double l = Math.sqrt(x * x + y * y + z * z);
            if (l < 1.0e-6) { x = 0; y = 1; z = 0; l = 1; }
            DIR[i * 3] = x / l; DIR[i * 3 + 1] = y / l; DIR[i * 3 + 2] = z / l;
        }
    }

    /** Lays the art flat toward the camera. One straight piece is one flat strip, however long it is. */
    private static void faceCamera() {
        double lx = 0, ly = 0, lz = 0;
        for (int i = 0; i < nodes; i++) {
            int k = i * 3;
            double vx = camX - POS[k], vy = camY - POS[k + 1], vz = camZ - POS[k + 2];
            double x = DIR[k + 1] * vz - DIR[k + 2] * vy;
            double y = DIR[k + 2] * vx - DIR[k] * vz;
            double z = DIR[k] * vy - DIR[k + 1] * vx;
            double l = Math.sqrt(x * x + y * y + z * z);
            if (l < 1.0e-5) {
                if (i == 0) { basis(k); lx = SCRATCH[0]; ly = SCRATCH[1]; lz = SCRATCH[2]; }
            } else {
                // never let a curve twist over between two nodes
                double s = i > 0 && x * lx + y * ly + z * lz < 0 ? -1.0 / l : 1.0 / l;
                lx = x * s; ly = y * s; lz = z * s;
            }
            ACROSS[k] = lx; ACROSS[k + 1] = ly; ACROSS[k + 2] = lz;
            OUT[k] = 0; OUT[k + 1] = 0; OUT[k + 2] = 0;
            HIDDEN[i] = false;
        }
    }

    /** Side and up directions of a square rod at a node, written to SCRATCH. */
    private static void basis(int k) {
        double dx = DIR[k], dy = DIR[k + 1], dz = DIR[k + 2];
        double rx = -dz, ry = 0, rz = dx;
        double l = Math.sqrt(rx * rx + rz * rz);
        if (l < 0.05) { rx = 1; rz = 0; l = 1; }
        rx /= l; rz /= l;
        SCRATCH[0] = rx; SCRATCH[1] = ry; SCRATCH[2] = rz;
        SCRATCH[3] = ry * dz - rz * dy; SCRATCH[4] = rz * dx - rx * dz; SCRATCH[5] = rx * dy - ry * dx;
    }

    /** Fills a rectangle given in blocks along and across the beam, split where the beam bends. */
    private static void patch(PoseStack.Pose p, VertexConsumer vc, double u0, double u1, double v0, double v1, int argb) {
        if (u0 < from) u0 = from;
        if (u1 > to) u1 = to;
        for (int i = 0; i < nodes - 1; i++) {
            double a = Math.max(u0, CUM[i]), b = Math.min(u1, CUM[i + 1]);
            if (b - a < 1.0e-5 || HIDDEN[i]) continue;
            double len = CUM[i + 1] - CUM[i];
            double s = (a - CUM[i]) / len, t = (b - CUM[i]) / len;
            int k = i * 3, n = k + 3;
            HardlightVfx.quad(p, vc,
                    at(k, n, 0, s, v0), at(k, n, 1, s, v0), at(k, n, 2, s, v0),
                    at(k, n, 0, s, v1), at(k, n, 1, s, v1), at(k, n, 2, s, v1),
                    at(k, n, 0, t, v1), at(k, n, 1, t, v1), at(k, n, 2, t, v1),
                    at(k, n, 0, t, v0), at(k, n, 1, t, v0), at(k, n, 2, t, v0), argb);
        }
    }

    private static double at(int k, int n, int axis, double t, double v) {
        double a = POS[k + axis] + OUT[k + axis] + ACROSS[k + axis] * v;
        double b = POS[n + axis] + OUT[n + axis] + ACROSS[n + axis] * v;
        return a + (b - a) * t;
    }

    // ------------------------------------------------------------------ looks

    /**
     * The beam itself, into a {@link HardlightVfx#GLOW} consumer.
     *
     * @param scale size of one texel compared to a block's own; 1 on network links
     * @param time  ticks, times the scanline speed of the theme
     */
    public static void body(PoseStack.Pose p, VertexConsumer vc, double scale, float alpha, double time) {
        if (to - from < 0.01 || alpha <= 0.02f) return;
        switch (style()) {
            case CLEAN_RAY -> {
                faceCamera();
                repeat(p, vc, RAY, RAY_LENGTH, 8, scale, alpha, 1.0f, time * 0.8);
            }
            case HARDLIGHT_BLADE -> rod(p, vc, scale, alpha, time * 0.3);
            default -> {
                faceCamera();
                channelLines(p, vc, scale, alpha, time * 0.4);
            }
        }
    }

    /** The lines hold still. Only the lit runs move, one texel at a time, each step faded into the next. */
    private static void channelLines(PoseStack.Pose p, VertexConsumer vc, double scale, float alpha, double phase) {
        double s = PX * scale;
        double offset = startDist / s;
        double whole = Math.floor(phase);
        int step = (int) Math.floorMod((long) whole, (long) LIGHT_PERIOD);
        float fade = (float) (phase - whole);
        for (double base = Math.floor(offset / LINES_LENGTH) * LINES_LENGTH - offset; base * s < to; base += LINES_LENGTH) {
            for (Texels r : LINES) {
                double v0 = (r.y0 - 8) * s, v1 = (r.y1 - 8) * s;
                int plain = HardlightVfx.rgba(color(r.color), alpha * opacity(r.color));
                if (r.color == 'k') {
                    patch(p, vc, (base + r.x0) * s, (base + r.x1) * s, v0, v1, plain);
                    continue;
                }
                int first = r.color == 'm' ? 3 : 14; // the lit texels of this line, plus one for the fade
                int x = r.x0;
                while (x < r.x1) {
                    int q = Math.floorMod(x - step - first, LIGHT_PERIOD);
                    if (q > 5) {
                        int next = Math.min(r.x1, x + LIGHT_PERIOD - q);
                        patch(p, vc, (base + x) * s, (base + next) * s, v0, v1, plain);
                        x = next;
                    } else {
                        int c = HardlightVfx.mix(lit(r.color, q), lit(r.color, q - 1), fade);
                        patch(p, vc, (base + x) * s, (base + x + 1) * s, v0, v1, HardlightVfx.rgba(c, alpha));
                        x++;
                    }
                }
            }
        }
    }

    /** Color of texel {@code q} of the lit run on a line. */
    private static int lit(char line, int q) {
        if (q < 0 || q > 4) return color(line);
        return color((line == 'm' ? "cccww" : "mmmcp").charAt(q));
    }

    private static void repeat(PoseStack.Pose p, VertexConsumer vc, List<Texels> art, int length, double middle,
                               double scale, float alpha, float shade, double scroll) {
        double s = PX * scale;
        double offset = startDist / s - scroll;
        for (double base = Math.floor(offset / length) * length - offset; base * s < to; base += length) {
            stamp(p, vc, art, base, middle, s, alpha, shade);
        }
    }

    private static void stamp(PoseStack.Pose p, VertexConsumer vc, List<Texels> art, double base, double middle,
                              double s, float alpha, float shade) {
        for (Texels r : art) {
            int c = HardlightVfx.mix(0, color(r.color), shade);
            patch(p, vc, (base + r.x0) * s, (base + r.x1) * s, (r.y0 - middle) * s, (r.y1 - middle) * s,
                    HardlightVfx.rgba(c, alpha * opacity(r.color)));
        }
    }

    /** Solid square bar, 3 texels thick: top brightest, bottom darkest, only the faces the camera can see. */
    private static void rod(PoseStack.Pose p, VertexConsumer vc, double scale, float alpha, double scroll) {
        double half = PX * 1.5 * scale;
        for (int face = 0; face < 4; face++) {
            for (int i = 0; i < nodes; i++) {
                int k = i * 3;
                basis(k);
                for (int a = 0; a < 3; a++) {
                    double r = SCRATCH[a], u = SCRATCH[3 + a];
                    double n = face == 0 ? u : face == 1 ? -u : face == 2 ? r : -r;
                    OUT[k + a] = n * half;
                    ACROSS[k + a] = face < 2 ? r : -u;
                }
            }
            boolean any = false;
            for (int i = 0; i < nodes - 1; i++) {
                int k = i * 3;
                double facing = (camX - POS[k] - OUT[k]) * OUT[k] + (camY - POS[k + 1] - OUT[k + 1]) * OUT[k + 1]
                        + (camZ - POS[k + 2] - OUT[k + 2]) * OUT[k + 2];
                HIDDEN[i] = facing <= 0;
                any |= !HIDDEN[i];
            }
            if (any) repeat(p, vc, ROD, ROD_LENGTH, 1.5, scale, alpha, face == 0 ? 1.0f : face == 1 ? 0.72f : 0.9f, scroll);
        }
    }

    /** Light around the beam, into a {@link SoftBeam#ADD} consumer. The strip under the body itself stays dim. */
    public static void halo(PoseStack.Pose p, VertexConsumer add, double scale, float alpha) {
        if (to - from < 0.01 || alpha <= 0.02f) return;
        float strength;
        int covered;
        switch (style()) {
            case CLEAN_RAY -> { strength = 0.60f; covered = 3; }
            case HARDLIGHT_BLADE -> { strength = 0.40f; covered = 2; }
            default -> { strength = 0.42f; covered = 4; }
        }
        strength *= alpha * AHConfig.BEAM_BLOOM_INTENSITY.get().floatValue();
        faceCamera();
        double s = PX * scale;
        for (int row = 0; row < 8; row++) {
            int c = additive(glow, HALO[row] * strength * (row >= 8 - covered ? 0.33f : 1.0f));
            if (c == 0xFF000000) continue;
            patch(p, add, from, to, (row - 8) * s, (row - 7) * s, c);
            patch(p, add, from, to, (7 - row) * s, (8 - row) * s, c);
        }
    }

    /** Light trail behind an item at {@code dist} blocks along the whole path, into a {@link SoftBeam#ADD} consumer. */
    public static void tail(PoseStack.Pose p, VertexConsumer add, double dist, float alpha) {
        double end = (dist - startDist) / PX;
        if (end * PX <= from || (end - 16) * PX >= to) return;
        faceCamera();
        for (Texels r : TAIL) {
            patch(p, add, (end - 16 + r.x0) * PX, (end - 16 + r.x1) * PX, (r.y0 - 8) * PX, (r.y1 - 8) * PX,
                    additive(color(r.color), alpha * 0.8f));
        }
    }

    /** Square glint that covers the bend at a mirror, turned to the camera, into a {@link SoftBeam#ADD} consumer. */
    public static void glint(PoseStack.Pose p, VertexConsumer add, double x, double y, double z, float alpha) {
        double fx = camX - x, fy = camY - y, fz = camZ - z;
        double l = Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (l < 0.3) return;
        fx /= l; fy /= l; fz /= l;
        // a short beam across the view keeps this on the same art path as everything else
        double rx = -fz, rz = fx, h = Math.sqrt(rx * rx + rz * rz);
        if (h < 1.0e-3) { rx = 1; rz = 0; h = 1; }
        rx /= h; rz /= h;
        double half = 4 * PX, pull = Math.min(0.1, l * 0.5);
        x += fx * pull; y += fy * pull; z += fz * pull;
        line(x - rx * half, y, z - rz * half, x + rx * half, y, z + rz * half, 0.0);
        faceCamera();
        for (Texels r : GLINT) {
            patch(p, add, r.x0 * PX, r.x1 * PX, (r.y0 - 3) * PX, (r.y1 - 3) * PX, additive(color(r.color), alpha * 0.7f));
        }
    }

    /**
     * Light on the front of an emitter: a square glow in the recess, the lit lens and the inner texel of each fin.
     * The emitter fills the block whose corner is (bx, by, bz) and looks along (fx, fy, fz).
     */
    public static void emitterFace(PoseStack.Pose p, VertexConsumer vc, double bx, double by, double bz,
                                   int fx, int fy, int fz, float alpha) {
        double cx = bx + 0.5, cy = by + 0.5, cz = bz + 0.5;
        // right and up on the face
        double rx = fy != 0 ? 1 : -fz, rz = fy != 0 ? 0 : fx;
        double ux = 0, uy = fy != 0 ? 0 : 1, uz = fy != 0 ? 1 : 0;
        double[] b = {rx, 0, rz, ux, uy, uz};
        double glowZ = 5.06 * PX, lensZ = 5.58 * PX, finZ = 7.56 * PX;
        double gx = cx + fx * glowZ, gy = cy + fy * glowZ, gz = cz + fz * glowZ;
        ring(p, vc, gx, gy, gz, b, 2, HardlightVfx.rgba(line, alpha * 0.75f));
        ring(p, vc, gx, gy, gz, b, 3, HardlightVfx.rgba(line, alpha * 0.59f));
        ring(p, vc, gx, gy, gz, b, 4, HardlightVfx.rgba(glow, alpha * 0.41f));
        ring(p, vc, gx, gy, gz, b, 5, HardlightVfx.rgba(glow, alpha * 0.24f));

        double lx = cx + fx * lensZ, ly = cy + fy * lensZ, lz = cz + fz * lensZ;
        rect(p, vc, lx, ly, lz, b, -1, -1, 1, 1, HardlightVfx.rgba(0xFFFFFF, alpha));
        int side = HardlightVfx.rgba(light, alpha), corner = HardlightVfx.rgba(line, alpha);
        for (int s = -1; s <= 1; s += 2) {
            double a0 = s < 0 ? -2 : 1, a1 = a0 + 1;
            rect(p, vc, lx, ly, lz, b, a0, -1, a1, 1, side);
            rect(p, vc, lx, ly, lz, b, -1, a0, 1, a1, side);
            rect(p, vc, lx, ly, lz, b, a0, -2, a1, -1, corner);
            rect(p, vc, lx, ly, lz, b, a0, 1, a1, 2, corner);
        }

        double tx = cx + fx * finZ, ty = cy + fy * finZ, tz = cz + fz * finZ;
        double d = Math.sqrt(0.5);
        double[] diagonal = {(rx + ux) * d, uy * d, (rz + uz) * d, (ux - rx) * d, uy * d, (uz - rz) * d};
        int tip = HardlightVfx.rgba(pale, alpha);
        rect(p, vc, tx, ty, tz, diagonal, 3, -0.5, 4, 0.5, tip);
        rect(p, vc, tx, ty, tz, diagonal, -4, -0.5, -3, 0.5, tip);
        rect(p, vc, tx, ty, tz, diagonal, -0.5, 3, 0.5, 4, tip);
        rect(p, vc, tx, ty, tz, diagonal, -0.5, -4, 0.5, -3, tip);
    }

    private static void ring(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z, double[] b, int r, int argb) {
        rect(p, vc, x, y, z, b, -r - 1, r, r + 1, r + 1, argb);
        rect(p, vc, x, y, z, b, -r - 1, -r - 1, r + 1, -r, argb);
        rect(p, vc, x, y, z, b, -r - 1, -r, -r, r, argb);
        rect(p, vc, x, y, z, b, r, -r, r + 1, r, argb);
    }

    /** Rectangle in texels on the plane through (x, y, z) spanned by the two directions in {@code b}. */
    private static void rect(PoseStack.Pose p, VertexConsumer vc, double x, double y, double z, double[] b,
                             double a0, double b0, double a1, double b1, int argb) {
        a0 *= PX; a1 *= PX; b0 *= PX; b1 *= PX;
        HardlightVfx.quad(p, vc,
                x + b[0] * a0 + b[3] * b0, y + b[1] * a0 + b[4] * b0, z + b[2] * a0 + b[5] * b0,
                x + b[0] * a1 + b[3] * b0, y + b[1] * a1 + b[4] * b0, z + b[2] * a1 + b[5] * b0,
                x + b[0] * a1 + b[3] * b1, y + b[1] * a1 + b[4] * b1, z + b[2] * a1 + b[5] * b1,
                x + b[0] * a0 + b[3] * b1, y + b[1] * a0 + b[4] * b1, z + b[2] * a0 + b[5] * b1, argb);
    }

    /** Light on the ground under a level beam: a strip one block wide from (x0, z0) to (x1, z1) at height y. */
    public static void floor(PoseStack.Pose p, VertexConsumer add, double x0, double z0, double x1, double z1, double y,
                             float alpha) {
        boolean alongX = Math.abs(x1 - x0) > Math.abs(z1 - z0);
        y += 0.01;
        for (int row = 0; row < 8; row++) {
            int c = additive(glow, HALO[row] * alpha);
            for (int s = -1; s <= 1; s += 2) {
                double v0 = s * (8 - row) * PX, v1 = s * (7 - row) * PX;
                if (alongX) {
                    HardlightVfx.quad(p, add, x0, y, z0 + v0, x1, y, z0 + v0, x1, y, z0 + v1, x0, y, z0 + v1, c);
                } else {
                    HardlightVfx.quad(p, add, x0 + v0, y, z0, x0 + v0, y, z1, x0 + v1, y, z1, x0 + v1, y, z0, c);
                }
            }
        }
    }

    /** The additive pass takes its strength from the color, not from the opacity. */
    private static int additive(int rgb, float strength) {
        return 0xFF000000 | HardlightVfx.mix(0, rgb, Math.min(1.0f, Math.max(0.0f, strength)));
    }
}

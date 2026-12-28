package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** The model of a display stack, caught once and drawn in parts, so an item can be built up piece by piece. */
public final class ItemPieces {
    /** Which texel-sized cells of the item are there. */
    @FunctionalInterface
    public interface Cells { boolean has(int cell); }

    private static final double CELL = HardlightVfx.PX, EPS = 1.0e-4;

    private static final class V {
        double x, y, z;
        float u, v, u3, v3, nx, ny, nz;
        int color = -1, overlay, light;

        V copy() {
            V o = new V();
            o.x = x; o.y = y; o.z = z; o.u = u; o.v = v; o.u3 = u3; o.v3 = v3; o.nx = nx; o.ny = ny; o.nz = nz;
            o.color = color; o.overlay = overlay; o.light = light;
            return o;
        }
    }

    private static final class Catcher implements VertexConsumer {
        final List<V> out = new ArrayList<>();
        private V now = new V();

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            now = new V();
            now.x = x; now.y = y; now.z = z;
            out.add(now);
            return this;
        }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { now.color = a << 24 | r << 16 | g << 8 | b; return this; }
        @Override public VertexConsumer setUv(float u, float v) { now.u = u; now.v = v; return this; }
        @Override public VertexConsumer setUv1(int u, int v) { now.overlay = u & 0xFFFF | v << 16; return this; }
        @Override public VertexConsumer setUv2(int u, int v) { now.light = u & 0xFFFF | v << 16; return this; }
        @Override public VertexConsumer setUv3(float u, float v) { now.u3 = u; now.v3 = v; return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { now.nx = x; now.ny = y; now.nz = z; return this; }
        @Override public VertexConsumer setColor(int argb) { now.color = argb; return this; }
        @Override public VertexConsumer setLineWidth(float width) { return this; }
    }

    /** Takes in what an item would draw. Text, shadows and other extras are left out. */
    private final class Submits implements SubmitNodeCollector {
        private Catcher at(RenderType type) { return layers.computeIfAbsent(type, k -> new Catcher()); }

        @Override public OrderedSubmitNodeCollector order(int order) { return this; }

        @Override
        public void submitItem(PoseStack pose, ItemDisplayContext context, int light, int overlay, int outline, int[] tints,
                               ItemQuads quads, ItemStackRenderState.FoilType foil) {
            QuadInstance look = new QuadInstance();
            look.setLightCoords(light);
            look.setOverlayCoords(overlay);
            for (BakedQuad quad : quads.all()) {
                BakedQuad.MaterialInfo material = quad.materialInfo();
                int tint = material.tintIndex();
                look.setColor(material.isTinted() && tint < tints.length ? tints[tint] : -1);
                switch (foil) {
                    case NONE -> at(material.itemRenderType()).putBakedQuad(pose.last(), quad, look);
                    case STANDARD -> at(material.itemGlintRenderType()).putBakedQuad(pose.last(), quad, look);
                    case SPECIAL -> at(material.itemGlintSpecialRenderType()).putBakedQuadWithGlint(pose.last(), quad, look, pose.last());
                }
            }
        }

        @Override
        public void submitCustomGeometry(PoseStack pose, RenderType type, CustomGeometryRenderer renderer) {
            renderer.render(pose.last(), at(type));
        }

        @Override
        public <S> void submitModel(Model<? super S> model, S state, PoseStack pose, RenderType type, int light, int overlay, int tint,
                                    @Nullable UvMapping uv, int outline) {
            model.setupAnim(state);
            model.renderToBuffer(pose, uv == null ? at(type) : uv.wrap(at(type)), light, overlay, tint);
        }

        @Override public void submitShadow(PoseStack pose, float radius, List<EntityRenderState.ShadowPiece> pieces) {}
        @Override public void submitNameTag(PoseStack pose, @Nullable Vec3 at, int offset, Component name, boolean seeThrough, int light,
                                            CameraRenderState camera) {}
        @Override public void submitText(PoseStack pose, float x, float y, FormattedCharSequence text, boolean shadow, Font.DisplayMode mode,
                                         int light, int color, int background, int outline) {}
        @Override public void submitTextBackground(PoseStack pose, float x0, float y0, float x1, float y1, int color, Font.DisplayMode mode,
                                                   int light) {}
        @Override public void submitFlame(PoseStack pose, EntityRenderState state, Quaternionf rotation) {}
        @Override public void submitLeash(PoseStack pose, EntityRenderState.LeashState leash) {}
        @Override public <S> void submitCrumblingOverlay(Model<? super S> model, S state, PoseStack pose, RenderType type, int light,
                                                         int overlay, int tint, ModelFeatureRenderer.CrumblingOverlay crumbling) {}
        @Override public void submitMovingBlock(PoseStack pose, MovingBlockRenderState block, int outline) {}
        @Override public void submitBlockModel(PoseStack pose, RenderType type, List<BlockStateModelPart> parts, int[] tints, int light,
                                               int overlay, int outline) {}
        @Override public void submitBreakingBlockModel(PoseStack pose, List<BlockStateModelPart> parts, int progress, boolean translucent) {}
        @Override public void submitShapeOutline(PoseStack pose, VoxelShape shape, RenderType type, int color, float width,
                                                 boolean afterTerrain) {}
        @Override public void submitQuadParticleGroup(QuadParticleRenderState particles) {}
        @Override public void submitGizmoPrimitives(DrawableGizmoPrimitives.Group group, CameraRenderState camera, boolean onTop) {}
    }

    private record Part(int cell, List<V> poly) {}

    private final Map<RenderType, List<Part>> parts = new LinkedHashMap<>();
    private boolean[] filled;
    private final Map<RenderType, Catcher> layers = new LinkedHashMap<>();
    /** Half the size of the item's box in blocks. */
    public double hx, hy, hz;
    public int nx, ny, nz;

    /** @param size blocks along the longest side of the finished item */
    public ItemPieces(KeyRender.Slot shown, double size) {
        KeyRender.submit(shown, new PoseStack(), new Submits());
        layers.keySet().removeIf(t -> t.primitiveTopology() != PrimitiveTopology.QUADS);
        double[] lo = {9, 9, 9}, hi = {-9, -9, -9};
        for (Catcher c : layers.values()) {
            for (V v : c.out) {
                lo[0] = Math.min(lo[0], v.x); lo[1] = Math.min(lo[1], v.y); lo[2] = Math.min(lo[2], v.z);
                hi[0] = Math.max(hi[0], v.x); hi[1] = Math.max(hi[1], v.y); hi[2] = Math.max(hi[2], v.z);
            }
        }
        double longest = Math.max(1.0e-3, Math.max(hi[0] - lo[0], Math.max(hi[1] - lo[1], hi[2] - lo[2])));
        double k = size / longest;
        hx = Math.max(0, hi[0] - lo[0]) * k / 2; hy = Math.max(0, hi[1] - lo[1]) * k / 2; hz = Math.max(0, hi[2] - lo[2]) * k / 2;
        for (Catcher c : layers.values()) {
            for (V v : c.out) {
                v.x = (v.x - (lo[0] + hi[0]) / 2) * k; v.y = (v.y - (lo[1] + hi[1]) / 2) * k; v.z = (v.z - (lo[2] + hi[2]) / 2) * k;
            }
        }
        nx = count(hx); ny = count(hy); nz = count(hz);
        split();
    }

    private static int count(double half) { return Math.max(1, (int) Math.ceil(half * 2 / CELL - 0.01)); }

    /** Texel-sized cells of the item's box, counted from its low corner. */
    public int count() { return nx * ny * nz; }
    public boolean filled(int c) { return filled[c]; }
    /** No part of the model can be drawn in pieces. */
    public boolean empty() { return parts.isEmpty(); }

    /** Middle of a cell, from the middle of the item. */
    public double cellX(int c) { return -hx + (c / (ny * nz) + 0.5) * CELL; }
    public double cellY(int c) { return -hy + (row(c) + 0.5) * CELL; }
    public double cellZ(int c) { return -hz + (c % nz + 0.5) * CELL; }
    public int row(int c) { return c / nz % ny; }

    /** Cuts every face along the cells once, so a frame only has to draw the pieces. */
    private void split() {
        filled = new boolean[count()];
        for (Map.Entry<RenderType, Catcher> e : layers.entrySet()) {
            List<Part> out = new ArrayList<>();
            List<V> l = e.getValue().out;
            for (int q = 0; q + 3 < l.size(); q += 4) {
                List<V> quad = l.subList(q, q + 4);
                int[] r = range(l, q);
                for (int i = r[0]; i <= r[1]; i++) for (int j = r[2]; j <= r[3]; j++) for (int k = r[4]; k <= r[5]; k++) {
                    List<V> part = quad;
                    if (r[0] != r[1]) part = slab(part, 0, i * CELL - hx, (i + 1) * CELL - hx);
                    if (r[2] != r[3]) part = slab(part, 1, j * CELL - hy, (j + 1) * CELL - hy);
                    if (r[4] != r[5]) part = slab(part, 2, k * CELL - hz, (k + 1) * CELL - hz);
                    if (part.size() < 3) continue;
                    int c = (i * ny + j) * nz + k;
                    filled[c] = true;
                    out.add(new Part(c, part));
                }
            }
            if (!out.isEmpty()) parts.put(e.getKey(), out);
        }
    }

    private int[] range(List<V> l, int q) {
        double[] lo = {9, 9, 9}, hi = {-9, -9, -9};
        for (int i = q; i < q + 4; i++) {
            V v = l.get(i);
            lo[0] = Math.min(lo[0], v.x); lo[1] = Math.min(lo[1], v.y); lo[2] = Math.min(lo[2], v.z);
            hi[0] = Math.max(hi[0], v.x); hi[1] = Math.max(hi[1], v.y); hi[2] = Math.max(hi[2], v.z);
        }
        int[] r = new int[6];
        double[] h = {hx, hy, hz};
        int[] n = {nx, ny, nz};
        for (int a = 0; a < 3; a++) {
            int i0 = (int) Math.floor((lo[a] + h[a] + EPS) / CELL), i1 = (int) Math.floor((hi[a] + h[a] - EPS) / CELL);
            r[a * 2] = Math.max(0, Math.min(n[a] - 1, i0));
            r[a * 2 + 1] = Math.max(r[a * 2], Math.min(n[a] - 1, i1));
        }
        return r;
    }

    /** Draws the cells {@code cells} has. */
    public void cells(PoseStack pose, SubmitNodeCollector out, double x, double y, double z, Cells cells) {
        parts.forEach((type, list) -> out.submitCustomGeometry(pose, type, (p, vc) -> {
            for (Part part : list) if (cells.has(part.cell())) put(p, vc, part.poly(), x, y, z, 0, 1);
        }));
    }

    /** Draws the whole item. */
    public void all(PoseStack pose, SubmitNodeCollector out, double x, double y, double z, double yaw, double scale) {
        layers.forEach((type, caught) -> out.submitCustomGeometry(pose, type, (p, vc) -> {
            List<V> l = caught.out;
            for (int q = 0; q + 3 < l.size(); q += 4) put(p, vc, l.subList(q, q + 4), x, y, z, yaw, scale);
        }));
    }

    private static List<V> slab(List<V> in, int axis, double lo, double hi) {
        double a = axis == 0 ? 1 : 0, b = axis == 1 ? 1 : 0, c = axis == 2 ? 1 : 0;
        return half(half(in, a, b, c, hi), -a, -b, -c, -lo);
    }

    /** Keeps the side of a plane where a*x + b*y + c*z is at most d. */
    private static List<V> half(List<V> in, double a, double b, double c, double d) {
        int n = in.size();
        boolean cut = false;
        for (V v : in) cut |= a * v.x + b * v.y + c * v.z > d + 1.0e-7;
        if (!cut) return in;
        List<V> out = new ArrayList<>(n + 1);
        for (int i = 0; i < n; i++) {
            V v = in.get(i), w = in.get((i + 1) % n);
            double dv = a * v.x + b * v.y + c * v.z - d, dw = a * w.x + b * w.y + c * w.z - d;
            if (dv <= 0) out.add(v);
            if (dv < 0 && dw > 0 || dv > 0 && dw < 0) {
                double t = dv / (dv - dw);
                V m = v.copy();
                m.x += (w.x - v.x) * t; m.y += (w.y - v.y) * t; m.z += (w.z - v.z) * t;
                m.u += (float) ((w.u - v.u) * t); m.v += (float) ((w.v - v.v) * t);
                m.u3 += (float) ((w.u3 - v.u3) * t); m.v3 += (float) ((w.v3 - v.v3) * t);
                out.add(m);
            }
        }
        return out;
    }

    private static void put(PoseStack.Pose p, VertexConsumer vc, List<V> poly, double x, double y, double z, double yaw, double scale) {
        int n = poly.size();
        if (n < 3) return;
        double c = Math.cos(yaw) * scale, s = Math.sin(yaw) * scale;
        for (int i = 1; i + 1 < n; i += 2) {
            vertex(p, vc, poly.get(0), x, y, z, c, s, scale);
            vertex(p, vc, poly.get(i), x, y, z, c, s, scale);
            vertex(p, vc, poly.get(i + 1), x, y, z, c, s, scale);
            vertex(p, vc, poly.get(Math.min(n - 1, i + 2)), x, y, z, c, s, scale);
        }
    }

    private static void vertex(PoseStack.Pose p, VertexConsumer vc, V v, double x, double y, double z, double c, double s, double scale) {
        Vector3f at = p.pose().transformPosition((float) (x + v.x * c + v.z * s), (float) (y + v.y * scale), (float) (z - v.x * s + v.z * c), new Vector3f());
        double k = 1.0 / Math.max(1.0e-6, scale);
        Vector3f n = p.transformNormal((float) ((v.nx * c + v.nz * s) * k), v.ny, (float) ((-v.nx * s + v.nz * c) * k), new Vector3f());
        vc.addVertex(at.x, at.y, at.z, v.color, v.u, v.v, v.overlay, v.light, n.x, n.y, n.z);
        vc.setUv3(v.u3, v.v3);
    }
}

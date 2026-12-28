package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Passes on only the parts of glowing quads that are at least half opaque, for the depth pass. The game's shader cuts by
 * the texture alone and knows nothing of vertex colors, so a fading quad is cut here. Call {@link #finish} at the end.
 */
final class BrightParts implements VertexConsumer {
    private static final float CUT = TileLight.LINE_ALPHA * 255;

    private final VertexConsumer out;
    /** Position and alpha of the current quad's corners, and of the part kept from it. */
    private final float[][] quad = new float[4][4];
    private final float[][] kept = new float[8][4];
    private int corners;

    BrightParts(VertexConsumer out) {
        this.out = out;
    }

    void finish() {
        finishQuad();
    }

    private void flush() {
        int n = 0;
        for (int i = 0; i < 4; i++) {
            float[] a = quad[i], b = quad[(i + 1) & 3];
            if (a[3] >= CUT) System.arraycopy(a, 0, kept[n++], 0, 4);
            if ((a[3] >= CUT) != (b[3] >= CUT)) {
                float t = (CUT - a[3]) / (b[3] - a[3]);
                float[] k = kept[n++];
                for (int c = 0; c < 4; c++) k[c] = a[c] + (b[c] - a[c]) * t;
            }
        }
        for (int i = 1; i + 1 < n; i += 2) {
            put(kept[0]);
            put(kept[i]);
            put(kept[i + 1]);
            put(kept[Math.min(i + 2, n - 1)]);
        }
    }

    private void put(float[] v) {
        out.addVertex(v[0], v[1], v[2], -1, 0.5f, 0.5f, HardlightVfx.noOverlay(), HardlightVfx.fullBright(), 0.0f, 1.0f, 0.0f);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        finishQuad();
        float[] v = quad[corners++];
        v[0] = x;
        v[1] = y;
        v[2] = z;
        v[3] = 255;
        return this;
    }

    private void finishQuad() {
        if (corners < 4) return;
        flush();
        corners = 0;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        quad[corners - 1][3] = a;
        return this;
    }

    @Override
    public VertexConsumer setColor(int argb) {
        quad[corners - 1][3] = argb >>> 24;
        return this;
    }

    @Override public VertexConsumer setUv(float u, float v) { return this; }
    @Override public VertexConsumer setUv1(int u, int v) { return this; }
    @Override public VertexConsumer setUv2(int u, int v) { return this; }
    @Override public VertexConsumer setUv3(float u, float v) { return this; }
    @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    @Override public VertexConsumer setLineWidth(float width) { return this; }
}

package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Keeps only where a vertex is and which texel it shows, in one fixed colour. */
final class SilhouetteConsumer implements VertexConsumer {
    private final VertexConsumer d;
    private final int r, g, b, a;

    SilhouetteConsumer(VertexConsumer delegate, int r, int g, int b, int a) {
        this.d = delegate;
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        d.addVertex(x, y, z).setColor(r, g, b, a);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        d.setUv(u, v);
        return this;
    }

    @Override public VertexConsumer setColor(int red, int green, int blue, int alpha) { return this; }
    @Override public VertexConsumer setUv1(int u, int v) { return this; }
    @Override public VertexConsumer setUv2(int u, int v) { return this; }
    @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
}

package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Multiplies every vertex colour by a fixed tint. */
final class TintedConsumer implements VertexConsumer {
    private final VertexConsumer d;
    private final float r, g, b, a;

    TintedConsumer(VertexConsumer delegate, float r, float g, float b, float a) {
        this.d = delegate;
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        d.addVertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        d.setColor((int) (red * r), (int) (green * g), (int) (blue * b), (int) (alpha * a));
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        d.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        d.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        d.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        d.setNormal(x, y, z);
        return this;
    }
}

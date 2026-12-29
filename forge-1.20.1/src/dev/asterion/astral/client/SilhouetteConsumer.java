package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Keeps only where a vertex is and which texel it shows, in one fixed colour. */
final class SilhouetteConsumer implements VertexConsumer {
    private final VertexConsumer d;
    private final int r, g, b, a;
    private double x, y, z;
    private float u, v;

    SilhouetteConsumer(VertexConsumer delegate, int r, int g, int b, int a) {
        this.d = delegate;
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {
        this.u = u;
        this.v = v;
        return this;
    }

    @Override
    public void endVertex() {
        d.vertex(x, y, z).uv(u, v).color(r, g, b, a).endVertex();
    }

    /** The bulk path model parts use. */
    @Override
    public void vertex(float x, float y, float z, float red, float green, float blue, float alpha, float u, float v,
                       int overlay, int light, float nx, float ny, float nz) {
        d.vertex(x, y, z).uv(u, v).color(r, g, b, a).endVertex();
    }

    @Override public VertexConsumer color(int red, int green, int blue, int alpha) { return this; }
    @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
    @Override public VertexConsumer uv2(int u, int v) { return this; }
    @Override public VertexConsumer normal(float x, float y, float z) { return this; }
    @Override public void defaultColor(int red, int green, int blue, int alpha) { }
    @Override public void unsetDefaultColor() { }
}

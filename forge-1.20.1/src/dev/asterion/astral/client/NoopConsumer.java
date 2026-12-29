package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Swallows geometry the spirit should not show (armour, held items, capes). */
final class NoopConsumer implements VertexConsumer {
    static final NoopConsumer INSTANCE = new NoopConsumer();

    /**
     * A fresh one. Where a renderer may ask for two buffers and join them (an enchanted item's glint over its body),
     * both being the same object makes Minecraft refuse the pair ("Duplicate delegates"), so hand out separate ones.
     */
    static NoopConsumer none() {
        return new NoopConsumer();
    }

    @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
    @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
    @Override public VertexConsumer uv(float u, float v) { return this; }
    @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
    @Override public VertexConsumer uv2(int u, int v) { return this; }
    @Override public VertexConsumer normal(float x, float y, float z) { return this; }
    @Override public void endVertex() { }
    @Override public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light, float nx, float ny, float nz) { }
    @Override public void defaultColor(int r, int g, int b, int a) { }
    @Override public void unsetDefaultColor() { }
}

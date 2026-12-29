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

    @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
    @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
    @Override public VertexConsumer setUv(float u, float v) { return this; }
    @Override public VertexConsumer setUv1(int u, int v) { return this; }
    @Override public VertexConsumer setUv2(int u, int v) { return this; }
    @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
}

package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.asterion.astral.RiftEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * A rift gate: an upright oval cut into deep space, with arms of light turning in toward its middle, small stars, and a
 * burning rim of blue and violet. Until its other half is open the arms hang faint and the rim flickers.
 */
public class RiftRenderer extends EntityRenderer<RiftEntity> {
    private static final int SEG = 72, RINGS = 9;

    public RiftRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(RiftEntity e, Frustum frustum, double x, double y, double z) {
        return e.shouldRender(x, y, z) && frustum.isVisible(e.getBoundingBox().inflate(3.5));
    }

    @Override
    public void render(RiftEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        float open = Mth.lerp(pt, e.openO, e.openNow);
        if (open < 0.02F || RiftView.hides(e)) return;
        RiftView.seen(e);
        float shown = RiftView.shown(e);
        open = open * open * (3.0F - 2.0F * open);
        float t = e.tickCount + pt;
        float lit = e.joined() ? 1.0F : 0.45F + 0.12F * Mth.sin(t * 0.23F) * Mth.sin(t * 0.11F);
        // it opens as a slit that widens
        float h = (float) RiftEntity.HALF_H * Math.min(1.0F, open * 1.6F), w = (float) RiftEntity.HALF_W * open;
        ps.pushPose();
        ps.translate(0.0, RiftEntity.HALF_H, 0.0);
        ps.mulPose(Axis.YP.rotationDegrees(-e.facing()));
        Matrix4f m = ps.last().pose();

        VertexConsumer vc;
        if (shown > 0.0F && !BodyAura.shaderPack()) window(e, pt, m, buffers, 0.0F, true);
        else {
            vc = buffers.getBuffer(AstralRenderTypes.HORIZON);
            for (int i = 0; i < SEG; i++) {
                float a0 = Mth.TWO_PI * i / SEG, a1 = Mth.TWO_PI * (i + 1) / SEG;
                deep(vc, m, 0, 0, 0.012F, 0.008F, 0.045F);
                deep(vc, m, 0, 0, 0.012F, 0.008F, 0.045F);
                deep(vc, m, Mth.cos(a0) * w * edge(a0, t), Mth.sin(a0) * h * edge(a0, t), 0.05F, 0.025F, 0.14F);
                deep(vc, m, Mth.cos(a1) * w * edge(a1, t), Mth.sin(a1) * h * edge(a1, t), 0.05F, 0.025F, 0.14F);
            }
            if (buffers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(AstralRenderTypes.HORIZON);
        }
        // over the far side the arms of light are only a breath, and the stars few
        float veil = open * lit * (1.0F - 0.88F * shown);

        vc = buffers.getBuffer(AstralRenderTypes.CORD);
        for (int side = -1; side <= 1; side += 2) {
            float z = 0.015F * side;
            for (int j = 0; j < RINGS; j++) {
                float r0 = 0.06F + 0.94F * j / RINGS, r1 = 0.06F + 0.94F * (j + 1) / RINGS;
                for (int i = 0; i < SEG; i++) {
                    float a0 = Mth.TWO_PI * i / SEG, a1 = Mth.TWO_PI * (i + 1) / SEG;
                    swirl(vc, m, w, h, z, r0, a0, t, veil);
                    swirl(vc, m, w, h, z, r0, a1, t, veil);
                    swirl(vc, m, w, h, z, r1, a1, t, veil);
                    swirl(vc, m, w, h, z, r1, a0, t, veil);
                }
            }
            // stars inside, drawn slowly to the middle
            for (int i = 0; i < 26; i++) {
                float seed = i * 2.39996F;
                float r = 1.0F - ((t * 0.006F + i * 0.137F) % 1.0F);
                float a = seed + t * 0.012F + (1.0F - r) * 1.6F;
                float s = 0.012F + 0.014F * (i % 3), tw = 0.5F + 0.5F * Mth.sin(t * 0.17F + i * 1.9F);
                float x = Mth.cos(a) * w * r * 0.93F, y = Mth.sin(a) * h * r * 0.93F;
                float al = open * lit * tw * Math.min(1.0F, (1.0F - r) * 6.0F) * (1.0F - 0.6F * shown) * Math.min(1.0F, r * 3.0F);
                v(vc, m, x - s, y, z * 1.6F, 0.85F, 0.9F, 1.0F, al);
                v(vc, m, x, y - s, z * 1.6F, 0.85F, 0.9F, 1.0F, al);
                v(vc, m, x + s, y, z * 1.6F, 0.85F, 0.9F, 1.0F, al);
                v(vc, m, x, y + s, z * 1.6F, 0.85F, 0.9F, 1.0F, al);
            }
            // the rim: a hard bright line, and light spilling off it both ways
            rim(vc, m, w, h, z * 1.3F, 0.90F, 0.985F, 0.0F, 0.85F, 0.5F, 0.35F, 1.0F, t, open * lit);
            rim(vc, m, w, h, z * 1.3F, 0.985F, 1.03F, 0.95F, 0.95F, 0.9F, 0.85F, 1.0F, t, open * lit);
            rim(vc, m, w, h, z * 1.3F, 1.03F, 1.42F, 0.5F, 0.0F, 0.42F, 0.36F, 1.0F, t, open * lit);
        }
        if (buffers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(AstralRenderTypes.CORD);
        ps.popPose();
    }

    /**
     * The opening as a window onto the far side. The pose stands in the gate's middle, turned its way; solid: with deep
     * space of its own at the rim, for the world; else laid over a rift that is drawn already.
     */
    static void window(RiftEntity e, float pt, Matrix4f m, MultiBufferSource buffers, float z, boolean solid) {
        float open = Mth.lerp(pt, e.openO, e.openNow);
        if (open < 0.02F) return;
        open = open * open * (3.0F - 2.0F * open);
        float t = e.tickCount + pt, h = (float) RiftEntity.HALF_H * Math.min(1.0F, open * 1.6F), w = (float) RiftEntity.HALF_W * open;
        AstralRenderTypes.riftPicture = RiftView.picture(e);
        RenderType type = solid ? AstralRenderTypes.RIFT_WINDOW : AstralRenderTypes.RIFT_WINDOW_OVER;
        VertexConsumer vc = buffers.getBuffer(type);
        float k = RiftView.shown(e), own = solid ? 1.0F : 0.0F;
        for (int i = 0; i < SEG; i++) {
            float a0 = Mth.TWO_PI * i / SEG, a1 = Mth.TWO_PI * (i + 1) / SEG;
            pane(vc, m, 0, 0, z, 0.5F, 0.5F, own, k);
            pane(vc, m, 0, 0, z, 0.5F, 0.5F, own, k);
            pane(vc, m, Mth.cos(a0) * w * edge(a0, t), Mth.sin(a0) * h * edge(a0, t), z, 0.5F + 0.5F * Mth.cos(a0), 0.5F + 0.5F * Mth.sin(a0), own, k);
            pane(vc, m, Mth.cos(a1) * w * edge(a1, t), Mth.sin(a1) * h * edge(a1, t), z, 0.5F + 0.5F * Mth.cos(a1), 0.5F + 0.5F * Mth.sin(a1), own, k);
        }
        if (buffers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(type);
    }

    private static void pane(VertexConsumer vc, Matrix4f m, float x, float y, float z, float u, float v, float own, float k) {
        vc.vertex(m, x, y, z).uv(u, v).color(own, 1.0F, 1.0F, k).endVertex();
    }

    /** The rim is never quite still: how far out it stands at an angle, about 1. */
    private static float edge(float a, float t) {
        return 1.0F + 0.018F * Mth.sin(a * 5.0F + t * 0.13F) + 0.012F * Mth.sin(a * 9.0F - t * 0.19F);
    }

    private static void rim(VertexConsumer vc, Matrix4f m, float w, float h, float z, float r0, float r1, float a0, float a1, float r, float g, float b, float t, float k) {
        for (int i = 0; i < SEG; i++) {
            float p0 = Mth.TWO_PI * i / SEG, p1 = Mth.TWO_PI * (i + 1) / SEG;
            float f0 = flare(p0, t) * k, f1 = flare(p1, t) * k;
            float e0 = edge(p0, t), e1 = edge(p1, t);
            v(vc, m, Mth.cos(p0) * w * r0 * e0, Mth.sin(p0) * h * r0 * e0, z, r, g, b, a0 * f0);
            v(vc, m, Mth.cos(p1) * w * r0 * e1, Mth.sin(p1) * h * r0 * e1, z, r, g, b, a0 * f1);
            v(vc, m, Mth.cos(p1) * w * r1 * e1, Mth.sin(p1) * h * r1 * e1, z, r, g, b, a1 * f1);
            v(vc, m, Mth.cos(p0) * w * r1 * e0, Mth.sin(p0) * h * r1 * e0, z, r, g, b, a1 * f0);
        }
    }

    /** Brighter stretches running round the rim. */
    private static float flare(float a, float t) {
        return 0.7F + 0.3F * Mth.sin(a * 3.0F - t * 0.16F);
    }

    private static void swirl(VertexConsumer vc, Matrix4f m, float w, float h, float z, float r, float a, float t, float k) {
        float arm = 0.5F + 0.5F * Mth.sin(a * 3.0F + (float) Math.log(r + 0.05F) * 4.2F + t * 0.09F);
        float fine = 0.5F + 0.5F * Mth.sin(a * 7.0F + (float) Math.log(r + 0.05F) * 8.0F + t * 0.05F);
        float al = (arm * arm * 0.55F + fine * 0.12F) * (0.35F + 0.65F * r) * k;
        float mix = 0.5F + 0.5F * Mth.sin(a * 2.0F + r * 5.0F - t * 0.04F);
        v(vc, m, Mth.cos(a) * w * r, Mth.sin(a) * h * r, z, Mth.lerp(mix, 0.25F, 0.68F), Mth.lerp(mix, 0.5F, 0.25F), 1.0F, al);
    }

    private static void deep(VertexConsumer vc, Matrix4f m, float x, float y, float r, float g, float b) {
        v(vc, m, x, y, 0.0F, r, g, b, 1.0F);
    }

    private static void v(VertexConsumer vc, Matrix4f m, float x, float y, float z, float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(RiftEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}

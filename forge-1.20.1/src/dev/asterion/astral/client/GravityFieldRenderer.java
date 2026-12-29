package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.GravityFieldEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A field of turned gravity: rings of light sliding through a ball of space, the way things fall in it, each with small
 * arrowheads pointing on, and a faint edge where the field ends. (Specks streaming along it: {@link ClientPowers}.)
 */
public class GravityFieldRenderer extends EntityRenderer<GravityFieldEntity> {
    public GravityFieldRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(GravityFieldEntity e, Frustum frustum, double x, double y, double z) {
        return e.shouldRender(x, y, z) && frustum.isVisible(e.getBoundingBox().inflate(e.size() + 2.0));
    }

    @Override
    public void render(GravityFieldEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        float s = Mth.lerp(pt, e.sizeO, e.sizeNow);
        if (s < 0.1F) return;
        float t = e.tickCount + pt;
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);

        // the edge, facing the eye
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f l = cam.getLeftVector(), u = cam.getUpVector();
        Matrix4f m = ps.last().pose();
        circle(vc, m, l, u, 0.0F, s * 0.78F, s, 0.0F, 0.13F);
        circle(vc, m, l, u, 0.0F, s, s * 1.015F, 0.4F, 0.4F);

        // rings sliding along the pull: turn the pose so +Y is the way things fall
        Vector3f way = e.direction().step();
        ps.pushPose();
        ps.mulPose(new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, way.x(), way.y(), way.z()));
        m = ps.last().pose();
        Vector3f x = new Vector3f(1, 0, 0), z = new Vector3f(0, 0, 1);
        int n = 6;
        for (int i = 0; i < n; i++) {
            float k = ((t * 0.012F + i / (float) n) % 1.0F) * 2.0F - 1.0F; // -1 .. 1 through the ball
            float r = s * Mth.sqrt(Math.max(0.0F, 1.0F - k * k)), h = k * s;
            float a = (1.0F - k * k) * 0.55F;
            if (r < 0.1F) continue;
            circle(vc, m, x, z, h, r * 0.985F, r, a, a);
            circle(vc, m, x, z, h, r * 0.86F, r * 0.985F, 0.0F, a * 0.35F);
            float turn = t * 0.01F + i;
            for (int j = 0; j < 8; j++) arrow(vc, m, turn + Mth.TWO_PI * j / 8, r * 0.985F, h, 0.05F * s, a);
        }
        ps.popPose();
        if (buffers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(AstralRenderTypes.CORD);
    }

    /** A small arrowhead standing on a ring, its point the way of the pull. */
    private static void arrow(VertexConsumer vc, Matrix4f m, float a, float r, float h, float s, float al) {
        float cx = Mth.cos(a) * r, cz = Mth.sin(a) * r, tx = -Mth.sin(a) * s, tz = Mth.cos(a) * s;
        c(vc, m, cx - tx, h, cz - tz, al * 0.3F);
        c(vc, m, cx, h + s * 2.2F, cz, al * 1.6F);
        c(vc, m, cx + tx, h, cz + tz, al * 0.3F);
        c(vc, m, cx, h + s * 0.7F, cz, al * 0.8F);
    }

    private static void circle(VertexConsumer vc, Matrix4f m, Vector3f l, Vector3f u, float lift, float r0, float r1, float a0, float a1) {
        int seg = 72;
        for (int i = 0; i < seg; i++) {
            float t0 = Mth.TWO_PI * i / seg, t1 = Mth.TWO_PI * (i + 1) / seg;
            on(vc, m, l, u, lift, r0, t0, a0);
            on(vc, m, l, u, lift, r0, t1, a0);
            on(vc, m, l, u, lift, r1, t1, a1);
            on(vc, m, l, u, lift, r1, t0, a1);
        }
    }

    private static void on(VertexConsumer vc, Matrix4f m, Vector3f l, Vector3f u, float lift, float r, float t, float a) {
        float x = Mth.cos(t) * r, y = Mth.sin(t) * r;
        c(vc, m, l.x() * x + u.x() * y, l.y() * x + u.y() * y + lift, l.z() * x + u.z() * y, a);
    }

    private static void c(VertexConsumer vc, Matrix4f m, float x, float y, float z, float a) {
        vc.vertex(m, x, y, z).color(0.5F, 0.48F, 1.0F, Math.min(1.0F, a)).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(GravityFieldEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}

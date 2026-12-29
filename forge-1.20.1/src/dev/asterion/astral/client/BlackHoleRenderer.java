package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.asterion.astral.BlackHoleEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A black hole: a horizon of pure black, a hot violet disc turning about it (inner rings faster), a thin ring of
 * light hugging its edge and a soft halo. A white hole: a blazing core, slow-turning rays and a pale disc streaming
 * outward. The screen shader bends the view around either (see {@link ClientHoles}).
 */
public class BlackHoleRenderer extends EntityRenderer<BlackHoleEntity> {
    public BlackHoleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.0F;
    }

    @Override
    public void render(BlackHoleEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        float s = Mth.lerp(pt, e.sizeO, e.sizeNow);
        if (s < 0.02F) return;
        float t = e.tickCount + pt;
        float k = Mth.clamp(s / e.fullSize(), 0.0F, 1.0F);
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f l = cam.getLeftVector(), u = cam.getUpVector();
        Matrix4f m = ps.last().pose();
        if (!e.white()) {
            VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.HORIZON);
            sphere(vc, m, s);
            if (buffers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(AstralRenderTypes.HORIZON);
            vc = buffers.getBuffer(AstralRenderTypes.CORD);
            ps.pushPose();
            ps.mulPose(Axis.XP.rotationDegrees(16.0F));
            ps.mulPose(Axis.ZP.rotationDegrees(7.0F));
            disk(vc, ps.last().pose(), s * 1.45F, s * 4.4F, t, k, false);
            ps.popPose();
            ring(vc, m, l, u, s * 0.97F, s * 1.12F, 1.0F, 0.9F, 1.0F, k, 0.0F);
            ring(vc, m, l, u, s * 1.04F, s * 2.4F, 0.55F, 0.32F, 1.0F, 0.32F * k, 0.0F);
        } else {
            VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);
            ring(vc, m, l, u, 0.0F, s, 1.0F, 1.0F, 1.0F, k, 0.85F * k);
            ring(vc, m, l, u, s * 0.6F, s * 3.0F, 0.7F, 0.85F, 1.0F, 0.6F * k, 0.0F);
            rays(vc, m, l, u, s, t, k);
            ps.pushPose();
            ps.mulPose(Axis.XP.rotationDegrees(16.0F));
            ps.mulPose(Axis.ZP.rotationDegrees(7.0F));
            disk(vc, ps.last().pose(), s * 1.2F, s * 4.0F, t, k, true);
            ps.popPose();
        }
        if (buffers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(AstralRenderTypes.CORD);
    }

    private static void sphere(VertexConsumer vc, Matrix4f m, float r) {
        int lat = 14, lon = 24;
        for (int i = 0; i < lat; i++) {
            float p0 = -Mth.HALF_PI + Mth.PI * i / lat, p1 = -Mth.HALF_PI + Mth.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float t0 = Mth.TWO_PI * j / lon, t1 = Mth.TWO_PI * (j + 1) / lon;
                sp(vc, m, r, p0, t0);
                sp(vc, m, r, p0, t1);
                sp(vc, m, r, p1, t1);
                sp(vc, m, r, p1, t0);
            }
        }
    }

    private static void sp(VertexConsumer vc, Matrix4f m, float r, float phi, float th) {
        c(vc, m, Mth.cos(phi) * Mth.cos(th) * r, Mth.sin(phi) * r, Mth.cos(phi) * Mth.sin(th) * r, 0.0F, 0.0F, 0.0F, 1.0F);
    }

    /** The accretion disc, flat in its own plane: inner rings turn faster; the white hole's streams outward. */
    private static void disk(VertexConsumer vc, Matrix4f m, float rin, float rout, float t, float k, boolean white) {
        int seg = 96, rings = 7;
        for (int j = 0; j < rings; j++) {
            float u0 = j / (float) rings, u1 = (j + 1) / (float) rings;
            for (int i = 0; i < seg; i++) {
                float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
                dv(vc, m, rin, rout, u0, a0, t, k, white);
                dv(vc, m, rin, rout, u0, a1, t, k, white);
                dv(vc, m, rin, rout, u1, a1, t, k, white);
                dv(vc, m, rin, rout, u1, a0, t, k, white);
            }
        }
    }

    private static void dv(VertexConsumer vc, Matrix4f m, float rin, float rout, float f, float ang, float t, float k, boolean white) {
        float rad = Mth.lerp(f, rin, rout);
        float flow = white ? -(float) Math.log(rad) * 9.0F + t * 0.25F : (float) Math.log(rad) * 9.0F;
        float turn = ang - t * 0.05F * (rin / rad);
        float band = 0.55F + 0.45F * Mth.sin(turn * 3.0F + flow);
        float fade = (float) Math.pow(1.0F - f, 1.6) * Math.min(1.0F, f * 6.0F + 0.2F);
        float cr, cg, cb;
        if (white) {
            cr = Mth.lerp(f, 1.0F, 0.3F);
            cg = Mth.lerp(f, 1.0F, 0.5F);
            cb = 1.0F;
        } else if (f < 0.4F) {
            float q = f / 0.4F;
            cr = Mth.lerp(q, 1.0F, 0.8F);
            cg = Mth.lerp(q, 0.92F, 0.5F);
            cb = 1.0F;
        } else {
            float q = (f - 0.4F) / 0.6F;
            cr = Mth.lerp(q, 0.8F, 0.35F);
            cg = Mth.lerp(q, 0.5F, 0.2F);
            cb = Mth.lerp(q, 1.0F, 0.85F);
        }
        c(vc, m, Mth.cos(ang) * rad, 0.0F, Mth.sin(ang) * rad, cr, cg, cb, fade * band * 0.9F * k);
    }

    /** A flat ring facing the eye, from r0 (alpha a0) out to r1 (alpha a1). */
    private static void ring(VertexConsumer vc, Matrix4f m, Vector3f l, Vector3f u, float r0, float r1, float cr, float cg, float cb, float a0, float a1) {
        int seg = 64;
        for (int i = 0; i < seg; i++) {
            float t0 = Mth.TWO_PI * i / seg, t1 = Mth.TWO_PI * (i + 1) / seg;
            rv(vc, m, l, u, r0, t0, cr, cg, cb, a0);
            rv(vc, m, l, u, r0, t1, cr, cg, cb, a0);
            rv(vc, m, l, u, r1, t1, cr, cg, cb, a1);
            rv(vc, m, l, u, r1, t0, cr, cg, cb, a1);
        }
    }

    private static void rv(VertexConsumer vc, Matrix4f m, Vector3f l, Vector3f u, float r, float th, float cr, float cg, float cb, float ca) {
        float x = Mth.cos(th) * r, y = Mth.sin(th) * r;
        c(vc, m, l.x() * x + u.x() * y, l.y() * x + u.y() * y, l.z() * x + u.z() * y, cr, cg, cb, ca);
    }

    /** The white hole's rays: slow-turning spikes of light, each breathing at its own pace. */
    private static void rays(VertexConsumer vc, Matrix4f m, Vector3f l, Vector3f u, float s, float t, float k) {
        int n = 10;
        for (int i = 0; i < n; i++) {
            float th = Mth.TWO_PI * i / n + t * 0.01F + (i % 2) * 0.2F;
            float len = s * (3.0F + 1.4F * Mth.sin(t * 0.05F + i * 1.7F));
            float w = s * 0.12F;
            float dx = Mth.cos(th), dy = Mth.sin(th), px = -dy * w, py = dx * w;
            rayV(vc, m, l, u, px, py, 0.95F * k);
            rayV(vc, m, l, u, -px, -py, 0.95F * k);
            rayV(vc, m, l, u, dx * len, dy * len, 0.0F);
            rayV(vc, m, l, u, dx * len, dy * len, 0.0F);
        }
    }

    private static void rayV(VertexConsumer vc, Matrix4f m, Vector3f l, Vector3f u, float x, float y, float ca) {
        c(vc, m, l.x() * x + u.x() * y, l.y() * x + u.y() * y, l.z() * x + u.z() * y, 0.85F, 0.92F, 1.0F, ca);
    }

    private static void c(VertexConsumer vc, Matrix4f m, float x, float y, float z, float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(BlackHoleEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}

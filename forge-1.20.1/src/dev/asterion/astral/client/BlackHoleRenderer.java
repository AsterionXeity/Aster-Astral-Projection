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
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A black hole: a horizon of pure black, a hot violet disc turning about it (inner rings faster), a thin ring of
 * light hugging its edge and a soft halo. Its jets, the arms of light spiralling out and the lightning at its edge are
 * drawn with the mod's other effects, and the screen shader bends the view around it (see {@link ClientHoles}).
 */
public class BlackHoleRenderer extends EntityRenderer<BlackHoleEntity> {
    public BlackHoleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.0F;
    }

    @Override
    public void render(BlackHoleEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        float s = Mth.lerp(pt, e.sizeO, e.sizeNow);
        if (s < 0.01F || Lumen.works()) return;
        Vec3 off = HoleHands.place(e, pt).subtract(e.getPosition(pt));
        ps.pushPose();
        ps.translate(off.x, off.y, off.z);
        draw(e, s, pt, ps, buffers);
        ps.popPose();
    }

    private static void draw(BlackHoleEntity e, float s, float pt, PoseStack ps, MultiBufferSource buffers) {
        float t = e.tickCount + pt;
        float k = e.phase() == BlackHoleEntity.OPEN ? Mth.clamp(s / e.fullSize(), 0.0F, 1.0F) : 1.0F;
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f l = cam.getLeftVector(), u = cam.getUpVector();
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.HORIZON);
        sphere(vc, m, s);
        if (buffers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(AstralRenderTypes.HORIZON);
        vc = buffers.getBuffer(AstralRenderTypes.CORD);
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(16.0F));
        ps.mulPose(Axis.ZP.rotationDegrees(7.0F));
        disk(vc, ps.last().pose(), s * 1.45F, s * 5.2F, t, k);
        ps.popPose();
        // the light bent right round it: a thin bright ring at its edge that never quite holds still, and a wide soft halo
        float flick = 0.85F + 0.15F * Mth.sin(t * 0.9F) * Mth.sin(t * 0.37F);
        ring(vc, m, l, u, s * 0.97F, s * 1.13F, 1.0F, 0.9F, 1.0F, k * flick, 0.0F);
        ring(vc, m, l, u, s * 1.13F, s * 1.22F, 0.8F, 0.6F, 1.0F, 0.0F, k * 0.5F * flick);
        ring(vc, m, l, u, s * 1.22F, s * 1.34F, 0.8F, 0.6F, 1.0F, k * 0.5F * flick, 0.0F);
        ring(vc, m, l, u, s * 1.04F, s * 3.2F, 0.55F, 0.32F, 1.0F, 0.36F * k, 0.0F);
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

    /** The accretion disc, flat in its own plane: inner rings turn faster. */
    private static void disk(VertexConsumer vc, Matrix4f m, float rin, float rout, float t, float k) {
        int seg = 96, rings = 7;
        for (int j = 0; j < rings; j++) {
            float u0 = j / (float) rings, u1 = (j + 1) / (float) rings;
            for (int i = 0; i < seg; i++) {
                float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
                dv(vc, m, rin, rout, u0, a0, t, k);
                dv(vc, m, rin, rout, u0, a1, t, k);
                dv(vc, m, rin, rout, u1, a1, t, k);
                dv(vc, m, rin, rout, u1, a0, t, k);
            }
        }
    }

    private static void dv(VertexConsumer vc, Matrix4f m, float rin, float rout, float f, float ang, float t, float k) {
        float rad = Mth.lerp(f, rin, rout);
        float flow = (float) Math.log(rad) * 9.0F;
        float turn = ang - t * 0.05F * (rin / rad);
        float band = 0.55F + 0.45F * Mth.sin(turn * 3.0F + flow);
        float fade = (float) Math.pow(1.0F - f, 1.6) * Math.min(1.0F, f * 6.0F + 0.2F);
        float cr, cg, cb;
        if (f < 0.4F) {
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

    private static void c(VertexConsumer vc, Matrix4f m, float x, float y, float z, float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(BlackHoleEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}

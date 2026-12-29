package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * A ribbon for the cast_thread shader: it faces the camera along a path, carrying how far along the path each point is
 * (scrolled by {@code flow}, so the specks of light stream along it) and -1..1 across it. The colour's alpha is the
 * brightness; {@code fadeIn} and {@code fadeOut} soften the two ends over that share of the path.
 */
final class CastThread {
    static void draw(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3[] pts, float halfWidth, double flow,
                     float r, float g, float b, float a, float fadeIn, float fadeOut) {
        int n = pts.length;
        if (n < 2 || a <= 0.003F) return;
        Vec3[] side = new Vec3[n];
        double[] len = new double[n];
        for (int i = 0; i < n; i++) {
            Vec3 tangent = pts[Math.min(n - 1, i + 1)].subtract(pts[Math.max(0, i - 1)]);
            Vec3 toCam = cam.subtract(pts[i]);
            Vec3 s = tangent.cross(toCam);
            double l = s.length();
            side[i] = l < 1.0E-6 ? new Vec3(halfWidth, 0, 0) : s.scale(halfWidth / l);
            len[i] = i == 0 ? 0.0 : len[i - 1] + pts[i].distanceTo(pts[i - 1]);
        }
        for (int i = 0; i < n - 1; i++) {
            float a0 = a * ends(i / (float) (n - 1), fadeIn, fadeOut), a1 = a * ends((i + 1) / (float) (n - 1), fadeIn, fadeOut);
            if (a0 <= 0.002F && a1 <= 0.002F) continue;
            float u0 = (float) (len[i] - flow), u1 = (float) (len[i + 1] - flow);
            vertex(vc, m, cam, pts[i].subtract(side[i]), u0, -1.0F, r, g, b, a0);
            vertex(vc, m, cam, pts[i].add(side[i]), u0, 1.0F, r, g, b, a0);
            vertex(vc, m, cam, pts[i + 1].add(side[i + 1]), u1, 1.0F, r, g, b, a1);
            vertex(vc, m, cam, pts[i + 1].subtract(side[i + 1]), u1, -1.0F, r, g, b, a1);
        }
    }

    private static float ends(float u, float fadeIn, float fadeOut) {
        float in = fadeIn <= 0.0F ? 1.0F : Math.min(1.0F, u / fadeIn);
        float out = fadeOut <= 0.0F ? 1.0F : Math.min(1.0F, (1.0F - u) / fadeOut);
        return in * out;
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p, float u, float v, float r, float g, float b, float a) {
        vc.vertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).uv(u, v).color(r, g, b, a).endVertex();
    }

    private CastThread() {}
}

package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.Fx;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws the effects the server announces ({@link Fx}): bursts and streams of glitter, and soft flashes of light, in the
 * colour of the power: cyan for the spirit, violet for telekinesis. Also the teleport's target marker, a column of light.
 */
public final class ClientFx {
    private static final float[] CYAN = {0.45F, 0.9F, 1.0F}, VIOLET = {0.75F, 0.58F, 1.0F}, PINK = {0.95F, 0.62F, 1.0F}, WHITE = {0.92F, 0.96F, 1.0F};

    private record Flash(Vec3 pos, long t0, int life, double radius, float r, float g, float b, float a) {}

    private static final List<Flash> FLASHES = new ArrayList<>();

    public static void handle(AstralNetwork.FxPayload p) {
        play(p.kind(), p.x(), p.y(), p.z(), p.arg());
    }

    /** One effect, here and now. */
    public static void play(int kind, double x, double y, double z, float arg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        RandomSource r = mc.level.random;
        switch (kind) {
            case Fx.PLANE -> {
                float[] c = arg >= 2 ? CYAN : arg >= 1 ? VIOLET : PINK;
                burst(r, x, y + 1.0, z, 40, 0.05, 0.15, c, 0.5F);
                flash(x, y + 1.0, z, 1.3, c, 0.5F, 9);
            }
            case Fx.PROJECT_OUT, Fx.PROJECT_IN -> {
                boolean out = kind == Fx.PROJECT_OUT;
                for (int i = 0; i < 50; i++) {
                    double a = r.nextDouble() * Math.PI * 2, d = out ? 0.2 : 1.4 + r.nextDouble() * 0.6, h = 0.2 + r.nextDouble() * 1.6;
                    double px = x + Math.cos(a) * d, pz = z + Math.sin(a) * d;
                    double sp = (out ? 1 : -1) * (0.05 + r.nextDouble() * 0.08);
                    float[] c = i % 3 == 0 ? CYAN : VIOLET;
                    spark(r, px, y + h, pz, Math.cos(a) * sp - Math.sin(a) * 0.03, 0.01 + r.nextDouble() * 0.03, Math.sin(a) * sp + Math.cos(a) * 0.03, c, 0.6F, 1.0F);
                }
                for (int i = 0; i < 14; i++) {
                    // cool embers rising from the feet
                    spark(r, x + r.nextGaussian() * 0.3, y + 0.1, z + r.nextGaussian() * 0.3, 0, 0.04 + r.nextDouble() * 0.04, 0, CYAN, 0.0F, 0.8F);
                }
                flash(x, y + 1.0, z, 1.7, out ? CYAN : VIOLET, 0.55F, 12);
            }
            case Fx.TK_SHOCKWAVE -> {
                for (int i = 0; i < 90; i++) {
                    double a = r.nextDouble() * Math.PI * 2, d = r.nextDouble() * 0.8, sp = 0.18 + r.nextDouble() * 0.2;
                    spark(r, x + Math.cos(a) * d, y + 0.3 + r.nextDouble() * 0.6, z + Math.sin(a) * d, Math.cos(a) * sp, 0.02 + r.nextDouble() * 0.05, Math.sin(a) * sp,
                            VIOLET, 0.5F, 1.0F);
                }
                flash(x, y + 0.6, z, 2.6, VIOLET, 0.6F, 10);
            }
            case Fx.TK_SETTLE -> burst(r, x, y, z, 8, 0.01, 0.04, VIOLET, 0.3F);
            case Fx.TK_HOLD -> {
                for (int i = 0; i < 3; i++) {
                    spark(r, x + r.nextGaussian() * arg * 0.35, y + r.nextGaussian() * arg * 0.35, z + r.nextGaussian() * arg * 0.35, 0, 0.01, 0, VIOLET, 0.3F, 0.8F);
                }
            }
            case Fx.TK_PULL -> {
                burst(r, x, y, z, 22, 0.04, 0.12, VIOLET, 0.6F);
                flash(x, y, z, 0.8, VIOLET, 0.4F, 7);
            }
            case Fx.TK_DEFLECT -> {
                burst(r, x, y, z, 14, 0.1, 0.25, WHITE, 1.0F);
                flash(x, y, z, 0.7, WHITE, 0.7F, 6);
            }
            case Fx.TK_FLIGHT -> {
                for (int i = 0; i < 40; i++) {
                    double a = i * Math.PI * 2 / 40, sp = 0.12 + r.nextDouble() * 0.06;
                    spark(r, x + Math.cos(a) * 0.3, y + 0.15, z + Math.sin(a) * 0.3, Math.cos(a) * sp, 0.01, Math.sin(a) * sp, VIOLET, 0.4F, 1.0F);
                }
                flash(x, y + 0.4, z, 1.2, VIOLET, 0.45F, 8);
            }
            case Fx.TK_SHATTER -> {
                burst(r, x, y, z, 32, 0.06, 0.2, VIOLET, 0.6F);
                flash(x, y, z, 1.3, VIOLET, 0.6F, 8);
            }
            case Fx.TP_LINGER -> {
                for (int i = 0; i < 16; i++) {
                    spark(r, x + r.nextGaussian() * 0.3, y + 0.3 + r.nextDouble() * 1.4, z + r.nextGaussian() * 0.3,
                            r.nextGaussian() * 0.02, 0.01 + r.nextDouble() * 0.02, r.nextGaussian() * 0.02, CYAN, 0.6F, 1.3F);
                }
            }
            case Fx.BODY_AMBIENT -> {
                // the body left behind: violet specks drawn into its chest, cyan embers about its feet, now and then a star
                double cy = y + 0.5 + 0.06 * Mth.sin(arg * 0.06F) + 0.6;
                if (r.nextInt(3) == 0) {
                    double a = r.nextDouble() * Math.PI * 2, d = 1.0 + r.nextDouble() * 0.5;
                    double px = x + Math.cos(a) * d, py = cy + (r.nextDouble() - 0.4) * 1.0, pz = z + Math.sin(a) * d;
                    spark(r, px, py, pz, (x - px) * 0.045, (cy - py) * 0.045, (z - pz) * 0.045, VIOLET, 0.2F, 0.8F);
                }
                if (r.nextInt(7) == 0) {
                    double a = r.nextDouble() * Math.PI * 2;
                    spark(r, x + Math.cos(a) * 0.75, y + 0.05, z + Math.sin(a) * 0.75, 0, 0.015, 0, CYAN, 0.0F, 0.8F);
                }
                if (r.nextInt(16) == 0) {
                    spark(r, x + (r.nextDouble() - 0.5) * 0.6, cy + 0.6, z + (r.nextDouble() - 0.5) * 0.6, 0, 0.012, 0, WHITE, 1.0F, 1.2F);
                }
            }
            default -> { }
        }
    }

    private static void burst(RandomSource r, double x, double y, double z, int n, double min, double max, float[] c, float flare) {
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, el = (r.nextDouble() - 0.4) * 1.8, sp = min + r.nextDouble() * (max - min);
            spark(r, x, y, z, Math.cos(a) * Math.cos(el) * sp, Math.sin(el) * sp, Math.sin(a) * Math.cos(el) * sp, c, flare, 1.0F);
        }
    }

    private static void spark(RandomSource r, double x, double y, double z, double vx, double vy, double vz, float[] c, float flare, float size) {
        float w = r.nextFloat() * 0.25F;
        GlitterFx.spawn(x, y, z, vx, vy, vz, (0.03F + r.nextFloat() * 0.035F) * size, 22 + r.nextInt(28),
                Math.min(1.0F, c[0] + w), Math.min(1.0F, c[1] + w), c[2], r.nextFloat() < 0.4F ? flare : flare * 0.2F);
    }

    private static void flash(double x, double y, double z, double radius, float[] c, float a, int life) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || FLASHES.size() > 64) return;
        FLASHES.add(new Flash(new Vec3(x, y, z), mc.level.getGameTime(), life, radius, c[0], c[1], c[2], a));
    }

    static void reset() {
        FLASHES.clear();
    }

    // ------------------------------------------------------------------ drawing

    static void render(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (FLASHES.isEmpty() || mc.level == null) return;
        double now = mc.level.getGameTime() + pt;
        FLASHES.removeIf(f -> now - f.t0 > f.life);
        if (FLASHES.isEmpty()) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);
        Matrix4f m = ps.last().pose();
        Vec3 c = cam.getPosition();
        for (Flash f : FLASHES) {
            float t = (float) Mth.clamp((now - f.t0) / f.life, 0.0, 1.0);
            float k = 1.0F - t;
            disc(vc, m, c, f.pos, f.radius * (0.6 + 0.6 * t), f.r, f.g, f.b, f.a * k * k);
            disc(vc, m, c, f.pos, f.radius * 0.3 * (0.6 + 0.6 * t), 1.0F, 1.0F, 1.0F, f.a * k * k * k);
        }
        buffers.endBatch(AstralRenderTypes.CORD);
    }

    /**
     * The teleport's target: a soft column of light where you will stand, brighter as the focus builds; {@code scale}
     * grows it with distance, so it still shows from high in the sky.
     */
    static void marker(PoseStack ps, Camera cam, Vec3 at, double scale, float focus, float time) {
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);
        Matrix4f m = ps.last().pose();
        Vec3 c = cam.getPosition();
        double h = (0.6 + 1.4 * focus) * scale;
        Vec3[] pts = new Vec3[9];
        for (int i = 0; i <= 8; i++) pts[i] = at.add(0, h * i / 8.0, 0);
        float a = 0.25F + 0.55F * focus;
        float pulse = 0.85F + 0.15F * Mth.sin(time * 0.25F);
        CordRenderer.strip(vc, m, c, pts, (float) (0.32 * scale), 0.55F, 0.75F, 1.0F, 0.22F * a * pulse, time, false, false);
        CordRenderer.strip(vc, m, c, pts, (float) (0.1 * scale), 0.7F, 0.85F, 1.0F, 0.5F * a * pulse, time, false, false);
        CordRenderer.strip(vc, m, c, pts, (float) (0.03 * scale), 1.0F, 1.0F, 1.0F, 0.9F * a, time, false, true);
        disc(vc, m, c, at.add(0, 0.08 * scale, 0), 0.45 * scale, 0.7F, 0.8F, 1.0F, 0.35F * a);
        buffers.endBatch(AstralRenderTypes.CORD);
    }

    private static void disc(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 c, double radius, float r, float g, float b, float a) {
        if (a <= 0.003F || radius <= 0.0) return;
        Vec3 to = cam.subtract(c);
        Vec3 side = new Vec3(-to.z, 0.0, to.x);
        double sl = side.length();
        side = sl < 1.0E-4 ? new Vec3(1, 0, 0) : side.scale(1.0 / sl);
        Vec3 up = side.cross(to);
        double ul = up.length();
        up = ul < 1.0E-4 ? new Vec3(0, 1, 0) : up.scale(1.0 / ul);
        int n = 20;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            Vec3 p0 = c.add(side.scale(Math.cos(a0) * radius)).add(up.scale(Math.sin(a0) * radius));
            Vec3 p1 = c.add(side.scale(Math.cos(a1) * radius)).add(up.scale(Math.sin(a1) * radius));
            Vec3 h0 = c.add(p0.subtract(c).scale(0.45)), h1 = c.add(p1.subtract(c).scale(0.45));
            v(vc, m, cam, c, r, g, b, a);
            v(vc, m, cam, c, r, g, b, a);
            v(vc, m, cam, h1, r, g, b, a * 0.35F);
            v(vc, m, cam, h0, r, g, b, a * 0.35F);
            v(vc, m, cam, h0, r, g, b, a * 0.35F);
            v(vc, m, cam, h1, r, g, b, a * 0.35F);
            v(vc, m, cam, p1, r, g, b, 0.0F);
            v(vc, m, cam, p0, r, g, b, 0.0F);
        }
    }

    private static void v(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p, float r, float g, float b, float a) {
        vc.vertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).color(r, g, b, a).endVertex();
    }

    private ClientFx() {}
}

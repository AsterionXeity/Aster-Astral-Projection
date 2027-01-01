package dev.asterion.astral.client;

import dev.asterion.astral.AstralConfig;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.Pocket;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The pocket realm's sky: a field of twinkling stars thickest along a band, a few constellations traced in light, all
 * turning very slowly; and, close by, the sphere of the realm's wall drawn as faint meridians and parallels that
 * brighten where the eye comes near them.
 */
public final class PocketSky {
    /** How far off the sky is drawn: beyond the wall, inside the nearest the far plane ever comes. */
    private static final float SKY = 100.0F;

    private static final class Star {
        Vector3f p, t1, t2;
        float size, r, g, b, phase, rate, flare;
    }

    private static List<Star> stars;
    /** Motes hanging in the realm, so moving through it shows: a cube of them repeating about the eye. */
    private static Vector3f[] dust;
    private static final float DUST_CELL = 24.0F;
    /** Constellation lines, as pairs of points on the sky. */
    private static List<Vector3f[]> lines;
    private static RenderType starType;

    private PocketSky() {}

    /** The realm's sky about the eye (at {@code eye} in the realm), faded in by {@code alpha}. */
    static void render(PoseStack ps, Vec3 eye, float time, float alpha, Vector3f left, Vector3f up) {
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        sky(ps, time, alpha, 1.0F);
        renderDust(ps, buffers, eye, time, alpha, left, up);
        renderWall(ps, buffers, eye, alpha);
        if (AstralRenderTypes.pocketWallShader != null) renderShell(ps, buffers, eye, alpha);
    }

    /** The stars and constellations alone; {@code figures} dims the constellations. */
    static void sky(PoseStack ps, float time, float alpha, float figures) {
        Minecraft mc = Minecraft.getInstance();
        build();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // the sky turns, very slowly, about a tilted pole
        ps.pushPose();
        ps.mulPose(new Quaternionf().rotateAxis(time * 0.00025F, 0.28F, 0.92F, 0.27F));
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);
        float glow = (0.8F + 0.2F * Mth.sin(time * 0.03F)) * alpha * figures;
        for (Vector3f[] l : lines) {
            line(vc, m, l[0], l[1], 0.45F, 0.75F, 0.3F, 0.85F, glow * 0.25F); // the soft glow round each line
            line(vc, m, l[0], l[1], 0.15F, 1.0F, 0.55F, 1.0F, glow);
        }
        buffers.endBatch(AstralRenderTypes.CORD);

        vc = buffers.getBuffer(starType);
        for (Star s : stars) {
            float tw = (float) Math.pow(0.5 + 0.5 * Math.sin(s.phase + time * s.rate), 3.0);
            float a = (0.65F + 0.35F * tw) * alpha;
            quad(vc, m, s.p, s.t1, s.t2, s.size * 1.7F * (0.8F + 0.35F * tw), 0.0F, 0.5F, s.r, s.g, s.b, a);
            if (s.flare > 0.0F) quad(vc, m, s.p, s.t1, s.t2, s.flare * 1.5F * (0.7F + 0.5F * tw), 0.5F, 1.0F, s.r, s.g, s.b, (0.6F + 0.4F * tw) * alpha);
        }
        buffers.endBatch(starType);
        ps.popPose();
    }

    /** The glow the stars are drawn with (left half of its texture a soft light, right half a four-pointed flare). */
    static RenderType starType() {
        build();
        return starType;
    }

    /**
     * The pocket's wall as a red veil (pocket_wall shader) at the opacity set in the client config, over the blue grid,
     * showing on the stretch near you (it thins out with distance, so the sky keeps its blue): the sphere {@link Pocket#ROOM} blocks out from the middle.
     */
    private static void renderShell(PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 eye, float alpha) {
        float op = (float) (double) AstralConfig.POCKET_WALL_OPACITY.get() * alpha;
        if (op <= 0.0F) return;
        float cx = (float) -eye.x, cy = (float) -eye.y, cz = (float) -eye.z;
        float R = (float) Pocket.ROOM;
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.POCKET_WALL);
        int lats = 48, lons = 96;
        for (int i = 0; i < lats; i++) {
            double p0 = -Math.PI / 2 + Math.PI * i / lats, p1 = -Math.PI / 2 + Math.PI * (i + 1) / lats;
            for (int j = 0; j < lons; j++) {
                double t0 = Mth.TWO_PI * j / lons, t1 = Mth.TWO_PI * (j + 1) / lons;
                shellVertex(vc, m, cx, cy, cz, R, p0, t0, op);
                shellVertex(vc, m, cx, cy, cz, R, p1, t0, op);
                shellVertex(vc, m, cx, cy, cz, R, p1, t1, op);
                shellVertex(vc, m, cx, cy, cz, R, p0, t1, op);
            }
        }
        buffers.endBatch(AstralRenderTypes.POCKET_WALL);
    }

    private static void shellVertex(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz, float R, double phi, double th, float op) {
        float dx = (float) (Math.cos(phi) * Math.cos(th)), dy = (float) Math.sin(phi), dz = (float) (Math.cos(phi) * Math.sin(th));
        c(vc, m, cx + dx * R, cy + dy * R, cz + dz * R, dx * 0.5F + 0.5F, dy * 0.5F + 0.5F, dz * 0.5F + 0.5F, op);
    }

    /**
     * The sky sphere behind everything: nebula and fine stars from the pocket_sky shader, turning with the bright stars.
     * Each vertex carries its direction on the sky in its colour (the shader reads it back), alpha is the fade.
     * Without the shader, a plain dark blue.
     */
    static void backdrop(PoseStack ps, float time, float alpha) {
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        boolean shader = AstralRenderTypes.pocketSkyShader != null;
        RenderType type = shader ? AstralRenderTypes.POCKET_SKY : AstralRenderTypes.BACKDROP;
        ps.pushPose();
        ps.mulPose(new Quaternionf().rotateAxis(time * 0.00025F, 0.28F, 0.92F, 0.27F));
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(type);
        float r = 120.0F; // beyond the stars (100), inside the far plane at the shortest view distance (128)
        int lat = 24, lon = 48;
        for (int i = 0; i < lat; i++) {
            float p0 = -Mth.HALF_PI + Mth.PI * i / lat, p1 = -Mth.HALF_PI + Mth.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float t0 = Mth.TWO_PI * j / lon, t1 = Mth.TWO_PI * (j + 1) / lon;
                skyVertex(vc, m, r, p0, t0, alpha, shader);
                skyVertex(vc, m, r, p0, t1, alpha, shader);
                skyVertex(vc, m, r, p1, t1, alpha, shader);
                skyVertex(vc, m, r, p1, t0, alpha, shader);
            }
        }
        buffers.endBatch(type);
        ps.popPose();
    }

    private static void skyVertex(VertexConsumer vc, Matrix4f m, float r, float phi, float th, float a, boolean shader) {
        float x = Mth.cos(phi) * Mth.cos(th), y = Mth.sin(phi), z = Mth.cos(phi) * Mth.sin(th);
        if (shader) {
            c(vc, m, x * r, y * r, z * r, x * 0.5F + 0.5F, y * 0.5F + 0.5F, z * 0.5F + 0.5F, a);
        } else {
            float k = (y + 1.0F) * 0.5F;
            c(vc, m, x * r, y * r, z * r, 0.012F + 0.02F * k, 0.016F + 0.03F * k, 0.05F + 0.07F * k, a);
        }
    }

    /**
     * Soft glows round the realm's kept items, so they show from afar: a blue-violet halo and a brighter core, each at
     * {@code at} (relative to the eye) with its own size and strength.
     */
    static void halos(PoseStack ps, List<Vector3f> at, List<float[]> look, float time, Vector3f left, Vector3f up) {
        if (at.isEmpty()) return;
        build();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(starType);
        for (int i = 0; i < at.size(); i++) {
            Vector3f p = at.get(i);
            float[] l = look.get(i); // size, strength, hue
            // far off it keeps the size a light has from eight blocks away, or the thing would be lost among the stars
            float pulse = (0.85F + 0.15F * Mth.sin(time * 0.08F + i * 1.9F)) * Math.max(1.0F, p.length() / 8.0F), core = Math.max(1.0F, p.length() / 8.0F);
            float r = Mth.lerp(l[2], 0.4F, 0.7F), g = Mth.lerp(l[2], 0.55F, 0.4F);
            quad(vc, m, p, left, up, l[0] * 1.6F * pulse, 0.0F, 0.5F, r, g, 1.0F, 0.55F * l[1]);
            quad(vc, m, p, left, up, l[0] * 0.7F * core, 0.0F, 0.5F, 0.85F, 0.85F, 1.0F, 0.5F * l[1]);
            quad(vc, m, p, left, up, l[0] * 1.2F * pulse, 0.5F, 1.0F, r, g, 1.0F, 0.35F * l[1]);
        }
        buffers.endBatch(starType);
    }

    /** The motes: each repeats every {@link #DUST_CELL} blocks, so the eye always sits among them; far ones fade out. */
    private static void renderDust(PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 eye, float time, float alpha, Vector3f left, Vector3f up) {
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(starType);
        float half = DUST_CELL * 0.5F;
        Vector3f p = new Vector3f();
        for (int i = 0; i < dust.length; i++) {
            Vector3f d = dust[i];
            // a slow drift of their own, so they read as floating even while you hold still
            float dx = d.x() + Mth.sin(time * 0.011F + i) * 0.6F, dy = d.y() + Mth.sin(time * 0.007F + i * 1.7F) * 0.6F, dz = d.z() + Mth.cos(time * 0.009F + i * 0.6F) * 0.6F;
            p.set(wrap(dx - (float) eye.x, half), wrap(dy - (float) eye.y, half), wrap(dz - (float) eye.z, half));
            float dist = p.length();
            if (dist < 0.4F) continue;
            float fade = 1.0F - Mth.clamp((dist - half * 0.55F) / (half * 0.45F), 0.0F, 1.0F);
            if (fade <= 0.0F) continue;
            float tw = 0.6F + 0.4F * Mth.sin(time * 0.05F + i * 2.3F);
            boolean blue = (i & 3) != 0;
            float r = blue ? 0.55F : 0.85F, g = blue ? 0.7F : 0.55F;
            quad(vc, m, p, left, up, 0.07F + 0.035F * (i % 4), 0.0F, 0.5F, r, g, 1.0F, fade * tw * alpha);
            if (i % 3 == 0) {
                // a sparkle: a cross of light that flares up now and then
                float flash = (float) Math.pow(Math.max(0.0F, Mth.sin(time * (0.09F + (i % 7) * 0.013F) + i * 1.3F)), 4.0);
                // most flash white-blue, some violet, a few pink
                int hue = (i / 3) % 6;
                float sr = hue < 3 ? 0.8F : hue < 5 ? 0.75F : 1.0F, sg = hue < 3 ? 0.88F : hue < 5 ? 0.6F : 0.65F;
                if (flash > 0.02F) quad(vc, m, p, left, up, 0.55F * flash + 0.1F, 0.5F, 1.0F, sr, sg, 1.0F, fade * flash * alpha);
            }
        }
        buffers.endBatch(starType);
    }

    private static float wrap(float v, float half) {
        float c = half * 2.0F;
        v = v % c;
        if (v < -half) v += c;
        else if (v >= half) v -= c;
        return v;
    }

    /** The pocket's wall: meridians and parallels on its sphere, faint from afar and brighter close by. */
    private static void renderWall(PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 eye, float alpha) {
        Vec3 c = eye.scale(-1.0);
        Vec3 meRel = eye;
        float R = (float) Pocket.ROOM;
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);
        int seg = 64;
        // parallels
        for (int lat = -75; lat <= 75; lat += 15) {
            double phi = Math.toRadians(lat);
            for (int i = 0; i < seg; i++) {
                double t0 = Mth.TWO_PI * i / seg, t1 = Mth.TWO_PI * (i + 1) / seg;
                wallSeg(vc, m, c, meRel, R, phi, t0, phi, t1, alpha);
            }
        }
        // meridians, meeting at the poles overhead and underfoot
        for (int lon = 0; lon < 360; lon += 15) {
            double th = Math.toRadians(lon);
            for (int i = 0; i < seg / 2; i++) {
                double p0 = -Math.PI / 2 + Math.PI * i / (seg / 2), p1 = -Math.PI / 2 + Math.PI * (i + 1) / (seg / 2);
                wallSeg(vc, m, c, meRel, R, p0, th, p1, th, alpha);
            }
        }
        buffers.endBatch(AstralRenderTypes.CORD);
    }

    private static void wallSeg(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 me, float R, double phi0, double th0, double phi1, double th1, float alpha) {
        float ax = (float) (Math.cos(phi0) * Math.cos(th0)) * R, ay = (float) Math.sin(phi0) * R, az = (float) (Math.cos(phi0) * Math.sin(th0)) * R;
        float bx = (float) (Math.cos(phi1) * Math.cos(th1)) * R, by = (float) Math.sin(phi1) * R, bz = (float) (Math.cos(phi1) * Math.sin(th1)) * R;
        float mx = (ax + bx) * 0.5F, my = (ay + by) * 0.5F, mz = (az + bz) * 0.5F;
        double near = Math.sqrt((mx - me.x) * (mx - me.x) + (my - me.y) * (my - me.y) + (mz - me.z) * (mz - me.z));
        float close = (float) Mth.clamp(1.0 - near / 12.0, 0.0, 1.0);
        float a = (0.26F + 0.74F * close * close) * alpha;
        Vector3f A = new Vector3f((float) c.x + ax, (float) c.y + ay, (float) c.z + az);
        Vector3f B = new Vector3f((float) c.x + bx, (float) c.y + by, (float) c.z + bz);
        float w = 0.0016F * A.length() + 0.012F;
        line(vc, m, A, B, w, 0.42F + 0.4F * close, 0.58F + 0.3F * close, 1.0F, a);
    }

    /** A thin ribbon from a to b, turned to face the eye (which is at the origin). */
    static void line(VertexConsumer vc, Matrix4f m, Vector3f a, Vector3f b, float w, float r, float g, float bl, float al) {
        Vector3f d = new Vector3f(b).sub(a);
        Vector3f mid = new Vector3f(a).add(b).mul(0.5F);
        Vector3f perp = new Vector3f(mid).cross(d);
        if (perp.lengthSquared() < 1.0E-10F) return;
        perp.normalize(w);
        c(vc, m, a.x() + perp.x(), a.y() + perp.y(), a.z() + perp.z(), r, g, bl, al);
        c(vc, m, a.x() - perp.x(), a.y() - perp.y(), a.z() - perp.z(), r, g, bl, al);
        c(vc, m, b.x() - perp.x(), b.y() - perp.y(), b.z() - perp.z(), r, g, bl, al);
        c(vc, m, b.x() + perp.x(), b.y() + perp.y(), b.z() + perp.z(), r, g, bl, al);
    }

    static void quad(VertexConsumer vc, Matrix4f m, Vector3f p, Vector3f t1, Vector3f t2, float s, float u0, float u1,
                             float r, float g, float b, float a) {
        float ax = t1.x() * s, ay = t1.y() * s, az = t1.z() * s, bx = t2.x() * s, by = t2.y() * s, bz = t2.z() * s;
        v(vc, m, p.x() - ax - bx, p.y() - ay - by, p.z() - az - bz, u0, 1.0F, r, g, b, a);
        v(vc, m, p.x() + ax - bx, p.y() + ay - by, p.z() + az - bz, u1, 1.0F, r, g, b, a);
        v(vc, m, p.x() + ax + bx, p.y() + ay + by, p.z() + az + bz, u1, 0.0F, r, g, b, a);
        v(vc, m, p.x() - ax + bx, p.y() - ay + by, p.z() - az + bz, u0, 0.0F, r, g, b, a);
    }

    private static void v(VertexConsumer vc, Matrix4f m, float x, float y, float z, float u, float w, float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).uv(u, w).color(r, g, b, a).endVertex();
    }

    private static void c(VertexConsumer vc, Matrix4f m, float x, float y, float z, float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();
    }

    // ------------------------------------------------------------------ the sky, made once (the same every time)

    private static void build() {
        if (stars != null) return;
        starType = AstralRenderTypes.softGlow(GlitterFx.texture());
        RandomSource r = RandomSource.create(0x5EED_A57E_7L);
        dust = new Vector3f[1300];
        for (int i = 0; i < dust.length; i++) dust[i] = new Vector3f(r.nextFloat() * DUST_CELL, r.nextFloat() * DUST_CELL, r.nextFloat() * DUST_CELL);
        Vector3f band = new Vector3f(0.35F, 1.0F, 0.45F).normalize(); // the band's pole
        stars = new ArrayList<>();
        lines = new ArrayList<>();
        for (int i = 0; i < 3200; i++) {
            Vector3f d = randomDir(r);
            if (i % 3 == 0) bandward(d, band, 0.88F + r.nextFloat() * 0.1F);
            Star s = new Star();
            place(s, d, r);
            float k = r.nextFloat();
            s.size = 0.13F + (float) Math.pow(r.nextFloat(), 3.0) * 0.5F;
            if (k < 0.32F) col(s, 0.9F, 0.93F, 1.0F);
            else if (k < 0.6F) col(s, 0.45F, 0.65F, 1.0F);
            else if (k < 0.84F) col(s, 0.68F, 0.42F, 1.0F);
            else col(s, 1.0F, 0.5F, 0.88F);
            s.phase = r.nextFloat() * Mth.TWO_PI;
            s.rate = 0.02F + r.nextFloat() * 0.09F;
            s.flare = r.nextFloat() < 0.13F ? 0.9F + (float) Math.pow(r.nextFloat(), 2.0) * 2.2F : 0.0F;
            stars.add(s);
        }
        // constellations: little figures of brighter stars, joined in light
        for (int k = 0; k < 12; k++) {
            Vector3f centre = randomDir(r);
            if (centre.y() < -0.1F) centre.y = -centre.y();
            centre.normalize();
            Vector3f[] t = tangents(centre, r.nextFloat() * Mth.TWO_PI);
            int n = 5 + r.nextInt(4);
            Vector3f[] pts = new Vector3f[n];
            float ox = 0, oy = 0;
            for (int i = 0; i < n; i++) {
                ox += (r.nextFloat() - 0.25F) * 0.13F;
                oy += (r.nextFloat() - 0.5F) * 0.17F;
                Vector3f d = new Vector3f(centre).add(new Vector3f(t[0]).mul(ox)).add(new Vector3f(t[1]).mul(oy)).normalize();
                Star s = new Star();
                place(s, d, r);
                s.size = 0.4F;
                col(s, 1.0F, 0.6F, 1.0F);
                s.phase = r.nextFloat() * Mth.TWO_PI;
                s.rate = 0.03F;
                s.flare = 2.0F + r.nextFloat() * 1.0F;
                stars.add(s);
                pts[i] = s.p;
                if (i > 0) lines.add(new Vector3f[] {pts[i - 1], pts[i]});
            }
            if (n > 4) lines.add(new Vector3f[] {pts[1], pts[n - 1]});
        }
    }

    private static Vector3f randomDir(RandomSource r) {
        Vector3f d;
        do {
            d = new Vector3f(r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1);
        } while (d.lengthSquared() > 1.0F || d.lengthSquared() < 1.0E-3F);
        return d.normalize();
    }

    /** Draws a direction toward the band's great circle, by this much (1 = onto it). */
    private static void bandward(Vector3f d, Vector3f pole, float by) {
        float k = d.dot(pole);
        d.sub(new Vector3f(pole).mul(k * by)).normalize();
    }

    private static void place(Star s, Vector3f d, RandomSource r) {
        s.p = new Vector3f(d).mul(SKY);
        Vector3f[] t = tangents(d, r.nextFloat() * Mth.TWO_PI);
        s.t1 = t[0];
        s.t2 = t[1];
    }

    private static void col(Star s, float r, float g, float b) {
        s.r = r;
        s.g = g;
        s.b = b;
    }

    /** Two unit vectors across a direction, turned by an angle about it. */
    private static Vector3f[] tangents(Vector3f d, float angle) {
        Vector3f ref = Math.abs(d.y()) < 0.9F ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
        Vector3f a = new Vector3f(d).cross(ref).normalize();
        Vector3f b = new Vector3f(d).cross(a).normalize();
        float cs = Mth.cos(angle), sn = Mth.sin(angle);
        Vector3f t1 = new Vector3f(a).mul(cs).add(new Vector3f(b).mul(sn));
        Vector3f t2 = new Vector3f(b).mul(cs).sub(new Vector3f(a).mul(sn));
        return new Vector3f[] {t1, t2};
    }

    static void reset() {
        // the sky itself is kept: it is the same every visit
    }
}

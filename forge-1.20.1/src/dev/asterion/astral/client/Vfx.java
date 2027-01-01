package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The mod's heavy effects, all drawn as added light so that they hold up with and without a shader pack: shock rings
 * and domes, pillars of light, starbursts, lightning, circles drawn on the ground, cracks of light, and the showers of
 * sparks that go with them. Each lives for a set time and then is gone; nothing here touches the world.
 * <p>
 * Everything is made of soft-edged strips whose light fades to nothing at their sides, so no shape ends in a hard line.
 */
public final class Vfx {
    static final float[] CYAN = {0.4F, 0.74F, 1.0F}, VIOLET = {0.75F, 0.58F, 1.0F}, PINK = {0.95F, 0.62F, 1.0F}, WHITE = {0.92F, 0.96F, 1.0F},
            GOLD = {1.0F, 0.86F, 0.55F}, DEEP = {0.42F, 0.3F, 1.0F}, ROSE = {1.0F, 0.45F, 0.62F};

    private static final int RING = 0, DOME = 1, PILLAR = 2, GLOW = 3, RAYS = 4, BOLT = 5, SIGIL = 6, STAR = 7, CRACKS = 8, HELIX = 9;

    /** One effect. The makers below hand it back, so it can be shaped before its first frame. */
    public static final class E {
        int kind, age, life, delay, n = 6;
        double x, y, z, bx, by, bz;
        float nx, ny = 1.0F, nz;
        float s0, s1, w, r, g, b, a, spin, seed;
        Entity follow;
        double fy;
        boolean half, hold;

        /** Starts this many ticks from now. */
        public E after(int ticks) {
            delay = ticks;
            return this;
        }

        /** The way a ring or circle faces (up, unless told). */
        public E facing(double x, double y, double z) {
            double l = Math.sqrt(x * x + y * y + z * z);
            if (l > 1.0E-6) {
                nx = (float) (x / l);
                ny = (float) (y / l);
                nz = (float) (z / l);
            }
            return this;
        }

        public E spin(float perTick) {
            spin = perTick;
            return this;
        }

        public E points(int n) {
            this.n = n;
            return this;
        }

        /** Stays with this entity, this far above its feet. */
        public E on(Entity e, double above) {
            follow = e;
            fy = above;
            return this;
        }

        /** Only the upper half of a dome. */
        public E half() {
            half = true;
            return this;
        }

        /** Holds its light through its life and fades only at the end, instead of dying away from the start. */
        public E hold() {
            hold = true;
            return this;
        }
    }

    private static final List<E> LIVE = new ArrayList<>();

    private Vfx() {}

    // ------------------------------------------------------------------ makers

    private static E add(int kind, double x, double y, double z, int life, float[] c, float a) {
        E e = new E();
        e.kind = kind;
        e.x = x;
        e.y = y;
        e.z = z;
        e.life = Math.max(2, life);
        e.r = c[0];
        e.g = c[1];
        e.b = c[2];
        e.a = a;
        Minecraft mc = Minecraft.getInstance();
        e.seed = mc.level != null ? mc.level.random.nextFloat() * 1000.0F : 0.0F;
        if (LIVE.size() < 4096) LIVE.add(e);
        return e;
    }

    /** A ring of light flung outward, flat on the ground unless {@link E#facing} turns it. */
    public static E ring(double x, double y, double z, float r0, float r1, float width, int life, float[] c, float a) {
        E e = add(RING, x, y, z, life, c, a);
        e.s0 = r0;
        e.s1 = r1;
        e.w = width;
        return e;
    }

    /** A shell of light swelling outward, brightest where it is seen edge-on. */
    public static E dome(double x, double y, double z, float r0, float r1, int life, float[] c, float a) {
        E e = add(DOME, x, y, z, life, c, a);
        e.s0 = r0;
        e.s1 = r1;
        return e;
    }

    /** A column of light standing on a point: it snaps open and thins away. */
    public static E pillar(double x, double y, double z, float height, float radius, int life, float[] c, float a) {
        E e = add(PILLAR, x, y, z, life, c, a);
        e.s0 = radius;
        e.s1 = height;
        return e;
    }

    /** A soft ball of light. */
    public static E glow(double x, double y, double z, float radius, int life, float[] c, float a) {
        E e = add(GLOW, x, y, z, life, c, a);
        e.s0 = radius;
        return e;
    }

    /** Spikes of light bursting from a point, turning slowly. */
    public static E rays(double x, double y, double z, float radius, int n, int life, float[] c, float a) {
        E e = add(RAYS, x, y, z, life, c, a);
        e.s0 = radius;
        e.n = n;
        e.spin = 0.02F;
        return e;
    }

    /** Lightning from one point to another, forking, never the same for two ticks running. */
    public static E bolt(double ax, double ay, double az, double bx, double by, double bz, float width, int life, float[] c, float a) {
        E e = add(BOLT, ax, ay, az, life, c, a);
        e.bx = bx;
        e.by = by;
        e.bz = bz;
        e.w = width;
        return e;
    }

    /** A circle of power drawn on the ground: rings, marks and a star of lines, drawing itself in and turning. */
    public static E sigil(double x, double y, double z, float radius, int life, float[] c, float a) {
        E e = add(SIGIL, x, y, z, life, c, a);
        e.s0 = radius;
        e.spin = 0.012F;
        return e;
    }

    /** A star of light: four long points and four short. */
    public static E star(double x, double y, double z, float size, int life, float[] c, float a) {
        E e = add(STAR, x, y, z, life, c, a);
        e.s0 = size;
        return e;
    }

    /** Cracks of light running out along the ground from a point. */
    public static E cracks(double x, double y, double z, float radius, int n, int life, float[] c, float a) {
        E e = add(CRACKS, x, y, z, life, c, a);
        e.s0 = radius;
        e.n = n;
        return e;
    }

    /** Ribbons of light winding up round a column. */
    public static E helix(double x, double y, double z, float height, float radius, int strands, int life, float[] c, float a) {
        E e = add(HELIX, x, y, z, life, c, a);
        e.s0 = radius;
        e.s1 = height;
        e.n = strands;
        e.spin = 0.25F;
        return e;
    }

    // ------------------------------------------------------------------ sparks

    /** How many of something to make, by the density setting. */
    public static int n(int base) {
        return Math.max(1, Math.round(base * (float) (double) AstralConfig.VFX_DENSITY.get()));
    }

    private static RandomSource rnd() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null ? mc.level.random : RandomSource.create();
    }

    private static float tint(RandomSource r, float c) {
        return Math.min(1.0F, c + r.nextFloat() * 0.25F);
    }

    /** Sparks thrown every way from a point: streaks that fall, cooling from white. */
    public static void sparks(double x, double y, double z, int count, double speed, float[] c, float grav) {
        RandomSource r = rnd();
        for (int i = n(count); i > 0; i--) {
            double a = r.nextDouble() * Math.PI * 2, el = Math.asin(r.nextDouble() * 2.0 - 1.0), sp = speed * (0.35 + r.nextDouble() * 0.65);
            double dx = Math.cos(a) * Math.cos(el), dy = Math.sin(el), dz = Math.sin(a) * Math.cos(el);
            GlitterFx.emit(x + dx * 0.15, y + dy * 0.15, z + dz * 0.15, dx * sp, dy * sp + speed * 0.25, dz * sp,
                    0.035F + r.nextFloat() * 0.035F, 14 + r.nextInt(22), 1.0F, 1.0F, 1.0F, r.nextFloat() < 0.25F ? 0.8F : 0.0F)
                    .fly(0.93F, grav).streak(1.6F).cool(c[0], c[1], c[2]).wander(0.0F);
        }
    }

    /** Sparks thrown out flat along the ground (or whatever plane faces {@code up}). */
    public static void spray(double x, double y, double z, int count, double speed, float[] c) {
        RandomSource r = rnd();
        for (int i = n(count); i > 0; i--) {
            double a = r.nextDouble() * Math.PI * 2, sp = speed * (0.4 + r.nextDouble() * 0.6);
            GlitterFx.emit(x + Math.cos(a) * 0.2, y + r.nextDouble() * 0.15, z + Math.sin(a) * 0.2, Math.cos(a) * sp, 0.02 + r.nextDouble() * speed * 0.35, Math.sin(a) * sp,
                    0.035F + r.nextFloat() * 0.03F, 12 + r.nextInt(18), 1.0F, 1.0F, 1.0F, 0.2F)
                    .fly(0.9F, 0.012F).streak(1.8F).cool(c[0], c[1], c[2]).wander(0.0F);
        }
    }

    /** Slow glitter hanging in a ball about a point, some of it flashing into stars. */
    public static void dust(double x, double y, double z, int count, double radius, double drift, float[] c, float flare) {
        RandomSource r = rnd();
        for (int i = n(count); i > 0; i--) {
            double a = r.nextDouble() * Math.PI * 2, el = Math.asin(r.nextDouble() * 2.0 - 1.0), d = radius * Math.cbrt(r.nextDouble());
            double dx = Math.cos(a) * Math.cos(el), dy = Math.sin(el), dz = Math.sin(a) * Math.cos(el);
            GlitterFx.emit(x + dx * d, y + dy * d, z + dz * d, dx * drift, dy * drift + 0.006, dz * drift,
                    0.03F + r.nextFloat() * 0.04F, 30 + r.nextInt(40), tint(r, c[0]), tint(r, c[1]), c[2], r.nextFloat() < 0.4F ? flare : flare * 0.2F);
        }
    }

    /** Glitter rising in a column, as off a fire. */
    public static void embers(double x, double y, double z, int count, double radius, double rise, float[] c) {
        RandomSource r = rnd();
        for (int i = n(count); i > 0; i--) {
            double a = r.nextDouble() * Math.PI * 2, d = radius * Math.sqrt(r.nextDouble());
            GlitterFx.emit(x + Math.cos(a) * d, y + r.nextDouble() * 0.3, z + Math.sin(a) * d, r.nextGaussian() * 0.01, rise * (0.5 + r.nextDouble()), r.nextGaussian() * 0.01,
                    0.03F + r.nextFloat() * 0.04F, 30 + r.nextInt(50), tint(r, c[0]), tint(r, c[1]), c[2], r.nextFloat() < 0.3F ? 1.0F : 0.1F)
                    .fly(0.97F, -0.0015F);
        }
    }

    /** Light drawn in from all around to a point: streaks that arrive as their lives end. */
    public static void implode(double x, double y, double z, int count, double radius, float[] c) {
        RandomSource r = rnd();
        for (int i = n(count); i > 0; i--) {
            double a = r.nextDouble() * Math.PI * 2, el = Math.asin(r.nextDouble() * 2.0 - 1.0), d = radius * (0.5 + 0.5 * r.nextDouble());
            double dx = Math.cos(a) * Math.cos(el), dy = Math.sin(el), dz = Math.sin(a) * Math.cos(el);
            int life = 8 + r.nextInt(10);
            double sp = d / life;
            GlitterFx.emit(x + dx * d, y + dy * d, z + dz * d, -dx * sp, -dy * sp, -dz * sp,
                    0.035F + r.nextFloat() * 0.03F, life, c[0], c[1], c[2], 0.0F).fly(1.0F, 0.0F).streak(2.2F).cool(1.0F, 1.0F, 1.0F).wander(0.0F);
        }
    }

    /** Glitter winding up round a column. */
    public static void swirl(double x, double y, double z, int count, double radius, double height, float[] c) {
        RandomSource r = rnd();
        for (int i = n(count); i > 0; i--) {
            double a = r.nextDouble() * Math.PI * 2, h = r.nextDouble() * height;
            GlitterFx.emit(x + Math.cos(a) * radius, y + h, z + Math.sin(a) * radius, -Math.sin(a) * 0.09, 0.04 + r.nextDouble() * 0.04, Math.cos(a) * 0.09,
                    0.03F + r.nextFloat() * 0.035F, 18 + r.nextInt(20), tint(r, c[0]), tint(r, c[1]), c[2], 0.5F).fly(0.96F, 0.0F).streak(1.2F);
        }
    }

    // ------------------------------------------------------------------ whole moments

    /**
     * Something lands, bursts or is flung out hard: a flash, rings over the ground, a pillar, a swelling dome, cracks of
     * light and a shower of sparks, all {@code scale} times a strike you would stand four blocks back from.
     */
    public static void impact(double x, double y, double z, float scale, float[] c) {
        glow(x, y + 0.4 * scale, z, 2.6F * scale, 9, WHITE, 0.95F);
        glow(x, y + 0.4 * scale, z, 5.0F * scale, 16, c, 0.55F);
        star(x, y + 0.5 * scale, z, 4.2F * scale, 10, WHITE, 0.9F).spin(0.06F);
        rays(x, y + 0.3 * scale, z, 4.5F * scale, 12, 12, c, 0.6F);
        ring(x, y + 0.06, z, 0.3F * scale, 5.5F * scale, 0.9F * scale, 16, c, 0.85F);
        ring(x, y + 0.06, z, 0.2F * scale, 8.5F * scale, 0.5F * scale, 26, WHITE, 0.4F).after(2);
        ring(x, y + 0.06, z, 0.2F * scale, 3.2F * scale, 1.4F * scale, 12, WHITE, 0.6F);
        dome(x, y, z, 0.4F * scale, 4.2F * scale, 14, c, 0.5F).half();
        pillar(x, y, z, 9.0F * scale, 0.9F * scale, 18, c, 0.8F);
        cracks(x, y + 0.04, z, 4.5F * scale, 9, 50, c, 0.9F);
        sparks(x, y + 0.3, z, (int) (70 * scale), 0.55 * scale, c, 0.035F);
        spray(x, y + 0.1, z, (int) (50 * scale), 0.5 * scale, WHITE);
        embers(x, y, z, (int) (30 * scale), 1.6 * scale, 0.05, c);
        dust(x, y + 0.8 * scale, z, (int) (30 * scale), 1.5 * scale, 0.03, c, 1.0F);
    }

    /** Power let loose from a point in the air, with no ground under it: flash, shells, starburst, sparks. */
    public static void nova(double x, double y, double z, float scale, float[] c) {
        glow(x, y, z, 2.2F * scale, 8, WHITE, 0.9F);
        glow(x, y, z, 4.5F * scale, 16, c, 0.5F);
        star(x, y, z, 3.6F * scale, 10, WHITE, 0.85F).spin(0.05F);
        rays(x, y, z, 3.8F * scale, 14, 12, c, 0.55F);
        dome(x, y, z, 0.3F * scale, 3.6F * scale, 13, c, 0.55F);
        dome(x, y, z, 0.2F * scale, 5.4F * scale, 20, WHITE, 0.22F).after(2);
        sparks(x, y, z, (int) (60 * scale), 0.5 * scale, c, 0.02F);
        dust(x, y, z, (int) (40 * scale), 1.4 * scale, 0.04, c, 1.0F);
    }

    /** A quiet swell of power: a ring or two, a soft light, drifting glitter. For things that begin or settle. */
    public static void pulse(double x, double y, double z, float scale, float[] c) {
        glow(x, y + 0.5 * scale, z, 1.8F * scale, 12, c, 0.5F);
        ring(x, y + 0.06, z, 0.2F * scale, 2.6F * scale, 0.5F * scale, 16, c, 0.7F);
        ring(x, y + 0.06, z, 0.1F * scale, 3.8F * scale, 0.3F * scale, 24, WHITE, 0.3F).after(3);
        star(x, y + 0.6 * scale, z, 1.8F * scale, 9, WHITE, 0.7F);
        dust(x, y + 0.8 * scale, z, (int) (26 * scale), 1.0 * scale, 0.03, c, 0.8F);
        embers(x, y, z, (int) (14 * scale), 0.9 * scale, 0.04, c);
    }

    // ------------------------------------------------------------------ living and drawing

    static void tick(Minecraft mc) {
        if (LIVE.isEmpty() || mc.isPaused()) return;
        for (int i = LIVE.size() - 1; i >= 0; i--) {
            E e = LIVE.get(i);
            if (e.delay > 0) {
                e.delay--;
                continue;
            }
            if (++e.age >= e.life || (e.follow != null && e.follow.isRemoved())) LIVE.remove(i);
        }
    }

    static void reset() {
        LIVE.clear();
    }

    static int alive() {
        return LIVE.size();
    }

    /** A pen: where the eye is and which way it faces, and the buffer to draw into. */
    static final class Pen {
        VertexConsumer vc;
        Matrix4f m;
        double cx, cy, cz;
        Vector3f left, up;

        Pen(VertexConsumer vc, Matrix4f m, Camera cam) {
            this.vc = vc;
            this.m = m;
            Vec3 c = cam.getPosition();
            cx = c.x;
            cy = c.y;
            cz = c.z;
            left = cam.getLeftVector();
            up = cam.getUpVector();
        }
    }

    static void render(PoseStack ps, Camera cam, float pt) {
        if (LIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Pen p = new Pen(buffers.getBuffer(AstralRenderTypes.CORD), ps.last().pose(), cam);
        boolean stars = false;
        for (E e : LIVE) {
            if (e.delay > 0) continue;
            if (e.kind == STAR) {
                stars = true;
                continue;
            }
            draw(p, e, pt);
        }
        buffers.endBatch(AstralRenderTypes.CORD);
        if (!stars) return;
        VertexConsumer vc = buffers.getBuffer(GlitterFx.renderType());
        Matrix4f m = ps.last().pose();
        for (E e : LIVE) {
            if (e.kind != STAR || e.delay > 0) continue;
            place(e, pt);
            float t = (e.age + pt) / e.life;
            float k = fade(e, t);
            float size = e.s0 * (0.55F + 0.45F * Math.min(1.0F, t * 5.0F));
            float x = (float) (e.x - p.cx), y = (float) (e.y - p.cy), z = (float) (e.z - p.cz);
            starSprite(vc, m, cam, x, y, z, size, (e.age + pt) * e.spin + e.seed, e.r, e.g, e.b, e.a * k);
        }
        buffers.endBatch(GlitterFx.renderType());
    }

    /** A star sprite turned by {@code rot}: the long cross, a shorter one set across it, and a bright heart. */
    static void starSprite(VertexConsumer vc, Matrix4f m, Camera cam, float x, float y, float z, float size, float rot, float r, float g, float b, float a) {
        if (a <= 0.004F) return;
        Vector3f l = cam.getLeftVector(), u = cam.getUpVector();
        turned(vc, m, x, y, z, l, u, size, rot, r, g, b, a);
        turned(vc, m, x, y, z, l, u, size * 0.55F, rot + Mth.PI * 0.25F, r, g, b, a * 0.7F);
        GlitterFx.sprite(vc, m, cam, x, y, z, size * 0.45F, false, 1.0F, 1.0F, 1.0F, a);
    }

    private static void turned(VertexConsumer vc, Matrix4f m, float x, float y, float z, Vector3f l, Vector3f u, float s, float rot, float r, float g, float b, float a) {
        float c = Mth.cos(rot) * s, sn = Mth.sin(rot) * s;
        float ax = l.x() * c + u.x() * sn, ay = l.y() * c + u.y() * sn, az = l.z() * c + u.z() * sn;
        float bx = -l.x() * sn + u.x() * c, by = -l.y() * sn + u.y() * c, bz = -l.z() * sn + u.z() * c;
        t(vc, m, x + ax - bx, y + ay - by, z + az - bz, 0.5F, 1.0F, r, g, b, a);
        t(vc, m, x - ax - bx, y - ay - by, z - az - bz, 1.0F, 1.0F, r, g, b, a);
        t(vc, m, x - ax + bx, y - ay + by, z - az + bz, 1.0F, 0.0F, r, g, b, a);
        t(vc, m, x + ax + bx, y + ay + by, z + az + bz, 0.5F, 0.0F, r, g, b, a);
    }

    private static void place(E e, float pt) {
        if (e.follow == null) return;
        Vec3 at = e.follow.getPosition(pt);
        e.x = at.x;
        e.y = at.y + e.fy;
        e.z = at.z;
    }

    /** How bright it is at this point of its life: dying away from the start, or held and let go at the end. */
    private static float fade(E e, float t) {
        if (e.hold) return Math.min(1.0F, t * e.life / 6.0F) * Math.min(1.0F, (1.0F - t) * e.life / 14.0F);
        float k = 1.0F - t;
        return k * k * Math.min(1.0F, t * e.life / 1.5F);
    }

    private static void draw(Pen p, E e, float pt) {
        place(e, pt);
        float age = e.age + pt;
        float t = Mth.clamp(age / e.life, 0.0F, 1.0F);
        float k = fade(e, t);
        if (k <= 0.002F) return;
        float grow = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        switch (e.kind) {
            case RING -> {
                float rad = Mth.lerp(grow, e.s0, e.s1), w = e.w * (1.0F - 0.5F * t);
                Vec3[] uv = basis(e.nx, e.ny, e.nz);
                band(p, e.x, e.y, e.z, uv, Math.max(0.0F, rad - w), rad, e.r, e.g, e.b, 0.0F, e.a * k, 0.0F, Mth.TWO_PI);
                band(p, e.x, e.y, e.z, uv, rad, rad + w * 0.5F, e.r, e.g, e.b, e.a * k, 0.0F, 0.0F, Mth.TWO_PI);
                band(p, e.x, e.y, e.z, uv, Math.max(0.0F, rad - w * 0.12F), rad, 1.0F, 1.0F, 1.0F, 0.0F, e.a * k * 0.9F, 0.0F, Mth.TWO_PI);
                band(p, e.x, e.y, e.z, uv, rad, rad + w * 0.08F, 1.0F, 1.0F, 1.0F, e.a * k * 0.9F, 0.0F, 0.0F, Mth.TWO_PI);
            }
            case DOME -> shell(p, e.x, e.y, e.z, Mth.lerp(grow, e.s0, e.s1), e.r, e.g, e.b, e.a * k, e.half, age);
            case PILLAR -> {
                float open = Math.min(1.0F, age / 2.5F), thin = 1.0F - t * t;
                float rad = e.s0 * open * (0.25F + 0.75F * thin), a = e.a * Math.min(1.0F, k * 2.2F);
                column(p, e.x, e.y, e.z, e.s1, rad * 2.6F, e.r, e.g, e.b, a * 0.28F);
                column(p, e.x, e.y, e.z, e.s1, rad, e.r, e.g, e.b, a * 0.6F);
                column(p, e.x, e.y, e.z, e.s1, rad * 0.35F, 1.0F, 1.0F, 1.0F, a);
                flatDisc(p, e.x, e.y + 0.05, e.z, rad * 3.2F, e.r, e.g, e.b, a * 0.7F);
            }
            case GLOW -> {
                float rad = e.s0 * (0.6F + 0.6F * grow);
                ball(p, e.x, e.y, e.z, rad, e.r, e.g, e.b, e.a * k);
                ball(p, e.x, e.y, e.z, rad * 0.35F, 1.0F, 1.0F, 1.0F, e.a * k * (1.0F - t));
            }
            case RAYS -> {
                float rot = e.seed + age * e.spin;
                for (int i = 0; i < e.n; i++) {
                    float th = rot + Mth.TWO_PI * i / e.n + h(i * 31 + (int) e.seed) * 0.5F;
                    float len = e.s0 * (0.45F + 0.55F * h(i * 17 + (int) e.seed * 3)) * (0.5F + 0.5F * grow);
                    float dx = Mth.cos(th) * len, dy = Mth.sin(th) * len;
                    double ex = e.x + p.left.x() * dx + p.up.x() * dy, ey = e.y + p.left.y() * dx + p.up.y() * dy, ez = e.z + p.left.z() * dx + p.up.z() * dy;
                    line(p, e.x, e.y, e.z, ex, ey, ez, e.s0 * 0.045F, e.r, e.g, e.b, e.a * k, 0.0F);
                    line(p, e.x, e.y, e.z, ex, ey, ez, e.s0 * 0.014F, 1.0F, 1.0F, 1.0F, e.a * k, 0.0F);
                }
            }
            case BOLT -> lightning(p, e.x, e.y, e.z, e.bx, e.by, e.bz, e.w, e.r, e.g, e.b, e.a * Math.min(1.0F, (1.0F - t) * 2.0F),
                    (int) e.seed * 7 + (int) (age / 2.0F), 2);
            case SIGIL -> circle(p, e.x, e.y, e.z, e.s0, e.n, e.seed + age * e.spin, e.r, e.g, e.b, e.a, age, Math.min(1.0F, age / 6.0F) * Math.min(1.0F, (e.life - age) / 16.0F));
            case CRACKS -> {
                float a = e.a * (1.0F - t) * (1.0F - t) * Math.min(1.0F, age / 1.5F);
                for (int i = 0; i < e.n; i++) {
                    int s = (int) e.seed * 13 + i * 101;
                    float th = Mth.TWO_PI * (i + h(s) * 0.7F) / e.n, len = e.s0 * (0.45F + 0.55F * h(s + 1)) * Math.min(1.0F, age / 3.0F);
                    double px = e.x, pz = e.z;
                    int segs = 6;
                    for (int j = 1; j <= segs; j++) {
                        float f = j / (float) segs, bend = (h(s + j * 7) - 0.5F) * 0.9F;
                        double qx = e.x + Math.cos(th + bend * f) * len * f, qz = e.z + Math.sin(th + bend * f) * len * f;
                        float fa = a * (1.0F - f * 0.85F);
                        flatLine(p, px, e.y, pz, qx, e.y, qz, 0.16F * (1.0F - f * 0.6F), e.r, e.g, e.b, fa * 0.6F);
                        flatLine(p, px, e.y, pz, qx, e.y, qz, 0.045F * (1.0F - f * 0.5F), 1.0F, 1.0F, 1.0F, fa);
                        px = qx;
                        pz = qz;
                    }
                }
            }
            case HELIX -> {
                float a = e.a * Math.min(1.0F, k * 2.0F), climb = Math.min(1.0F, age / 8.0F);
                int segs = 40;
                for (int s = 0; s < e.n; s++) {
                    double px = 0, py = 0, pz = 0;
                    for (int j = 0; j <= segs; j++) {
                        float f = j / (float) segs;
                        float th = Mth.TWO_PI * s / e.n + f * 9.0F - age * e.spin;
                        float rad = e.s0 * (1.0F + 0.25F * Mth.sin(f * 7.0F + age * 0.2F));
                        double qx = e.x + Math.cos(th) * rad, qy = e.y + f * e.s1 * climb, qz = e.z + Math.sin(th) * rad;
                        if (j > 0) {
                            float fa = a * Math.min(1.0F, Math.min(f, 1.0F - f) * 5.0F);
                            line(p, px, py, pz, qx, qy, qz, 0.12F, e.r, e.g, e.b, fa * 0.5F, fa * 0.5F);
                            line(p, px, py, pz, qx, qy, qz, 0.035F, 1.0F, 1.0F, 1.0F, fa, fa);
                        }
                        px = qx;
                        py = qy;
                        pz = qz;
                    }
                }
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------------ shapes

    /** A number from 0 to 1 that is always the same for the same {@code n}. */
    static float h(int n) {
        n = (n << 13) ^ n;
        return ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) / 2147483647.0F;
    }

    /** Two unit vectors at right angles to the given one and to each other. */
    static Vec3[] basis(double nx, double ny, double nz) {
        Vec3 n = new Vec3(nx, ny, nz);
        Vec3 ref = Math.abs(ny) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = n.cross(ref).normalize();
        return new Vec3[] {u, n.cross(u).normalize()};
    }

    /** A soft strip from a to b, facing the eye: full light down its middle (aA at a, aB at b), none at its sides. */
    static void line(Pen p, double ax, double ay, double az, double bx, double by, double bz, float halfWidth, float r, float g, float b, float aA, float aB) {
        if (aA <= 0.003F && aB <= 0.003F) return;
        float x0 = (float) (ax - p.cx), y0 = (float) (ay - p.cy), z0 = (float) (az - p.cz);
        float x1 = (float) (bx - p.cx), y1 = (float) (by - p.cy), z1 = (float) (bz - p.cz);
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float mx = (x0 + x1) * 0.5F, my = (y0 + y1) * 0.5F, mz = (z0 + z1) * 0.5F;
        float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        float sl = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1.0E-6F) return;
        float q = halfWidth / sl;
        sx *= q;
        sy *= q;
        sz *= q;
        v(p.vc, p.m, x0 - sx, y0 - sy, z0 - sz, r, g, b, 0.0F);
        v(p.vc, p.m, x0, y0, z0, r, g, b, aA);
        v(p.vc, p.m, x1, y1, z1, r, g, b, aB);
        v(p.vc, p.m, x1 - sx, y1 - sy, z1 - sz, r, g, b, 0.0F);
        v(p.vc, p.m, x0, y0, z0, r, g, b, aA);
        v(p.vc, p.m, x0 + sx, y0 + sy, z0 + sz, r, g, b, 0.0F);
        v(p.vc, p.m, x1 + sx, y1 + sy, z1 + sz, r, g, b, 0.0F);
        v(p.vc, p.m, x1, y1, z1, r, g, b, aB);
    }

    /** A soft strip lying flat (on the ground). */
    static void flatLine(Pen p, double ax, double ay, double az, double bx, double by, double bz, float halfWidth, float r, float g, float b, float a) {
        if (a <= 0.003F) return;
        float x0 = (float) (ax - p.cx), y0 = (float) (ay - p.cy), z0 = (float) (az - p.cz);
        float x1 = (float) (bx - p.cx), y1 = (float) (by - p.cy), z1 = (float) (bz - p.cz);
        float dx = x1 - x0, dz = z1 - z0;
        float l = Mth.sqrt(dx * dx + dz * dz);
        if (l < 1.0E-6F) return;
        float sx = -dz / l * halfWidth, sz = dx / l * halfWidth;
        v(p.vc, p.m, x0 - sx, y0, z0 - sz, r, g, b, 0.0F);
        v(p.vc, p.m, x0, y0, z0, r, g, b, a);
        v(p.vc, p.m, x1, y1, z1, r, g, b, a);
        v(p.vc, p.m, x1 - sx, y1, z1 - sz, r, g, b, 0.0F);
        v(p.vc, p.m, x0, y0, z0, r, g, b, a);
        v(p.vc, p.m, x0 + sx, y0, z0 + sz, r, g, b, 0.0F);
        v(p.vc, p.m, x1 + sx, y1, z1 + sz, r, g, b, 0.0F);
        v(p.vc, p.m, x1, y1, z1, r, g, b, a);
    }

    /** Part of a flat ring in the plane of {@code uv}: from radius r0 (light a0) to r1 (light a1), round from angle t0 to t1. */
    static void band(Pen p, double x, double y, double z, Vec3[] uv, float r0, float r1, float r, float g, float b, float a0, float a1, float t0, float t1) {
        if ((a0 <= 0.003F && a1 <= 0.003F) || r1 <= 0.0F || t1 <= t0) return;
        int seg = Math.max(6, (int) (72 * (t1 - t0) / Mth.TWO_PI));
        float ox = (float) (x - p.cx), oy = (float) (y - p.cy), oz = (float) (z - p.cz);
        float ux = (float) uv[0].x, uy = (float) uv[0].y, uz = (float) uv[0].z, wx = (float) uv[1].x, wy = (float) uv[1].y, wz = (float) uv[1].z;
        float c0 = Mth.cos(t0), s0 = Mth.sin(t0);
        for (int i = 1; i <= seg; i++) {
            float th = t0 + (t1 - t0) * i / seg, c1 = Mth.cos(th), s1 = Mth.sin(th);
            float ax = ux * c0 + wx * s0, ay = uy * c0 + wy * s0, az = uz * c0 + wz * s0;
            float bx = ux * c1 + wx * s1, by = uy * c1 + wy * s1, bz = uz * c1 + wz * s1;
            v(p.vc, p.m, ox + ax * r0, oy + ay * r0, oz + az * r0, r, g, b, a0);
            v(p.vc, p.m, ox + ax * r1, oy + ay * r1, oz + az * r1, r, g, b, a1);
            v(p.vc, p.m, ox + bx * r1, oy + by * r1, oz + bz * r1, r, g, b, a1);
            v(p.vc, p.m, ox + bx * r0, oy + by * r0, oz + bz * r0, r, g, b, a0);
            c0 = c1;
            s0 = s1;
        }
    }

    /** A thin ring line in a plane: soft on both sides. */
    static void hoop(Pen p, double x, double y, double z, Vec3[] uv, float rad, float halfWidth, float r, float g, float b, float a, float t0, float t1) {
        band(p, x, y, z, uv, Math.max(0.0F, rad - halfWidth), rad, r, g, b, 0.0F, a, t0, t1);
        band(p, x, y, z, uv, rad, rad + halfWidth, r, g, b, a, 0.0F, t0, t1);
    }

    static final Vec3[] FLAT = {new Vec3(1, 0, 0), new Vec3(0, 0, 1)};

    /** A soft disc lying flat: full light at its heart, none at its rim. */
    static void flatDisc(Pen p, double x, double y, double z, float rad, float r, float g, float b, float a) {
        band(p, x, y, z, FLAT, 0.0F, rad * 0.4F, r, g, b, a, a * 0.4F, 0.0F, Mth.TWO_PI);
        band(p, x, y, z, FLAT, rad * 0.4F, rad, r, g, b, a * 0.4F, 0.0F, 0.0F, Mth.TWO_PI);
    }

    /** A soft ball of light, facing the eye. */
    static void ball(Pen p, double x, double y, double z, float rad, float r, float g, float b, float a) {
        if (a <= 0.003F || rad <= 0.0F) return;
        float ox = (float) (x - p.cx), oy = (float) (y - p.cy), oz = (float) (z - p.cz);
        int n = 24;
        float c0 = 1.0F, s0 = 0.0F;
        for (int i = 1; i <= n; i++) {
            float th = Mth.TWO_PI * i / n, c1 = Mth.cos(th), s1 = Mth.sin(th);
            float ax = (p.left.x() * c0 + p.up.x() * s0) * rad, ay = (p.left.y() * c0 + p.up.y() * s0) * rad, az = (p.left.z() * c0 + p.up.z() * s0) * rad;
            float bx = (p.left.x() * c1 + p.up.x() * s1) * rad, by = (p.left.y() * c1 + p.up.y() * s1) * rad, bz = (p.left.z() * c1 + p.up.z() * s1) * rad;
            v(p.vc, p.m, ox, oy, oz, r, g, b, a);
            v(p.vc, p.m, ox, oy, oz, r, g, b, a);
            v(p.vc, p.m, ox + bx * 0.4F, oy + by * 0.4F, oz + bz * 0.4F, r, g, b, a * 0.38F);
            v(p.vc, p.m, ox + ax * 0.4F, oy + ay * 0.4F, oz + az * 0.4F, r, g, b, a * 0.38F);
            v(p.vc, p.m, ox + ax * 0.4F, oy + ay * 0.4F, oz + az * 0.4F, r, g, b, a * 0.38F);
            v(p.vc, p.m, ox + bx * 0.4F, oy + by * 0.4F, oz + bz * 0.4F, r, g, b, a * 0.38F);
            v(p.vc, p.m, ox + bx, oy + by, oz + bz, r, g, b, 0.0F);
            v(p.vc, p.m, ox + ax, oy + ay, oz + az, r, g, b, 0.0F);
            c0 = c1;
            s0 = s1;
        }
    }

    /** A standing beam: bright at its foot, fading as it rises, soft at its sides. */
    static void column(Pen p, double x, double y, double z, float height, float halfWidth, float r, float g, float b, float a) {
        if (a <= 0.003F) return;
        line(p, x, y, z, x, y + height * 0.45, z, halfWidth, r, g, b, a, a * 0.7F);
        line(p, x, y + height * 0.45, z, x, y + height, z, halfWidth, r, g, b, a * 0.7F, 0.0F);
    }

    /** A sphere of light, brightest at its edges as seen from the eye, rippling faintly. */
    static void shell(Pen p, double x, double y, double z, float rad, float r, float g, float b, float a, boolean half, float time) {
        if (a <= 0.003F || rad <= 0.0F) return;
        int lat = half ? 8 : 14, lon = 28;
        float ox = (float) (x - p.cx), oy = (float) (y - p.cy), oz = (float) (z - p.cz);
        double top = half ? Math.PI * 0.5 : Math.PI;
        for (int i = 0; i < lat; i++) {
            double t0 = top * i / lat, t1 = top * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = Math.PI * 2 * j / lon, p1 = Math.PI * 2 * (j + 1) / lon;
                shellV(p, ox, oy, oz, rad, t0, p0, r, g, b, a, time);
                shellV(p, ox, oy, oz, rad, t1, p0, r, g, b, a, time);
                shellV(p, ox, oy, oz, rad, t1, p1, r, g, b, a, time);
                shellV(p, ox, oy, oz, rad, t0, p1, r, g, b, a, time);
            }
        }
    }

    private static void shellV(Pen p, float ox, float oy, float oz, float rad, double theta, double phi, float r, float g, float b, float a, float time) {
        float nx = (float) (Math.sin(theta) * Math.cos(phi)), ny = (float) Math.cos(theta), nz = (float) (Math.sin(theta) * Math.sin(phi));
        float x = ox + nx * rad, y = oy + ny * rad, z = oz + nz * rad;
        float tl = Mth.sqrt(x * x + y * y + z * z);
        float facing = tl < 1.0E-4F ? 1.0F : Math.abs((nx * x + ny * y + nz * z) / tl);
        float fres = 1.0F - facing;
        float bands = (float) Math.pow(Math.max(0.0, Math.sin(ny * 11.0 - time * 0.5)), 6.0);
        v(p.vc, p.m, x, y, z, r, g, b, a * Mth.clamp(0.05F + 0.95F * fres * fres + 0.12F * bands, 0.0F, 1.0F));
    }

    /**
     * Lightning from a to b: a white core in a coloured glow, bent at every joint and forking {@code forks} times. The
     * same {@code seed} draws the same bolt, so change it to make it flicker.
     */
    static void lightning(Pen p, double ax, double ay, double az, double bx, double by, double bz, float width, float r, float g, float b, float a, int seed, int forks) {
        if (a <= 0.003F) return;
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-3) return;
        int segs = Mth.clamp((int) (len * 1.6), 5, 28);
        Vec3[] uv = basis(dx / len, dy / len, dz / len);
        double amp = Math.min(1.6, len * 0.09);
        double px = ax, py = ay, pz = az;
        for (int i = 1; i <= segs; i++) {
            double f = i / (double) segs, env = Math.sin(f * Math.PI);
            double ju = (h(seed * 131 + i * 17) - 0.5) * 2.0 * amp * env, jw = (h(seed * 137 + i * 29) - 0.5) * 2.0 * amp * env;
            double qx = ax + dx * f + uv[0].x * ju + uv[1].x * jw, qy = ay + dy * f + uv[0].y * ju + uv[1].y * jw, qz = az + dz * f + uv[0].z * ju + uv[1].z * jw;
            line(p, px, py, pz, qx, qy, qz, width * 3.2F, r, g, b, a * 0.4F, a * 0.4F);
            line(p, px, py, pz, qx, qy, qz, width, 1.0F, 1.0F, 1.0F, a, a);
            if (forks > 0 && i > 1 && i < segs - 1 && h(seed * 149 + i * 41) < 0.22F) {
                double fl = len * (0.12 + 0.2 * h(seed + i * 53));
                double ox = (h(seed * 151 + i) - 0.5) * 2.0, oy = (h(seed * 157 + i) - 0.5) * 2.0, oz = (h(seed * 163 + i) - 0.5) * 2.0;
                lightning(p, qx, qy, qz, qx + (dx / len * 0.6 + ox) * fl, qy + (dy / len * 0.6 + oy) * fl, qz + (dz / len * 0.6 + oz) * fl,
                        width * 0.6F, r, g, b, a * 0.6F, seed * 31 + i, forks - 1);
            }
            px = qx;
            py = qy;
            pz = qz;
        }
    }

    /**
     * A circle of power on the ground, {@code show} of the way lit: two rings with marks between them, an inner ring
     * turning the other way, a star of lines with a small ring at each point, and a faint light under it all.
     */
    static void circle(Pen p, double ex, double y, double ez, float rad, int points, float rot, float cr, float cg, float cb, float alpha, float age, float show) {
        if (show <= 0.003F) return;
        float a = alpha * show;
        float sweep = Mth.TWO_PI * Math.min(1.0F, age / 14.0F);
        float pulse = 0.8F + 0.2F * Mth.sin(age * 0.35F);
        flatDisc(p, ex, y, ez, rad * 1.05F, cr, cg, cb, a * 0.16F * pulse);
        hoop(p, ex, y, ez, FLAT, rad, rad * 0.022F, cr, cg, cb, a, rot, rot + sweep);
        hoop(p, ex, y, ez, FLAT, rad, rad * 0.006F, 1.0F, 1.0F, 1.0F, a, rot, rot + sweep);
        hoop(p, ex, y, ez, FLAT, rad * 0.88F, rad * 0.012F, cr, cg, cb, a * 0.85F, -rot, -rot + sweep);
        hoop(p, ex, y, ez, FLAT, rad * 0.5F, rad * 0.012F, cr, cg, cb, a * 0.8F, -rot * 2.0F, -rot * 2.0F + sweep);
        hoop(p, ex, y, ez, FLAT, rad * 0.16F, rad * 0.014F, 1.0F, 1.0F, 1.0F, a * 0.8F, rot * 3.0F, rot * 3.0F + sweep);
        // marks between the two outer rings, some long, most short
        int marks = 48;
        for (int i = 0; i < marks; i++) {
            float th = rot + Mth.TWO_PI * i / marks;
            if (Mth.TWO_PI * i / marks > sweep) break;
            float r0 = rad * (i % 4 == 0 ? 0.885F : 0.915F), r1 = rad * 0.985F;
            flatLine(p, ex + Math.cos(th) * r0, y, ez + Math.sin(th) * r0, ex + Math.cos(th) * r1, y, ez + Math.sin(th) * r1, rad * 0.008F, cr, cg, cb, a * 0.9F);
        }
        // the star of lines, and a small ring at each of its points
        int n = Math.max(5, points), step = n % 2 == 0 ? n / 2 - 1 : n / 2;
        float drawn = Mth.clamp((age - 8.0F) / 14.0F, 0.0F, 1.0F);
        float sr = rad * 0.86F;
        for (int i = 0; i < n && drawn > 0.0F; i++) {
            float t0 = -rot + Mth.TWO_PI * i / n, t1 = -rot + Mth.TWO_PI * (i + step) / n;
            double ax = ex + Math.cos(t0) * sr, az = ez + Math.sin(t0) * sr, bx = ex + Math.cos(t1) * sr, bz = ez + Math.sin(t1) * sr;
            bx = ax + (bx - ax) * drawn;
            bz = az + (bz - az) * drawn;
            flatLine(p, ax, y, az, bx, y, bz, rad * 0.016F, cr, cg, cb, a * 0.75F);
            flatLine(p, ax, y, az, bx, y, bz, rad * 0.005F, 1.0F, 1.0F, 1.0F, a * 0.9F);
            hoop(p, ax, y, az, FLAT, rad * 0.06F, rad * 0.01F, 1.0F, 1.0F, 1.0F, a * drawn, 0.0F, Mth.TWO_PI);
            flatDisc(p, ax, y, az, rad * 0.05F, cr, cg, cb, a * drawn * pulse);
        }
    }

    static void v(VertexConsumer vc, Matrix4f m, float x, float y, float z, float r, float g, float b, float a) {
        a = Mth.clamp(a, 0.0F, 1.0F);
        vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();
    }

    private static void t(VertexConsumer vc, Matrix4f m, float x, float y, float z, float u, float w, float r, float g, float b, float a) {
        a = Mth.clamp(a, 0.0F, 1.0F);
        vc.vertex(m, x, y, z).uv(u, w).color(r, g, b, a).endVertex();
    }
}

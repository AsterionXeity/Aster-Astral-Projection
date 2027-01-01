package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralProjection;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Glitter: specks of light that drift slowly, twinkle, and now and then flash into a four-pointed star. Client-side
 * only, drawn with their own glow texture (made here, at first use) and added light, so they shine against the dark.
 */
public final class GlitterFx {
    /** A guard against running away with memory, not a budget: far more than any scene asks for. */
    private static final int MAX = 60000;
    private static final ResourceLocation TEX = AstralProjection.id("glint");
    private static RenderType type;

    /** One speck. What {@link #emit} hands back can be shaped further before its first tick. */
    public static final class Glint {
        double x, y, z, xo, yo, zo, vx, vy, vz;
        int age, life;
        float size, r, g, b, phase, rate, flare;
        float drag = 0.95F, grav, wander = 0.0015F, stretch, grow = 1.0F;
        float r2 = -1.0F, g2, b2;

        /** How much of its speed it keeps each tick (0.95 as dust in still air), and how hard it is pulled down. */
        public Glint fly(float drag, float grav) {
            this.drag = drag;
            this.grav = grav;
            return this;
        }

        /** Drawn as a streak along its flight, this many ticks of travel long. */
        public Glint streak(float ticks) {
            this.stretch = ticks;
            return this;
        }

        /** The colour it cools to by the end of its life. */
        public Glint cool(float r, float g, float b) {
            this.r2 = r;
            this.g2 = g;
            this.b2 = b;
            return this;
        }

        /** How many times its first size it has reached at the end of its life. */
        public Glint grow(float times) {
            this.grow = times;
            return this;
        }

        /** How much it strays from its path each tick (0.0015 as drifting dust; 0 flies true). */
        public Glint wander(float w) {
            this.wander = w;
            return this;
        }
    }

    private static Glint[] pool = new Glint[2048];
    private static int count, cursor;

    /**
     * One speck. {@code flare} is how readily it flashes into a star (0 never, 1 often); the colour is the light it
     * gives, white at its heart either way.
     */
    public static void spawn(double x, double y, double z, double vx, double vy, double vz, float size, int life, float r, float g, float b, float flare) {
        emit(x, y, z, vx, vy, vz, size, life, r, g, b, flare);
    }

    /** {@link #spawn}, handing the speck back to be shaped. */
    public static Glint emit(double x, double y, double z, double vx, double vy, double vz, float size, int life, float r, float g, float b, float flare) {
        Minecraft mc = Minecraft.getInstance();
        RandomSource rnd = mc.level != null ? mc.level.random : RandomSource.create();
        Glint p = new Glint();
        if (count < pool.length) {
            pool[count++] = p;
        } else if (pool.length < MAX) {
            pool = java.util.Arrays.copyOf(pool, Math.min(MAX, pool.length * 2));
            pool[count++] = p;
        } else {
            cursor = (cursor + 1) % MAX;
            pool[cursor] = p;
        }
        p.x = p.xo = x;
        p.y = p.yo = y;
        p.z = p.zo = z;
        p.vx = vx;
        p.vy = vy;
        p.vz = vz;
        p.life = Math.max(4, life);
        p.size = size;
        p.r = r;
        p.g = g;
        p.b = b;
        p.phase = rnd.nextFloat() * Mth.TWO_PI;
        p.rate = 0.12F + rnd.nextFloat() * 0.22F;
        p.flare = flare * (0.4F + rnd.nextFloat() * 0.6F);
        return p;
    }

    /** How many specks are alive. */
    static int alive() {
        return count;
    }

    static void tick(Minecraft mc) {
        if (count == 0 || mc.isPaused()) return;
        RandomSource rnd = mc.level != null ? mc.level.random : RandomSource.create();
        for (int i = 0; i < count; i++) {
            Glint p = pool[i];
            if (++p.age >= p.life) {
                pool[i] = pool[--count];
                pool[count] = null;
                i--;
                continue;
            }
            p.xo = p.x;
            p.yo = p.y;
            p.zo = p.z;
            p.x += p.vx;
            p.y += p.vy;
            p.z += p.vz;
            // dust in still air: it slows, and wanders a little
            p.vx *= p.drag;
            p.vy = p.vy * p.drag - p.grav;
            p.vz *= p.drag;
            if (p.wander > 0.0F) {
                p.vx += rnd.nextGaussian() * p.wander;
                p.vy += rnd.nextGaussian() * p.wander;
                p.vz += rnd.nextGaussian() * p.wander;
            }
        }
    }

    static void reset() {
        java.util.Arrays.fill(pool, 0, count, null);
        count = 0;
    }

    /** The glint texture (soft speck left, star right), made the first time it is asked for. */
    static ResourceLocation texture() {
        if (type == null) {
            Minecraft.getInstance().getTextureManager().register(TEX, new DynamicTexture(makeTexture()));
            type = AstralRenderTypes.glint(TEX);
        }
        return TEX;
    }

    /** The additive render type for the glint texture (made with it). */
    static RenderType renderType() {
        texture();
        return type;
    }

    static void render(PoseStack ps, Camera cam, float pt) {
        if (count == 0) return;
        Minecraft mc = Minecraft.getInstance();
        texture();
        Vec3 c = cam.getPosition();
        Vector3f left = cam.getLeftVector(), up = cam.getUpVector();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(type);
        Matrix4f m = ps.last().pose();
        for (int i = 0; i < count; i++) {
            Glint p = pool[i];
            float t = p.age + pt;
            float fade = Math.min(1.0F, t / Math.min(5.0F, p.life * 0.25F)) * Math.min(1.0F, (p.life - t) / Math.min(14.0F, p.life * 0.6F));
            if (fade <= 0.0F) continue;
            float tw = (float) Math.pow(Math.max(0.0, Math.sin(p.phase + t * p.rate)), 6.0);
            float x = (float) (Mth.lerp(pt, p.xo, p.x) - c.x), y = (float) (Mth.lerp(pt, p.yo, p.y) - c.y), z = (float) (Mth.lerp(pt, p.zo, p.z) - c.z);
            // right in front of the eyes a speck would blur into a big soft blot: let those fade away
            fade *= Mth.clamp((Mth.sqrt(x * x + y * y + z * z) - 0.5F) / 1.5F, 0.0F, 1.0F);
            if (fade <= 0.0F) continue;
            float q = t / p.life;
            float cr = p.r, cg = p.g, cb = p.b;
            if (p.r2 >= 0.0F) {
                cr = Mth.lerp(q, p.r, p.r2);
                cg = Mth.lerp(q, p.g, p.g2);
                cb = Mth.lerp(q, p.b, p.b2);
            }
            float size = p.size * Mth.lerp(q, 1.0F, p.grow);
            if (p.stretch > 0.0F) {
                // a streak: drawn along its flight, as long as it travels in that many ticks
                float vx = (float) p.vx * p.stretch, vy = (float) p.vy * p.stretch, vz = (float) p.vz * p.stretch;
                float sx = vy * z - vz * y, sy = vz * x - vx * z, sz = vx * y - vy * x;
                float sl = Mth.sqrt(sx * sx + sy * sy + sz * sz);
                if (sl > 1.0E-5F) {
                    float k = size / sl;
                    sx *= k;
                    sy *= k;
                    sz *= k;
                    float a = fade * (0.6F + 0.4F * tw);
                    v(vc, m, x + sx, y + sy, z + sz, 0.0F, 0.5F, cr, cg, cb, a);
                    v(vc, m, x - sx, y - sy, z - sz, 0.5F, 0.5F, cr, cg, cb, a);
                    v(vc, m, x - vx - sx, y - vy - sy, z - vz - sz, 0.5F, 1.0F, cr, cg, cb, 0.0F);
                    v(vc, m, x - vx + sx, y - vy + sy, z - vz + sz, 0.0F, 1.0F, cr, cg, cb, 0.0F);
                    quad(vc, m, x, y, z, left, up, size * 1.6F, 0.0F, 0.5F, Math.min(1.0F, cr + 0.3F), Math.min(1.0F, cg + 0.3F), Math.min(1.0F, cb + 0.3F), a);
                    continue;
                }
            }
            // the speck itself, brightening as it twinkles
            float s = size * (0.75F + 0.6F * tw);
            float a = fade * (0.45F + 0.55F * tw);
            quad(vc, m, x, y, z, left, up, s, 0.0F, 0.5F, Math.min(1.0F, cr + 0.25F * tw), Math.min(1.0F, cg + 0.25F * tw), Math.min(1.0F, cb + 0.25F * tw), a);
            // and the star it flashes into
            float star = tw * p.flare * fade;
            if (star > 0.02F) quad(vc, m, x, y, z, left, up, size * 4.5F * (0.5F + 0.5F * tw), 0.5F, 1.0F, cr, cg, cb, star);
        }
        buffers.endBatch(type);
    }

    /** A sprite from the glint texture facing the eye, for others' use: {@code star} picks the four-pointed star over the soft speck. */
    static void sprite(VertexConsumer vc, Matrix4f m, Camera cam, float x, float y, float z, float size, boolean star, float r, float g, float b, float a) {
        quad(vc, m, x, y, z, cam.getLeftVector(), cam.getUpVector(), size, star ? 0.5F : 0.0F, star ? 1.0F : 0.5F, r, g, b, a);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x, float y, float z, Vector3f left, Vector3f up, float s,
                             float u0, float u1, float r, float g, float b, float a) {
        float lx = left.x() * s, ly = left.y() * s, lz = left.z() * s;
        float ux = up.x() * s, uy = up.y() * s, uz = up.z() * s;
        v(vc, m, x + lx - ux, y + ly - uy, z + lz - uz, u0, 1.0F, r, g, b, a);
        v(vc, m, x - lx - ux, y - ly - uy, z - lz - uz, u1, 1.0F, r, g, b, a);
        v(vc, m, x - lx + ux, y - ly + uy, z - lz + uz, u1, 0.0F, r, g, b, a);
        v(vc, m, x + lx + ux, y + ly + uy, z + lz + uz, u0, 0.0F, r, g, b, a);
    }

    private static void v(VertexConsumer vc, Matrix4f m, float x, float y, float z, float u, float w, float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).uv(u, w).color(r, g, b, a).endVertex();
    }

    /** Left half: a soft round speck with a faint halo. Right half: a four-pointed star with fainter diagonals. White, its strength in alpha. */
    private static NativeImage makeTexture() {
        int n = 64;
        NativeImage img = new NativeImage(n * 2, n, false);
        double c = (n - 1) / 2.0;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double dx = x - c, dy = y - c, d = Math.sqrt(dx * dx + dy * dy);
                double dot = Math.exp(-Math.pow(d / 7.0, 2)) + 0.3 * Math.exp(-Math.pow(d / 17.0, 2));
                set(img, x, y, dot);
                double ax = Math.abs(dx) / c, ay = Math.abs(dy) / c;
                double rays = Math.exp(-Math.pow(dy / 1.3, 2)) * Math.pow(Math.max(0, 1 - ax), 2.2)
                        + Math.exp(-Math.pow(dx / 1.3, 2)) * Math.pow(Math.max(0, 1 - ay), 2.2);
                double u = (dx + dy) / Math.sqrt(2), w = (dx - dy) / Math.sqrt(2);
                double diag = 0.35 * (Math.exp(-Math.pow(u / 1.0, 2)) * Math.pow(Math.max(0, 1 - Math.abs(w) / (c * 0.55)), 2.5)
                        + Math.exp(-Math.pow(w / 1.0, 2)) * Math.pow(Math.max(0, 1 - Math.abs(u) / (c * 0.55)), 2.5));
                double core = Math.exp(-Math.pow(d / 3.5, 2)) + 0.25 * Math.exp(-Math.pow(d / 10.0, 2));
                set(img, n + x, y, rays + diag + core);
            }
        }
        return img;
    }

    private static void set(NativeImage img, int x, int y, double v) {
        int a = (int) Math.round(Mth.clamp(v, 0.0, 1.0) * 255.0);
        img.setPixelRGBA(x, y, (a << 24) | 0x00FFFFFF);
    }

    private GlitterFx() {}
}

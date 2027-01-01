package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.Tune;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryUtil;

/**
 * Specks of light that live on the graphics card. The game only says "a million of these, from here, like that" (an
 * {@link Emit}); the card itself makes them, moves them through the {@link #well force fields} of what is going on, lets
 * them bounce off the land ({@link Ground}) and draws them, in light brighter than white. The pool is a ring: when it is
 * full, the oldest go first.
 */
final class Motes {
    /** How a speck is drawn. */
    static final int GLOW = 0, SPARK = 1, CLOUD = 2, STAR = 3, SMOKE = 4, SHARD = 5;
    private static final int STRIDE = 12, SEGMENTS = 64, LOOKS = 256, EMIT_VECS = 7, MAX_EMITS = 2048;

    /** One kind of speck: its colours at birth and at death (1 is white, more shines), and how it moves. */
    static final class Look {
        final float[] v = new float[16];
        final int id;

        private Look(int kind, float[] from, float[] to) {
            System.arraycopy(from, 0, v, 0, 3);
            v[3] = kind;
            System.arraycopy(to, 0, v, 4, 3);
            v[15] = 1.0F; // how much force fields move it
            v[12] = 1.0F; // times its size at the end
            synchronized (ALL) {
                id = ALL.size();
                ALL.add(this);
            }
            changed = true;
        }

        /** How much it covers what is behind it: 0 only gives light. */
        Look cover(float a) {
            v[7] = a;
            return this;
        }

        /** Speed lost each second (1: two thirds of it), and how hard it falls (blocks per second each second; below 0 it rises). */
        Look fly(float drag, float gravity) {
            v[8] = drag;
            v[9] = gravity;
            return this;
        }

        /** Tossed about by the air. */
        Look toss(float t) {
            v[10] = t;
            return this;
        }

        /** Drawn as a streak along its flight, so many seconds of it long. */
        Look streak(float seconds) {
            v[11] = seconds;
            return this;
        }

        Look grow(float times) {
            v[12] = times;
            return this;
        }

        Look twinkle(float t) {
            v[13] = t;
            return this;
        }

        /** Keeps this much of its speed off the ground; below 0 the ground puts it out; 0 passes through. */
        Look bounce(float b) {
            v[14] = b;
            return this;
        }

        Look pulled(float p) {
            v[15] = p;
            return this;
        }
    }

    private static final List<Look> ALL = new ArrayList<>();
    private static boolean changed = true;

    static Look look(int kind, float[] from, float[] to) {
        return new Look(kind, from, to);
    }

    /** One release of specks, all at once or over a while. */
    static final class Emit {
        private final Look look;
        private double much;
        private int count, start;
        private double x, y, z;
        private float shape, r, ax, ay = 1.0F, az, spread = 1.0F, s0, s1, out, swirl, l0 = 1.0F, l1 = 2.0F, z0 = 0.1F, z1 = 0.2F, dx, dy, dz, over, len, late;

        private Emit(Look look, double count) {
            this.look = look;
            this.much = count;
        }

        Emit at(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        Emit at(Vec3 v) {
            return at(v.x, v.y, v.z);
        }

        /** Anywhere in a ball. */
        Emit ball(double r) {
            shape = 0;
            this.r = (float) r;
            return this;
        }

        /** On the skin of a ball. */
        Emit shell(double r) {
            shape = 1;
            this.r = (float) r;
            return this;
        }

        /** In a ring about an axis, {@code thick} (0..1) of its radius wide. */
        Emit ring(double r, double thick, double ax, double ay, double az) {
            shape = 2;
            this.r = (float) r;
            spread = (float) thick;
            return axis(ax, ay, az);
        }

        /** Along a line this long, in a tube so wide. */
        Emit line(double tube, double length, double ax, double ay, double az) {
            shape = 3;
            this.r = (float) tube;
            len = (float) length;
            return axis(ax, ay, az);
        }

        /** Out of a point (or small ball) in one direction; {@code spread} 0 is a needle, 1 half a ball. */
        Emit cone(double r, double spread, double ax, double ay, double az) {
            shape = 4;
            this.r = (float) r;
            this.spread = (float) spread;
            return axis(ax, ay, az);
        }

        /** Strands wound about a line this long, {@code loose} (0..1) how far specks stray from them; carried along at one speed. */
        Emit braid(double r, double length, double loose, double ax, double ay, double az) {
            shape = 6;
            this.r = (float) r;
            len = (float) length;
            spread = (float) loose;
            return axis(ax, ay, az);
        }

        /** In a ring on the land, whatever its height. */
        Emit land(double r, double thick) {
            shape = 5;
            this.r = (float) r;
            spread = (float) thick;
            return this;
        }

        private Emit axis(double ax, double ay, double az) {
            double l = Math.max(1.0E-6, Math.sqrt(ax * ax + ay * ay + az * az));
            this.ax = (float) (ax / l);
            this.ay = (float) (ay / l);
            this.az = (float) (az / l);
            return this;
        }

        /** Blocks a second, the way its shape points (outward from a ball, along a cone). */
        Emit speed(double a, double b) {
            s0 = (float) a;
            s1 = (float) b;
            return this;
        }

        /** More speed away from the middle, and round the axis. */
        Emit whirl(double out, double round) {
            this.out = (float) out;
            swirl = (float) round;
            return this;
        }

        /** Seconds. */
        Emit life(double a, double b) {
            l0 = (float) a;
            l1 = (float) b;
            return this;
        }

        Emit size(double a, double b) {
            z0 = (float) a;
            z1 = (float) b;
            return this;
        }

        Emit drift(double x, double y, double z) {
            dx = (float) x;
            dy = (float) y;
            dz = (float) z;
            return this;
        }

        /** Let go over so many seconds instead of at once, beginning {@code late} seconds from now. */
        Emit over(double seconds, double late) {
            over = (float) seconds;
            this.late = (float) late;
            return this;
        }

        void go() {
            // less than one a frame is one now and then
            count = (int) Math.min(Integer.MAX_VALUE / 4, much * Tune.DENSITY.get() + Math.random());
            if (count > 0 && !failed) QUEUE.add(this);
        }
    }

    static Emit emit(Look look, double count) {
        return new Emit(look, count);
    }

    private static final List<Emit> QUEUE = new ArrayList<>();

    // ------------------------------------------------------------------ force fields

    private static final int MAX_FIELDS = 16;
    private static final float[] FA = new float[MAX_FIELDS * 4], FB = new float[MAX_FIELDS * 4], FC = new float[MAX_FIELDS * 4];
    private static final double[][] FAT = new double[MAX_FIELDS][3];
    private static int fields;

    /** For this frame: draws specks in, {@code pull} blocks/s² at {@code reach}/4, round the axis as well, and eats those within {@code core}. */
    static void well(Vec3 at, double reach, double pull, double round, double core, Vec3 axis) {
        field(1, at, reach, pull, round, core, axis);
    }

    /** For this frame: a hole that pours out light, round its axis as it goes, and still draws in blocks as {@link #well} does. */
    static void spring(Vec3 at, double reach, double pull, double round, double core, Vec3 axis) {
        int i = fields;
        well(at, reach, pull, round, core, axis);
        if (fields > i) FC[i * 4 + 3] = 1.0F;
    }

    /** For this frame: a front of air at {@code radius}, {@code thick} blocks deep, that sweeps specks along with it. */
    static void front(Vec3 at, double radius, double thick, double push) {
        field(2, at, radius, push, 0, thick, new Vec3(0, 1, 0));
    }

    private static void field(int kind, Vec3 at, double reach, double pull, double round, double core, Vec3 axis) {
        if (fields >= MAX_FIELDS) return;
        int i = fields * 4;
        FAT[fields] = new double[] {at.x, at.y, at.z};
        FA[i + 3] = kind;
        FB[i] = (float) reach;
        FB[i + 1] = (float) pull;
        FB[i + 2] = (float) round;
        FB[i + 3] = (float) core;
        FC[i] = (float) axis.x;
        FC[i + 1] = (float) axis.y;
        FC[i + 2] = (float) axis.z;
        FC[i + 3] = 0.0F;
        fields++;
    }

    private static final Vec3[] DARK = new Vec3[4];
    private static final float[] DA = new float[16], DB = new float[16];
    private static int darks;

    /** For this frame: a hole with a horizon this wide. No speck shines across its shadow. */
    static void dark(Vec3 at, float r, Vec3 axis, boolean all) {
        if (darks >= DARK.length) return;
        int i = darks * 4;
        DARK[darks++] = at;
        DA[i + 3] = r;
        DB[i] = (float) axis.x;
        DB[i + 1] = (float) axis.y;
        DB[i + 2] = (float) axis.z;
        DB[i + 3] = all ? 1.0F : 0.0F;
    }

    static void clearFields() {
        fields = darks = 0;
    }

    static void uploadFields(Gl.Prog p, double ox, double oy, double oz) {
        for (int i = 0; i < fields; i++) {
            FA[i * 4] = (float) (FAT[i][0] - ox);
            FA[i * 4 + 1] = (float) (FAT[i][1] - oy);
            FA[i * 4 + 2] = (float) (FAT[i][2] - oz);
        }
        p.i("Fields", fields);
        if (fields > 0) p.v4("FieldA", FA).v4("FieldB", FB).v4("FieldC", FC);
    }

    // ------------------------------------------------------------------ the pool

    private static int size, cursor, now;
    private static final int[] state = new int[2], arrays = new int[2], lists = new int[2];
    private static int looksBuf, looksTex, emitBuf, emitTex;
    private static final double[] expiry = new double[SEGMENTS];
    private static double time;
    /** Where the card's own coordinates begin, in the world. */
    private static double ox, oy, oz;
    private static Gl.Prog sim, draw;
    static boolean failed;

    private static FloatBuffer emitData;

    static boolean alive() {
        return !QUEUE.isEmpty() || busyUntil > time;
    }

    private static double busyUntil = -1.0;

    /** For tests and /astral stats: about how many are flying. */
    static long flying() {
        long n = 0;
        for (double e : expiry) if (e > time) n += size / SEGMENTS;
        return n;
    }

    static int room() {
        return size;
    }

    static void forgetPrograms() {
        if (sim != null) sim.delete();
        if (draw != null) draw.delete();
        sim = draw = null;
        failed = false;
    }

    static void clear() {
        QUEUE.clear();
        busyUntil = -1.0;
        java.util.Arrays.fill(expiry, -1.0);
        if (size > 0) free();
    }

    private static void free() {
        for (int i = 0; i < 2; i++) {
            GL15.glDeleteBuffers(state[i]);
            GL30.glDeleteVertexArrays(arrays[i]);
            GL11.glDeleteTextures(lists[i]);
        }
        size = 0;
    }

    static int list(int buffer, int format) {
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, t);
        GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, format, buffer);
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, 0);
        return t;
    }

    /** Two buffers of {@code count} things of three vec4 each, all dead, and how to read them. */
    static void pool(int count, int[] state, int[] arrays, int[] lists) {
        for (int i = 0; i < 2; i++) {
            state[i] = GL15.glGenBuffers();
            arrays[i] = GL30.glGenVertexArrays();
            GlStateManager._glBindVertexArray(arrays[i]);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, state[i]);
            // zeros: age 0 of a life of 0
            java.nio.ByteBuffer none = MemoryUtil.memCalloc(1 << 20);
            long bytes = (long) count * STRIDE * 4L;
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, bytes, GL15.GL_DYNAMIC_COPY);
            for (long at = 0; at < bytes; at += none.capacity()) {
                none.limit((int) Math.min(none.capacity(), bytes - at));
                GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, at, none);
            }
            none.clear();
            MemoryUtil.memFree(none);
            for (int a = 0; a < 3; a++) {
                GL20.glEnableVertexAttribArray(a);
                GL20.glVertexAttribPointer(a, 4, GL11.GL_FLOAT, false, STRIDE * 4, a * 16L);
            }
            lists[i] = list(state[i], GL30.GL_RGBA32F);
        }
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        Gl.blankArray();
    }

    private static void prepare(Vec3 cam) throws IOException {
        if (sim == null) {
            sim = Gl.program("motes_sim.vsh", null, new String[] {"P", "V", "M"}, "oP", "oV", "oM");
            draw = Gl.program("motes.vsh", "motes.fsh", new String[0]);
        }
        int most = GL11.glGetInteger(GL31.GL_MAX_TEXTURE_BUFFER_SIZE) / 3;
        int want = Mth.clamp(Tune.PARTICLES.i(), SEGMENTS * 16, most);
        want -= want % SEGMENTS;
        if (want != size) {
            if (size > 0) free();
            pool(want, state, arrays, lists);
            size = want;
            cursor = now = 0;
            java.util.Arrays.fill(expiry, -1.0);
        }
        if (looksBuf == 0) {
            looksBuf = GL15.glGenBuffers();
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, looksBuf);
            GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, LOOKS * 64L, GL15.GL_DYNAMIC_DRAW);
            looksTex = list(looksBuf, GL30.GL_RGBA32F);
            emitBuf = GL15.glGenBuffers();
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, emitBuf);
            GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, MAX_EMITS * EMIT_VECS * 16L, GL15.GL_STREAM_DRAW);
            emitTex = list(emitBuf, GL30.GL_RGBA32F);
            emitData = MemoryUtil.memAllocFloat(MAX_EMITS * EMIT_VECS * 4);
        }
        if (changed) {
            changed = false;
            FloatBuffer b = MemoryUtil.memAllocFloat(ALL.size() * 16);
            for (Look l : ALL) b.put(l.v);
            b.flip();
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, looksBuf);
            GL15.glBufferSubData(GL31.GL_TEXTURE_BUFFER, 0L, b);
            MemoryUtil.memFree(b);
        }
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, 0);
        if (busyUntil <= time) {
            ox = Mth.floor(cam.x);
            oy = Mth.floor(cam.y);
            oz = Mth.floor(cam.z);
        }
    }

    private static int emits, freshFrom, freshCount;

    private static void release() {
        emitData.clear();
        freshFrom = cursor;
        long fresh = 0;
        emits = 0;
        for (Emit e : QUEUE) {
            if (emits >= MAX_EMITS) break;
            int n = Math.min(e.count, size);
            e.start = cursor;
            cursor = (int) ((cursor + (long) n) % size);
            fresh += n;
            emits++;
            emitData.put(e.start).put(n).put(e.shape).put(e.look.id);
            emitData.put((float) (e.x - ox)).put((float) (e.y - oy)).put((float) (e.z - oz)).put(e.r);
            emitData.put(e.ax).put(e.ay).put(e.az).put(e.spread);
            emitData.put(e.s0).put(e.s1).put(e.out).put(e.swirl);
            emitData.put(e.l0).put(e.l1).put(e.z0).put(e.z1);
            emitData.put(e.dx).put(e.dy).put(e.dz).put(e.over);
            emitData.put(e.len).put(e.late).put((float) Math.random() * 1000.0F).put(0.0F);
            double until = time + e.l1 + e.over + e.late + 0.3;
            busyUntil = Math.max(busyUntil, until);
            int seg = size / SEGMENTS, a = e.start / seg, k = (e.start % seg + n - 1) / seg;
            for (int i = 0; i <= Math.min(k, SEGMENTS - 1); i++) expiry[(a + i) % SEGMENTS] = Math.max(expiry[(a + i) % SEGMENTS], until);
        }
        QUEUE.clear();
        freshCount = (int) Math.min(size, fresh);
        emitData.flip();
        if (emits > 0) {
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, emitBuf);
            GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, MAX_EMITS * EMIT_VECS * 16L, GL15.GL_STREAM_DRAW);
            GL15.glBufferSubData(GL31.GL_TEXTURE_BUFFER, 0L, emitData);
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, 0);
        }
    }

    /** Moves everything on by {@code dt} seconds. State put away ({@link Gl#begin}). */
    static void step(Vec3 cam, float dt) {
        if (failed || !alive()) return;
        try {
            prepare(cam);
        } catch (IOException ex) {
            failed = true;
            QUEUE.clear();
            AstralProjection.LOG.warn("No specks of light from the graphics card", ex);
            return;
        }
        time += dt;
        release();
        sim.use();
        Gl.bind(0, Ground.texture());
        Gl.bindList(1, looksTex);
        Gl.bindList(2, emitTex);
        sim.i("Land", 0).i("Looks", 1).i("Emits", 2).i("EmitCount", emits).i("Fresh", freshFrom, freshCount).i("Size", size).f("Dt", dt).f("Time", (float) (time % 1000.0));
        sim.f("Origin", (float) Math.floorMod((long) ox, 65536L), (float) oy, (float) Math.floorMod((long) oz, 65536L));
        uploadFields(sim, ox, oy, oz);
        GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);
        GlStateManager._glBindVertexArray(arrays[now]);
        eachRun((first, count) -> {
            GL30.glBindBufferRange(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, state[1 - now], first * STRIDE * 4L, count * STRIDE * 4L);
            GL30.glBeginTransformFeedback(GL11.GL_POINTS);
            GL11.glDrawArrays(GL11.GL_POINTS, first, count);
            GL30.glEndTransformFeedback();
        });
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
        GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
        now = 1 - now;
        Gl.blankArray();
    }

    private interface Run {
        void go(int first, int count);
    }

    /** The stretches of the ring that have anything alive in them. */
    private static void eachRun(Run r) {
        int seg = size / SEGMENTS;
        for (int i = 0; i < SEGMENTS; ) {
            // a little past the end, so that both buffers know they are dead
            if (expiry[i] + 0.5 < time) {
                i++;
                continue;
            }
            int from = i;
            while (i < SEGMENTS && expiry[i] + 0.5 >= time) i++;
            r.go(from * seg, (i - from) * seg);
        }
    }

    /** Draws them into the picture bound, against the depth given. */
    static void render(Matrix4f projView, Matrix4f proj, Vec3 cam, org.joml.Vector3f right, org.joml.Vector3f up, int depthTex, int w, int h) {
        if (failed || draw == null || size == 0 || busyUntil <= time) return;
        draw.use();
        Gl.bind(0, depthTex);
        Gl.bindList(1, looksTex);
        Gl.bindList(2, lists[now]);
        draw.i("Depth", 0).i("Looks", 1).i("State", 2).mat("ProjView", projView).f("Off", (float) (ox - cam.x), (float) (oy - cam.y), (float) (oz - cam.z));
        draw.f("Right", right.x(), right.y(), right.z()).f("Up", up.x(), up.y(), up.z()).f("View", w, h, proj.m11() * h * 0.5F, 0.0F);
        draw.f("Lens", proj.m22(), proj.m32()).f("Time", (float) (time % 1000.0));
        for (int i = 0; i < darks; i++) {
            DA[i * 4] = (float) (DARK[i].x - cam.x);
            DA[i * 4 + 1] = (float) (DARK[i].y - cam.y);
            DA[i * 4 + 2] = (float) (DARK[i].z - cam.z);
        }
        draw.i("Darks", darks);
        if (darks > 0) draw.v4("Dark", DA).v4("DarkAxis", DB);
        Gl.blend();
        eachRun((first, count) -> GL11.glDrawArrays(GL11.GL_TRIANGLES, first * 6, count * 6));
        GlStateManager._disableBlend();
        Gl.bindList(2, 0);
        Gl.bindList(1, 0);
    }

    static double seconds() {
        return time;
    }

    private Motes() {}
}

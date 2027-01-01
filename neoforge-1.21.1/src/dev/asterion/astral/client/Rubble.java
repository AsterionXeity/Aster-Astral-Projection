package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.Tune;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryUtil;

/**
 * Blocks torn out of the land, by the thousand: real blocks with their own pictures, thrown in arcs, turning, bouncing off
 * the ground and lying there a while. They fly on the graphics card like {@link Motes}; the game only says which and how fast.
 */
final class Rubble {
    private static final int STRIDE = 12, SEGMENTS = 64, KINDS = 4096;

    private static int size, cursor, now;
    private static final int[] state = new int[2], arrays = new int[2], lists = new int[2];
    private static final double[] expiry = new double[SEGMENTS];
    private static double time, busyUntil = -1.0, ox, oy, oz;
    private static Gl.Prog sim, draw;
    static boolean failed;

    private static final Map<Long, Integer> KNOWN = new HashMap<>();
    private static int kindsBuf, kindsTex, kindsSent;
    private static float[] kinds = new float[KINDS * 16];

    /** Waiting to be thrown: place (three doubles would be lost on a float, so from {@link #ox}), speed, and the rest. */
    private static float[] fresh = new float[STRIDE * 4096];
    private static int waiting;
    /** How light the sky is, 0 to 1. */
    static float day = 1.0F;

    private Rubble() {}

    static boolean alive() {
        return waiting > 0 || busyUntil > time;
    }

    static int room() {
        return size;
    }

    static long flying() {
        long n = 0;
        for (double e : expiry) if (e > time) n += size / SEGMENTS;
        return n;
    }

    static void forgetPrograms() {
        if (sim != null) sim.delete();
        if (draw != null) draw.delete();
        sim = draw = null;
        failed = false;
        KNOWN.clear(); // the pictures have moved
        kindsSent = 0;
    }

    static void clear() {
        waiting = 0;
        busyUntil = -1.0;
        java.util.Arrays.fill(expiry, -1.0);
        KNOWN.clear();
        kindsSent = 0;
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

    // ------------------------------------------------------------------ what it looks like

    private static TextureAtlasSprite face(BakedModel m, BlockState st, Direction d, RandomSource r, int[] tinted) {
        List<BakedQuad> q = m.getQuads(st, d, r);
        if (q.isEmpty()) return m.getParticleIcon();
        if (q.get(0).isTinted()) tinted[0]++;
        return q.get(0).getSprite();
    }

    private static int kind(ClientLevel level, BlockState st, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        int col = mc.getBlockColors().getColor(st, level, pos, 0);
        long key = ((long) net.minecraft.world.level.block.Block.getId(st) << 32) | (col & 0xF8F8F8L); // near enough the same green is the same
        Integer had = KNOWN.get(key);
        if (had != null) return had;
        int i = KNOWN.size() % KINDS;
        if (KNOWN.size() >= KINDS) KNOWN.values().removeIf(v -> v == i);
        BakedModel m = mc.getBlockRenderer().getBlockModel(st);
        RandomSource r = RandomSource.create(42L);
        int[] top = new int[1], side = new int[1];
        TextureAtlasSprite[] s = {face(m, st, Direction.UP, r, top), face(m, st, Direction.NORTH, r, side), face(m, st, Direction.DOWN, r, new int[1])};
        for (int f = 0; f < 3; f++) {
            kinds[i * 16 + f * 4] = s[f].getU0();
            kinds[i * 16 + f * 4 + 1] = s[f].getV0();
            kinds[i * 16 + f * 4 + 2] = s[f].getU1();
            kinds[i * 16 + f * 4 + 3] = s[f].getV1();
        }
        kinds[i * 16 + 12] = (col >> 16 & 255) / 255.0F;
        kinds[i * 16 + 13] = (col >> 8 & 255) / 255.0F;
        kinds[i * 16 + 14] = (col & 255) / 255.0F;
        kinds[i * 16 + 15] = col == -1 ? 0.0F : side[0] > 0 ? 3.0F : top[0] > 0 ? 1.0F : 0.0F;
        KNOWN.put(key, i);
        kindsSent = 0;
        return i;
    }

    // ------------------------------------------------------------------ throwing

    /** One block, from its own place, this fast (blocks per second), {@code late} seconds from now; {@code heat} 0..1 glows as it flies. */
    static void toss(ClientLevel level, BlockState st, BlockPos pos, double vx, double vy, double vz, double life, double size, float heat, double late) {
        if (failed) return;
        if (!alive()) {
            Vec3 c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            ox = Mth.floor(c.x);
            oy = Mth.floor(c.y);
            oz = Mth.floor(c.z);
        }
        if (waiting >= Math.max(1024, Tune.DEBRIS.i())) return;
        if ((waiting + 1) * STRIDE > fresh.length) fresh = java.util.Arrays.copyOf(fresh, fresh.length * 2);
        int i = waiting++ * STRIDE;
        // the light where it lay: of the sky (as bright as the hour), or of lamps
        BlockPos up = pos.above();
        float sky = level.getBrightness(LightLayer.SKY, up) / 15.0F * day, lamp = level.getBrightness(LightLayer.BLOCK, up) / 15.0F;
        float lit = Mth.clamp(Math.max(Math.max(sky, lamp), 0.25F), 0.0F, 1.0F);
        fresh[i] = (float) (pos.getX() + 0.5 - ox);
        fresh[i + 1] = (float) (pos.getY() + 0.5 - oy);
        fresh[i + 2] = (float) (pos.getZ() + 0.5 - oz);
        fresh[i + 3] = (float) -late;
        fresh[i + 4] = (float) vx;
        fresh[i + 5] = (float) vy;
        fresh[i + 6] = (float) vz;
        fresh[i + 7] = (float) life;
        fresh[i + 8] = kind(level, st, pos) + lit * 0.95F;
        fresh[i + 9] = (float) size;
        fresh[i + 10] = Math.round(heat * 100.0F) + level.random.nextFloat() * 0.999F;
        fresh[i + 11] = 0.0F;
    }

    private static void prepare() throws IOException {
        if (sim == null) {
            sim = Gl.program("rubble_sim.vsh", null, new String[] {"P", "V", "M"}, "oP", "oV", "oM");
            draw = Gl.program("rubble.vsh", "rubble.fsh", new String[0]);
        }
        int want = Mth.clamp(Tune.DEBRIS.i(), SEGMENTS * 16, GL11.glGetInteger(GL31.GL_MAX_TEXTURE_BUFFER_SIZE) / 3);
        want -= want % SEGMENTS;
        if (want != size) {
            if (size > 0) free();
            Motes.pool(want, state, arrays, lists);
            size = want;
            cursor = now = 0;
            java.util.Arrays.fill(expiry, -1.0);
        }
        if (kindsBuf == 0) {
            kindsBuf = GL15.glGenBuffers();
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, kindsBuf);
            GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, KINDS * 64L, GL15.GL_DYNAMIC_DRAW);
            kindsTex = Motes.list(kindsBuf, GL30.GL_RGBA32F);
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, 0);
        }
    }

    private static void send() {
        if (kindsSent == 0 && !KNOWN.isEmpty()) {
            FloatBuffer b = MemoryUtil.memAllocFloat(Math.min(KINDS, KNOWN.size()) * 16);
            b.put(kinds, 0, b.capacity()).flip();
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, kindsBuf);
            GL15.glBufferSubData(GL31.GL_TEXTURE_BUFFER, 0L, b);
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, 0);
            MemoryUtil.memFree(b);
            kindsSent = 1;
        }
        int n = Math.min(waiting, size), from = 0;
        if (n > 0) {
            FloatBuffer b = MemoryUtil.memAllocFloat(n * STRIDE);
            b.put(fresh, 0, n * STRIDE).flip();
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, state[now]);
            int seg = size / SEGMENTS;
            while (from < n) {
                int k = Math.min(n - from, size - cursor);
                b.position(from * STRIDE).limit((from + k) * STRIDE);
                GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, cursor * STRIDE * 4L, b);
                for (int j = 0; j < k; j++) {
                    int o = (from + j) * STRIDE;
                    double until = time + fresh[o + 7] - fresh[o + 3] + 0.3;
                    int s = (cursor + j) / seg;
                    if (until > expiry[s]) expiry[s] = until;
                    if (until > busyUntil) busyUntil = until;
                }
                cursor = (cursor + k) % size;
                from += k;
            }
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            MemoryUtil.memFree(b);
        }
        waiting = 0;
    }

    static void step(float dt) {
        if (failed || !alive()) return;
        try {
            prepare();
        } catch (IOException ex) {
            failed = true;
            waiting = 0;
            AstralProjection.LOG.warn("No flying blocks from the graphics card", ex);
            return;
        }
        send();
        time += dt;
        sim.use();
        Gl.bind(0, Ground.texture());
        sim.i("Land", 0).f("Dt", dt).f("Origin", (float) Math.floorMod((long) ox, 65536L), (float) oy, (float) Math.floorMod((long) oz, 65536L));
        Motes.uploadFields(sim, ox, oy, oz);
        GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);
        GlStateManager._glBindVertexArray(arrays[now]);
        int seg = size / SEGMENTS;
        for (int i = 0; i < SEGMENTS; i++) {
            if (expiry[i] + 0.5 < time) continue;
            GL30.glBindBufferRange(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, state[1 - now], (long) i * seg * STRIDE * 4L, (long) seg * STRIDE * 4L);
            GL30.glBeginTransformFeedback(GL11.GL_POINTS);
            GL11.glDrawArrays(GL11.GL_POINTS, i * seg, seg);
            GL30.glEndTransformFeedback();
        }
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
        GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
        now = 1 - now;
        Gl.blankArray();
    }

    /** Draws them into the world as it stands, hiding and hidden like any block. */
    static void render(Matrix4f projView, Vec3 cam, Vec3 sun, float[] glow) {
        if (failed || draw == null || size == 0 || busyUntil <= time) return;
        draw.use();
        Gl.bind(0, Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS).getId());
        Gl.bindList(1, lists[now]);
        Gl.bindList(2, kindsTex);
        draw.i("Blocks", 0).i("State", 1).i("Kinds", 2).mat("ProjView", projView).f("Off", (float) (ox - cam.x), (float) (oy - cam.y), (float) (oz - cam.z));
        draw.f("Sun", (float) sun.x, (float) sun.y, (float) sun.z).f("Glow", glow[0], glow[1], glow[2], 1.0F);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        GlStateManager._depthMask(true);
        int seg = size / SEGMENTS;
        for (int i = 0; i < SEGMENTS; i++) if (expiry[i] > time) GL11.glDrawArrays(GL11.GL_TRIANGLES, i * seg * 36, seg * 36);
        GlStateManager._depthMask(false);
        GlStateManager._disableDepthTest();
        Gl.bindList(2, 0);
        Gl.bindList(1, 0);
    }
}

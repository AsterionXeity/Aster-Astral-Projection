package dev.asterion.astral.client;

import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.Tune;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * What winds into a hole, or pours out of one: threads of light made of specks that each run their own way round, faster the further in, and
 * seen bent about the hole as its disc is. Nothing is kept of them; the graphics card works out where they are.
 */
final class Swarm {
    private record One(Vec3 at, Vec3 axis, float r, int count, int seed, float flow, float[] path, float[] thread, float[] look) {}

    private static final List<One> ONES = new ArrayList<>();
    private static Gl.Prog prog;
    private static boolean failed;
    private static float flow;

    /** For this frame: all that winds into a hole this wide. {@code much} is how bright, {@code outer} how far its disc goes. */
    static void hole(Vec3 at, Vec3 axis, float r, float outer, float much, boolean out) {
        flow = out ? -1.0F : 1.0F;
        if (much < 0.01F || r < 0.02F) return;
        int seed = 17;
        // the disc: short, fine threads, close together, drawn apart as the inner ones overtake the outer
        add(at, axis, r, 300_000, seed, new float[] {outer * 1.06F, 2.75F, 2.3F, 8.0F}, new float[] {60, 0.07F, 0.016F, 0.035F}, new float[] {0.011F, 0.46F * much, 0.030F, 0.25F});
        // brighter knots among them
        add(at, axis, r, 24_000, seed + 1, new float[] {outer * 0.95F, 2.75F, 2.3F, 6.5F}, new float[] {12, 0.05F, 0.02F, 0.05F}, new float[] {0.020F, 0.80F * much, 0.045F, 0.5F});
        // long streamers from far off, from above and below as well, sinking into the disc
        add(at, axis, r, 260_000, seed + 2, new float[] {outer * 2.6F, outer * 0.42F, 2.1F, 9.0F}, new float[] {800, 0.42F, 0.016F, 0.30F}, new float[] {0.013F, 0.60F * much, 0.060F, 0.35F});
        // and loose dust all between
        add(at, axis, r, 60_000, seed + 3, new float[] {outer * 2.7F, outer * 0.35F, 1.9F, 7.0F}, new float[] {3, 0.10F, 0.10F, 0.45F}, new float[] {0.011F, 0.50F * much, 0.040F, 0.6F});
    }

    private static void add(Vec3 at, Vec3 axis, float r, int count, int seed, float[] path, float[] thread, float[] look) {
        // one small enough to hold needs fewer to look as thick
        double share = Math.min(4.0, Tune.PARTICLES.get() / 1_000_000.0) * Math.max(0.3, Math.min(1.0, r / 0.6));
        ONES.add(new One(at, axis, r, (int) (count * share), seed, flow, path, thread, look));
    }

    static void clear() {
        ONES.clear();
    }

    static void forgetPrograms() {
        if (prog != null) prog.delete();
        prog = null;
        failed = false;
    }

    static void render(Matrix4f projView, Matrix4f proj, Vec3 cam, org.joml.Vector3f right, org.joml.Vector3f up, int depthTex, int h, float[] hot, float[] warm, float[] cold) {
        if (ONES.isEmpty() || failed) return;
        if (prog == null) {
            try {
                prog = Gl.program("swarm.vsh", "swarm.fsh", new String[0]);
            } catch (IOException ex) {
                failed = true;
                AstralProjection.LOG.warn("What winds into holes could not be drawn", ex);
                return;
            }
        }
        prog.use();
        Gl.blankArray();
        Gl.bind(0, depthTex);
        prog.i("Depth", 0).mat("ProjView", projView).f("Lens", proj.m22(), proj.m32()).f("Pixel", proj.m11() * h * 0.5F).f("Time", (float) (Lumen.clock() % 3600.0));
        prog.f("Right", right.x(), right.y(), right.z()).f("Up", up.x(), up.y(), up.z());
        prog.f("Hot", hot[0], hot[1], hot[2]).f("Warm", warm[0], warm[1], warm[2]).f("Cold", cold[0], cold[1], cold[2]);
        Gl.blend();
        for (One o : ONES) {
            prog.f("At", (float) (o.at.x - cam.x), (float) (o.at.y - cam.y), (float) (o.at.z - cam.z)).f("Axis", (float) o.axis.x, (float) o.axis.y, (float) o.axis.z).f("R", o.r).f("Seed", o.seed).f("Flow", o.flow);
            four("Path", o.path);
            four("Thread", o.thread);
            four("Look", o.look);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, o.count * 6);
        }
        com.mojang.blaze3d.platform.GlStateManager._disableBlend();
    }

    private static void four(String n, float[] v) {
        prog.f(n, v[0], v[1], v[2], v[3]);
    }

    private Swarm() {}
}

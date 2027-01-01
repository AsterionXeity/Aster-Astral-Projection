package dev.asterion.astral.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.Tune;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The renderer of the great effects. When the world is drawn it moves the specks and blocks in flight on and draws the
 * blocks into it; when the screen effects are done it takes the picture into high dynamic range, draws suns, holes,
 * bursts and specks of light into that, lets what is brighter than white bleed, and bends, splits and grades the result
 * back onto the screen. It works on the finished picture and its depth, so it looks the same under any shader pack.
 */
public final class Lumen {
    static final float[] WHITE = {1.0F, 0.97F, 1.0F}, HOT = {0.62F, 0.7F, 1.0F}, VIOLET = {0.62F, 0.3F, 1.0F}, PINK = {1.0F, 0.32F, 0.85F}, DEEP = {0.2F, 0.07F, 0.75F}, CYAN = {0.3F, 0.85F, 1.0F};

    /** Something drawn by a screen-filling program: a hole, a sun, a burst, a dome. Set anew each frame. */
    private record Body(String program, Vec3 at, Consumer<Gl.Prog> set) {}

    private static final List<Body> BODIES = new ArrayList<>();
    private static final Map<String, Gl.Prog> PROGRAMS = new HashMap<>();
    private static Object loadedWith;
    private static boolean broken;

    private static Gl.Picture a, b;
    private static final Gl.Picture[] BLOOM = new Gl.Picture[7];
    private static RenderTarget keep;

    private static final Matrix4f PROJ_VIEW = new Matrix4f(), INVERSE = new Matrix4f(), PROJ = new Matrix4f();
    private static Vec3 eye = Vec3.ZERO;
    private static final Vector3f RIGHT = new Vector3f(), UP = new Vector3f(), LOOK = new Vector3f();
    private static boolean caught;
    private static double last = -1.0, clock;
    private static long groundTick = -1L;

    private Lumen() {}

    // ------------------------------------------------------------------ what is there this frame

    /** Draws a screen-filling program for something at a place in the world, this frame. */
    static void body(String program, Vec3 at, Consumer<Gl.Prog> set) {
        BODIES.add(new Body(program, at, set));
    }

    private record Front(Vec3 at, double from, double speed, double reach, float width, float power, float light) {}

    private static final List<Front> FRONTS = new ArrayList<>();

    /** A front of pressed air running out from here through the world, bending what is seen through it. */
    static void front(Vec3 at, double speed, double reach, double width, double power, double light) {
        if (FRONTS.size() > 32) FRONTS.remove(0);
        FRONTS.add(new Front(at, clock, speed, reach, (float) width, (float) power, (float) light));
    }

    private static Vec3 sunAt;
    private static float sunPower;
    private static float[] sunCol = WHITE;
    private static float expose = 1.0F, exposeWant = 1.0F, haze, hazeWant, split, splitWant, tint, tintWant;
    private static float[] tintCol = VIOLET;
    private static float flood;
    private static float[] floodCol = WHITE;
    private static float kick, kickSpeed, kickHeld;

    /** This frame: the greatest light there is, which throws shafts over the screen. */
    static void sun(Vec3 at, float power, float[] col) {
        if (power <= sunPower && sunAt != null) return;
        sunAt = at;
        sunPower = power;
        sunCol = col;
    }

    /** This frame: the eye closes against a great light, so that everything else goes darker (1: not at all). */
    static void expose(float to) {
        exposeWant = Math.min(exposeWant, to);
    }

    private static boolean plain;

    /** This frame: no streak of the lens across the light (it would run over the black of a hole). */
    static void plain() {
        plain = true;
    }

    /** Whether the graphics card does what is asked of it. */
    static boolean works() {
        return !broken;
    }

    static void haze(float much) {
        hazeWant = Math.max(hazeWant, much);
    }

    static void split(float much) {
        splitWant = Math.max(splitWant, much);
    }

    static void tint(float[] c, float much) {
        if (much < tintWant) return;
        tintWant = much;
        tintCol = c;
    }

    /** Fills the screen with a colour, dying away; far weaker and softer with less flashing. */
    static void flood(float[] c, float much) {
        if (AstralConfig.REDUCE_FLASHING.get()) much *= 0.12F;
        if (much < flood) return;
        flood = Math.min(1.0F, much);
        floodCol = c;
    }

    /** Throws the field of view wide (above 0) or tight, in degrees; it swings back by itself. */
    static void kick(float degrees) {
        kickSpeed += degrees * 9.0F * Tune.FOV.f();
    }

    /** This frame: the field of view held so many degrees wider or tighter. */
    static void hold(float degrees) {
        if (Math.abs(degrees) > Math.abs(kickHeld)) kickHeld = degrees * Tune.FOV.f();
    }

    static double fov(double fov) {
        return kick == 0.0F ? fov : Mth.clamp(fov + kick, 8.0, 165.0);
    }

    static double clock() {
        return clock;
    }

    static float gone() {
        return dt;
    }

    private static float dt;

    // ------------------------------------------------------------------ programs

    private static Gl.Prog program(String name) {
        Gl.Prog p = PROGRAMS.get(name);
        if (p != null || PROGRAMS.containsKey(name)) return p;
        try {
            p = Gl.screen(name + ".fsh");
        } catch (IOException ex) {
            AstralProjection.LOG.warn("Shader could not be loaded: {}", name, ex);
        }
        PROGRAMS.put(name, p);
        return p;
    }

    /** The game loads its own shaders anew when resources change: so do we, then. */
    private static void reloaded() {
        if (loadedWith == AstralRenderTypes.softGlowShader) return;
        loadedWith = AstralRenderTypes.softGlowShader;
        for (Gl.Prog p : PROGRAMS.values()) if (p != null) p.delete();
        PROGRAMS.clear();
        Motes.forgetPrograms();
        Rubble.forgetPrograms();
        Swarm.forgetPrograms();
        broken = false;
    }

    // ------------------------------------------------------------------ the world is drawn

    private static float wide = 0.7F;

    /** Half the height of what you see, one block away. */
    static float wide() {
        return wide;
    }

    static void world(Camera cam, Matrix4f projection, Matrix4f view, float pt) {
        caught = handKept = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double t = (mc.level.getGameTime() % 1_728_000L + pt) / 20.0;
        dt = last < 0.0 || t < last || t - last > 1.0 ? 0.0F : (float) Math.min(0.1, t - last);
        last = t;
        clock += dt;
        eye = cam.getPosition();
        BODIES.clear();
        Motes.clearFields();
        Swarm.clear();
        sunAt = null;
        sunPower = 0.0F;
        exposeWant = 1.0F;
        hazeWant = splitWant = tintWant = kickHeld = 0.0F;
        plain = false;
        wide = Math.abs(projection.m11()) < 0.05F ? 0.7F : 1.0F / Math.abs(projection.m11());
        Spectacle.frame(mc, pt);
        // the camera's own springs
        expose += (exposeWant - expose) * (1.0F - (float) Math.exp(-dt * (exposeWant < expose ? 9.0F : 1.6F)));
        haze += (hazeWant - haze) * Math.min(1.0F, dt * 4.0F);
        split += (splitWant - split) * Math.min(1.0F, dt * 12.0F);
        tint += (tintWant - tint) * Math.min(1.0F, dt * 7.0F);
        flood = flood < 0.004F ? 0.0F : flood * (float) Math.exp(-dt * 3.4F);
        for (float left = dt; left > 0.0F; left -= 0.01F) {
            float s = Math.min(left, 0.01F);
            kickSpeed += ((kickHeld - kick) * 90.0F - kickSpeed * 11.0F) * s;
            kick += kickSpeed * s;
        }
        if (Math.abs(kick) < 0.01F && Math.abs(kickSpeed) < 0.05F && kickHeld == 0.0F) kick = kickSpeed = 0.0F;
        FRONTS.removeIf(f -> (clock - f.from) * f.speed > f.reach);

        boolean busy = Motes.alive() || Rubble.alive() || !BODIES.isEmpty() || !FRONTS.isEmpty() || flood > 0.0F || expose < 0.995F || haze > 0.01F || split > 0.01F || tint > 0.01F;
        if (!busy || broken) return;
        PROJ.set(projection);
        projection.mul(view, PROJ_VIEW);
        PROJ_VIEW.invert(INVERSE);
        LOOK.set(cam.getLookVector());
        UP.set(cam.getUpVector());
        RIGHT.set(cam.getLeftVector()).negate();
        reloaded();
        RenderTarget main = mc.getMainRenderTarget();
        Gl.begin();
        try {
            long tick = mc.level.getGameTime();
            if (Motes.alive() || Rubble.alive()) {
                if (tick != groundTick || Ground.texture() == 0) Ground.refresh(mc, eye.x, eye.z, 3);
                groundTick = tick;
                Motes.step(eye, dt);
                Rubble.step(dt);
                main.bindWrite(true);
                float ang = mc.level.getSunAngle(pt);
                Vec3 sun = new Vec3(-Math.sin(ang), Math.cos(ang), 0.25).normalize();
                if (sun.y < 0.0) sun = sun.scale(-1.0);
                Rubble.render(PROJ_VIEW, eye, sun, HOT);
            }
            if (keep == null || keep.width != main.width || keep.height != main.height) {
                if (keep != null) keep.destroyBuffers();
                keep = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            }
            keep.copyDepthFrom(main);
            caught = true;
        } catch (RuntimeException ex) {
            broken = true;
            AstralProjection.LOG.warn("The great effects are off: the graphics card would not", ex);
        } finally {
            Gl.end();
            main.bindWrite(false);
        }
    }

    // ------------------------------------------------------------------ the screen is drawn

    private static void size(int w, int h) {
        if (a != null && a.w == w && a.h == h) return;
        if (a != null) {
            a.delete();
            b.delete();
            for (Gl.Picture p : BLOOM) p.delete();
        }
        a = new Gl.Picture(w, h, GL30.GL_RGBA16F, GL11.GL_LINEAR);
        b = new Gl.Picture(w, h, GL30.GL_RGBA16F, GL11.GL_LINEAR);
        for (int i = 0; i < BLOOM.length; i++) BLOOM[i] = new Gl.Picture(w >> (i + 1), h >> (i + 1), GL30.GL_RGBA16F, GL11.GL_LINEAR);
    }

    private static void seen(Gl.Prog p, Vec3 at) {
        p.i("Scene", 0).i("Depth", 1).i("Hand", 3).mat("InvProjView", INVERSE).mat("ProjView", PROJ_VIEW).f("Time", (float) (clock % 1000.0));
        // the game draws your arm over a wiped depth, so whatever is there is the arm. A shader pack draws it into the depth
        // of the world, pressed into the eighth about the middle: taken for the arm, all land near by would be left without light
        p.f("Arm", BodyAura.shaderPack() ? 0.57F : 1.0F);
        p.f("At", (float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z));
    }

    /** After the game's own screen effects, before anything of the interface. */
    public static void compose() {
        if (!caught) return;
        caught = false;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        Gl.Prog copy, down, up, last1;
        Gl.begin();
        try {
            copy = program("copy");
            down = program("bloom_down");
            up = program("bloom_up");
            last1 = program("final");
            if (copy == null || down == null || up == null || last1 == null) {
                broken = true;
                return;
            }
            size(main.width, main.height);
            a.draw();
            copy.use().i("Scene", 0);
            Gl.bind(0, main.getColorTextureId());
            Gl.fill();
            // where the hand was drawn the picture stays as it is; it is being drawn into, so its depth is read from a copy
            Gl.bind(3, handDepth(main));
            // the farthest first: what is nearer bends the light of what is behind it
            BODIES.sort((p, q) -> Double.compare(q.at.distanceToSqr(eye), p.at.distanceToSqr(eye)));
            for (Body body : BODIES) {
                Gl.Prog p = program(body.program);
                if (p == null) continue;
                b.draw();
                p.use();
                seen(p, body.at);
                body.set.accept(p);
                Gl.bind(0, a.tex);
                Gl.bind(1, keep.getDepthTextureId());
                Gl.fill();
                Gl.Picture t = a;
                a = b;
                b = t;
            }
            a.draw();
            Motes.render(PROJ_VIEW, PROJ, eye, RIGHT, UP, keep.getDepthTextureId(), main.width, main.height);
            Swarm.render(PROJ_VIEW, PROJ, eye, RIGHT, UP, keep.getDepthTextureId(), main.height, Spectacle.HOT, Spectacle.WARM, Spectacle.COLD);
            // light bleeds: made smaller and smaller, then added back up
            Gl.blankArray();
            down.use().i("Scene", 0);
            Gl.Picture from = a;
            for (int i = 0; i < BLOOM.length; i++) {
                BLOOM[i].draw();
                down.f("Texel", 1.0F / from.w, 1.0F / from.h).f("First", i == 0 ? 1.0F : 0.0F);
                Gl.bind(0, from.tex);
                Gl.fill();
                from = BLOOM[i];
            }
            up.use().i("Scene", 0);
            Gl.blend();
            for (int i = BLOOM.length - 2; i >= 0; i--) {
                BLOOM[i].draw();
                up.f("Texel", 1.0F / BLOOM[i + 1].w, 1.0F / BLOOM[i + 1].h).f("Gain", 0.85F);
                Gl.bind(0, BLOOM[i + 1].tex);
                Gl.fill();
            }
            com.mojang.blaze3d.platform.GlStateManager._disableBlend();
            main.bindWrite(true);
            last1.use();
            seen(last1, eye);
            last1.i("Bloom", 2).f("Glow", 0.105F * Tune.BLOOM.f()).f("Split", split).f("Expose", expose).f("Haze", haze, plain ? 1.0F : 0.0F);
            last1.f("Tint", tintCol[0], tintCol[1], tintCol[2], tint).f("Flood", floodCol[0], floodCol[1], floodCol[2], flood);
            float[] flow = ScreenFx.flow(Minecraft.getInstance().gameRenderer.getMainCamera());
            last1.f("Flow", flow[0], flow[1]);
            fronts(last1);
            shafts(last1, main.width / (float) Math.max(1, main.height));
            Gl.bind(0, a.tex);
            Gl.bind(1, keep.getDepthTextureId());
            Gl.bind(2, BLOOM[0].tex);
            Gl.bind(3, hand.getDepthTextureId());
            main.bindWrite(true);
            last1.use();
            Gl.fill();
        } catch (RuntimeException ex) {
            broken = true;
            AstralProjection.LOG.warn("The great effects are off: the graphics card would not", ex);
        } finally {
            Gl.end();
            main.bindWrite(true);
        }
    }

    private static RenderTarget hand;

    private static boolean handKept;

    /** As soon as the world and your arm are drawn: the game's own screen effects wipe the depth that tells where the arm is. */
    public static void arm() {
        if (!caught || RiftView.active()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        handDepth(main);
        handKept = true;
        main.bindWrite(true);
    }

    private static int handDepth(RenderTarget main) {
        if (handKept) {
            handKept = false;
            return hand.getDepthTextureId();
        }
        if (hand == null || hand.width != main.width || hand.height != main.height) {
            if (hand != null) hand.destroyBuffers();
            hand = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        }
        hand.copyDepthFrom(main);
        return hand.getDepthTextureId();
    }

    private static final float[] SA = new float[32], SB = new float[32];

    private static void fronts(Gl.Prog p) {
        int n = 0;
        for (int i = FRONTS.size() - 1; i >= 0 && n < 8; i--) {
            Front f = FRONTS.get(i);
            double r = (clock - f.from) * f.speed, k = 1.0 - r / f.reach;
            SA[n * 4] = (float) (f.at.x - eye.x);
            SA[n * 4 + 1] = (float) (f.at.y - eye.y);
            SA[n * 4 + 2] = (float) (f.at.z - eye.z);
            SA[n * 4 + 3] = (float) r;
            SB[n * 4] = (float) (f.width * (0.5 + 0.8 * r / f.reach));
            SB[n * 4 + 1] = (float) (f.power * k);
            SB[n * 4 + 2] = (float) (f.light * k * k);
            SB[n * 4 + 3] = 0.0F;
            n++;
        }
        p.i("Shocks", n).v4("Shock", SA).v4("ShockB", SB);
    }

    private static void shafts(Gl.Prog p, float aspect) {
        float x = 0.5F, y = 0.5F, k = 0.0F;
        if (sunAt != null) {
            Vector4f v = new Vector4f((float) (sunAt.x - eye.x), (float) (sunAt.y - eye.y), (float) (sunAt.z - eye.z), 1.0F).mul(PROJ_VIEW);
            if (v.w > 0.1F) {
                x = v.x / v.w * 0.5F + 0.5F;
                y = v.y / v.w * 0.5F + 0.5F;
                float off = Math.max(Math.abs(x - 0.5F), Math.abs(y - 0.5F));
                k = sunPower * Mth.clamp((1.1F - off) / 0.5F, 0.0F, 1.0F);
            }
        }
        p.f("Sun", x, y, k, aspect).f("SunCol", sunCol[0], sunCol[1], sunCol[2]);
    }

    static void reset() {
        BODIES.clear();
        FRONTS.clear();
        last = -1.0;
        expose = exposeWant = 1.0F;
        haze = split = tint = flood = kick = kickSpeed = 0.0F;
        caught = false;
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            Motes.clear();
            Rubble.clear();
        }
    }
}

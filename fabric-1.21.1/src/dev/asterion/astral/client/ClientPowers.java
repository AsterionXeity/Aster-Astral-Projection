package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.AstralRegistry;
import dev.asterion.astral.GravityFieldEntity;
import dev.asterion.astral.Powers;
import dev.asterion.astral.RiftEntity;
import dev.asterion.astral.SkillTree;
import dev.asterion.astral.Telekinesis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Camera;
import dev.asterion.astral.fabric.neoforge.client.settings.AstralKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.neoforge.client.settings.KeyConflictContext;
import dev.asterion.astral.fabric.neoforge.client.settings.KeyModifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Client side of the powers of the wheel: its keys, the threads of light that mend, the constellation over people
 * meditating together, and the specks drifting through gravity fields and rift gates.
 */
public final class ClientPowers {
    public static final AstralKey KEY_WHEEL = key("wheel", KeyModifier.NONE, GLFW.GLFW_KEY_GRAVE_ACCENT);
    /** One for each power; the wheel has them all too. */
    private static final AstralKey KEY_RIFT = key("rift", KeyModifier.NONE, GLFW.GLFW_KEY_0), KEY_GRAVITY = key("gravity", KeyModifier.NONE, GLFW.GLFW_KEY_UNKNOWN),
            KEY_DOUBLE = key("double", KeyModifier.NONE, GLFW.GLFW_KEY_R), KEY_MEND = key("mend", KeyModifier.SHIFT, GLFW.GLFW_KEY_H),
            KEY_POSSESS = key("possess", KeyModifier.NONE, GLFW.GLFW_KEY_Y), KEY_DREAM = key("dream", KeyModifier.SHIFT, GLFW.GLFW_KEY_R);
    static final AstralKey KEY_STARS = key("stars", KeyModifier.NONE, GLFW.GLFW_KEY_F8);
    public static final KeyMapping[] KEYS = {KEY_WHEEL, KEY_RIFT, KEY_GRAVITY, KEY_DOUBLE, KEY_MEND, KEY_POSSESS, KEY_DREAM, KEY_STARS};
    /** What each of the power keys (from the second on) asks for. */
    private static final int[] ACTIONS = {Powers.RIFT, Powers.GRAVITY, Powers.DOUBLE, Powers.MEND, Powers.POSSESS, Powers.DREAM};

    private static final class Thread {
        int target;
        long seen;
        float glow, glowO;
    }

    private static final Map<Integer, Thread> MENDS = new HashMap<>();

    /** How far a meditating player's star has risen into the shared constellation, last tick and this one. */
    private static final Map<UUID, float[]> RISEN = new HashMap<>();

    private ClientPowers() {}

    static AstralKey key(String name, KeyModifier with, int code) {
        return new AstralKey("key.asterian_astral." + name, KeyConflictContext.IN_GAME, with, InputConstants.Type.KEYSYM, code, ClientAstral.CATEGORY);
    }

    /** Whether a key is pressed for its other use, sneaking. A Shift that belongs to the key itself does not count. */
    static boolean sneaks(LocalPlayer pl, KeyMapping k) {
        // a button stands for the whole key, Shift and all, so sneaking is free to mean something
        return Pad.alternate(k) || pl.isShiftKeyDown() && (!(k instanceof AstralKey a) || a.getKeyModifier() != KeyModifier.SHIFT || Pad.held(k));
    }

    // ------------------------------------------------------------------ network

    public static void handleMend(AstralNetwork.MendPayload msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Thread t = MENDS.get(msg.healer());
        if (msg.target() < 0) {
            if (t != null) t.seen = Long.MIN_VALUE / 2; // fades
            return;
        }
        if (t == null) MENDS.put(msg.healer(), t = new Thread());
        t.target = msg.target();
        t.seen = mc.level.getGameTime();
    }

    public static void handleStars(AstralNetwork.StarsPayload msg) {
        StarTreeScreen.changed(SkillTree.clientLit, msg.lit());
        SkillTree.clientLit = msg.lit();
    }

    static void send(int action, float value) {
        AstralNetwork.sendToServer(new AstralNetwork.TkPayload(action, value));
    }

    static void reset() {
        MENDS.clear();
        RISEN.clear();
        SkillTree.clientLit = 0L;
        Pad.reset();
    }

    // ------------------------------------------------------------------ ticking

    static void tick(Minecraft mc, LocalPlayer pl) {
        boolean inGame = mc.screen == null;
        for (int i = 0; i < ACTIONS.length; i++) {
            while (Pad.clicked(KEYS[i + 1])) if (inGame) send(ACTIONS[i], sneaks(pl, KEYS[i + 1]) ? 1.0F : 0.0F);
        }
        boolean stars = false, wheel = false;
        while (KEY_STARS.consumeClick()) stars = true;
        while (KEY_WHEEL.consumeClick()) wheel = true;
        if (Pad.opensWheel(pl, inGame && !ClientPocket.inside())) wheel = true;
        if (inGame && stars) mc.setScreen(new StarTreeScreen(pl));
        else if (inGame && wheel) mc.setScreen(Pad.active() || !dev.asterion.astral.AstralConfig.GRIMOIRE.get() ? new PowerWheelScreen() : new GrimoireScreen());
        if (mc.isPaused()) return;

        long now = mc.level.getGameTime();
        for (Iterator<Thread> it = MENDS.values().iterator(); it.hasNext(); ) {
            Thread t = it.next();
            t.glowO = t.glow;
            t.glow = Mth.clamp(t.glow + (now - t.seen <= 16 ? 0.12F : -0.12F), 0.0F, 1.0F);
            if (t.glow <= 0.0F && t.glowO <= 0.0F) it.remove();
        }
        mendDust(mc);
        rise(mc);
        RandomSource r = mc.level.random;
        for (GravityFieldEntity f : mc.level.getEntitiesOfClass(GravityFieldEntity.class, pl.getBoundingBox().inflate(96.0))) stream(f, r);
        for (RiftEntity g : mc.level.getEntitiesOfClass(RiftEntity.class, pl.getBoundingBox().inflate(48.0))) embers(g, r);
    }

    /** Specks falling the field's way. */
    private static void stream(GravityFieldEntity f, RandomSource r) {
        float s = f.size();
        if (s < 1.0F) return;
        Vector3f w = f.direction().step();
        for (int i = Vfx.n(16); i > 0; i--) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(s * Math.cbrt(r.nextDouble()) * 0.95);
            double v = 0.16 + r.nextDouble() * 0.2;
            GlitterFx.Glint g = GlitterFx.emit(f.getX() + d.x, f.getY() + d.y, f.getZ() + d.z, w.x() * v, w.y() * v, w.z() * v,
                    0.04F + r.nextFloat() * 0.05F, 14 + r.nextInt(14), 0.55F + r.nextFloat() * 0.25F, 0.55F, 1.0F, 0.4F);
            if (i % 2 == 0) g.fly(1.0F, 0.0F).streak(2.4F).wander(0.0F);
        }
        // the pull made visible: rings of it passing through the field the way things fall
        if (f.tickCount % 7 == 0) {
            Vfx.ring(f.getX() - w.x() * s * 0.6, f.getY() - w.y() * s * 0.6, f.getZ() - w.z() * s * 0.6, s * 0.3F, s * 1.05F, s * 0.12F, 22, Vfx.DEEP, 0.4F).facing(w.x(), w.y(), w.z());
            Vfx.ring(f.getX() + w.x() * s * 0.5, f.getY() + w.y() * s * 0.5, f.getZ() + w.z() * s * 0.5, s * 1.0F, s * 0.4F, s * 0.1F, 20, Vfx.VIOLET, 0.35F).facing(w.x(), w.y(), w.z()).hold();
        }
    }

    /** Sparks off a gate's rim. */
    private static void embers(RiftEntity g, RandomSource r) {
        if (g.openNow < 0.5F) return;
        float a = r.nextFloat() * Mth.TWO_PI, y = g.facing() * Mth.DEG_TO_RAD;
        if (g.joined() && r.nextInt(6) == 0) {
            // a joined gate crackles: lightning runs a stretch of its rim
            float b = a + 0.5F + r.nextFloat() * 0.9F;
            double fx = Math.cos(y), fz = Math.sin(y);
            Vfx.bolt(g.getX() + fx * Math.cos(a) * RiftEntity.HALF_W, g.getY() + RiftEntity.HALF_H + Math.sin(a) * RiftEntity.HALF_H, g.getZ() + fz * Math.cos(a) * RiftEntity.HALF_W,
                    g.getX() + fx * Math.cos(b) * RiftEntity.HALF_W, g.getY() + RiftEntity.HALF_H + Math.sin(b) * RiftEntity.HALF_H, g.getZ() + fz * Math.cos(b) * RiftEntity.HALF_W,
                    0.03F, 5, Vfx.VIOLET, 0.8F);
        }
        if (r.nextInt(g.joined() ? 1 : 3) != 0) return;
        double sx = Math.cos(a) * RiftEntity.HALF_W, sy = Math.sin(a) * RiftEntity.HALF_H;
        double nx = -Math.sin(y), nz = Math.cos(y), out = (r.nextDouble() - 0.3) * 0.05;
        GlitterFx.spawn(g.getX() + nz * sx, g.getY() + RiftEntity.HALF_H + sy, g.getZ() - nx * sx,
                nz * Math.cos(a) * 0.015 + nx * out, Math.sin(a) * 0.015 + 0.01, -nx * Math.cos(a) * 0.015 + nz * out,
                0.05F + r.nextFloat() * 0.05F, 20 + r.nextInt(20), 0.65F, 0.5F, 1.0F, 0.8F);
    }

    private static void mendDust(Minecraft mc) {
        RandomSource r = mc.level.random;
        for (Thread t : MENDS.values()) {
            Entity e = t.glow > 0.3F ? mc.level.getEntity(t.target) : null;
            if (e == null || r.nextInt(2) != 0) continue;
            float a = r.nextFloat() * Mth.TWO_PI;
            double rad = e.getBbWidth() * 0.5 + 0.25;
            GlitterFx.spawn(e.getX() + Math.cos(a) * rad, e.getY() + r.nextDouble() * e.getBbHeight(), e.getZ() + Math.sin(a) * rad, 0, 0.03, 0,
                    0.05F + r.nextFloat() * 0.05F, 18 + r.nextInt(12), 0.65F, 0.9F, 1.0F, 0.9F);
        }
    }

    // ------------------------------------------------------------------ drawing

    static void render(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        renderMends(mc, ps, buffers, cam, pt);
        renderCircles(mc, ps, buffers, cam, pt);
    }

    private static void renderMends(Minecraft mc, PoseStack ps, MultiBufferSource.BufferSource buffers, Camera cam, float pt) {
        if (MENDS.isEmpty()) return;
        boolean shader = AstralRenderTypes.threadShader != null;
        RenderType type = shader ? AstralRenderTypes.THREAD : AstralRenderTypes.CORD;
        VertexConsumer vc = buffers.getBuffer(type);
        Matrix4f m = ps.last().pose();
        Vec3 eye = cam.getPosition();
        float time = (mc.level.getGameTime() % 24000L) + pt;
        for (Map.Entry<Integer, Thread> en : MENDS.entrySet()) {
            Thread t = en.getValue();
            Entity from = mc.level.getEntity(en.getKey()), to = mc.level.getEntity(t.target);
            float glow = Mth.lerp(pt, t.glowO, t.glow);
            if (from == null || to == null || glow <= 0.0F) continue;
            boolean first = from == mc.player && !cam.isDetached();
            if (from != to) {
                Vec3 a = from.getPosition(pt).add(0, from.getBbHeight() * (first ? 0.6 : 0.68), 0), b = to.getPosition(pt).add(0, to.getBbHeight() * 0.6, 0);
                if (first) {
                    Vector3f l = cam.getLeftVector(), f = cam.getLookVector();
                    a = a.add(f.x() * 0.4 - l.x() * 0.3, 0, f.z() * 0.4 - l.z() * 0.3); // out of the hand
                }
                for (int k = 0; k < 2; k++) thread(vc, m, eye, between(a, b, k, time), shader, glow, time);
            }
            wind(vc, m, eye, to, to == mc.player && !cam.isDetached(), shader, glow, time, pt);
        }
        buffers.endBatch(type);
    }

    /** A thread from one to the other, two of them winding loosely about each other. */
    private static Vec3[] between(Vec3 a, Vec3 b, int k, float time) {
        int n = Mth.clamp((int) (a.distanceTo(b) * 4.0), 12, 64);
        Vec3 d = b.subtract(a), side = d.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(d).normalize();
        Vec3[] pts = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            double u = i / (double) n, ang = u * 9.0 - time * 0.12 + k * Math.PI, r = 0.13 * Math.sin(Math.PI * u);
            pts[i] = a.add(d.scale(u)).add(side.scale(Math.cos(ang) * r)).add(up.scale(Math.sin(ang) * r + Math.sin(Math.PI * u) * 0.35));
        }
        return pts;
    }

    /** Wound round the one being mended, climbing. */
    private static void wind(VertexConsumer vc, Matrix4f m, Vec3 eye, Entity e, boolean first, boolean shader, float glow, float time, float pt) {
        Vec3 at = e.getPosition(pt);
        double h = e.getBbHeight(), rad = e.getBbWidth() * 0.5 + 0.3;
        for (int k = 0; k < 2; k++) {
            int n = 40;
            Vec3[] pts = new Vec3[n + 1];
            for (int i = 0; i <= n; i++) {
                double u = i / (double) n, ang = u * Math.PI * 3.0 + time * 0.09 + k * Math.PI;
                double y = (first ? 0.6 : 1.0) * h * u + 0.05; // kept below your own eyes
                pts[i] = at.add(Math.cos(ang) * rad, y, Math.sin(ang) * rad);
            }
            thread(vc, m, eye, pts, shader, glow * (first ? 0.6F : 0.85F), time);
        }
    }

    private static void thread(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3[] pts, boolean shader, float glow, float time) {
        if (shader) CastThread.draw(vc, m, eye, pts, 0.11F, time * 0.06, 0.6F, 0.85F, 1.0F, glow, 0.08F, 0.08F);
        else CordRenderer.strip(vc, m, eye, pts, 0.035F, 0.6F, 0.85F, 1.0F, 0.7F * glow, time, false, true);
    }

    // ------------------------------------------------------------------ meditating together

    private static boolean meditates(Player p) {
        return (ClientTelekinesis.flags(p.getUUID()) & Telekinesis.F_MEDITATE) != 0 && !AstralRegistry.intangible(p);
    }

    /** Whether anyone else meditating is near enough to share a circle. */
    private static boolean company(Player p, List<Player> all) {
        for (Player o : all) if (o != p && o.distanceToSqr(p) <= Telekinesis.CIRCLE * Telekinesis.CIRCLE) return true;
        return false;
    }

    private static void rise(Minecraft mc) {
        List<Player> all = new ArrayList<>();
        for (Player p : mc.level.players()) if (meditates(p)) all.add(p);
        for (Player p : all) if (company(p, all)) RISEN.computeIfAbsent(p.getUUID(), k -> new float[2]);
        for (Iterator<Map.Entry<UUID, float[]>> it = RISEN.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, float[]> e = it.next();
            Player p = mc.level.getPlayerByUUID(e.getKey());
            boolean company = p != null && all.contains(p) && company(p, all);
            float[] v = e.getValue();
            v[0] = v[1];
            v[1] = Mth.clamp(v[1] + (company ? 0.012F : -0.03F), 0.0F, 1.0F);
            if (p == null || (v[0] <= 0.0F && v[1] <= 0.0F && !company)) it.remove();
        }
    }

    /** Over each circle of people meditating together: a star for each of them, a few of the sky's own, joined in light. */
    private static void renderCircles(Minecraft mc, PoseStack ps, MultiBufferSource.BufferSource buffers, Camera cam, float pt) {
        if (RISEN.isEmpty()) return;
        List<Player> left = new ArrayList<>();
        for (UUID id : RISEN.keySet()) {
            Player p = mc.level.getPlayerByUUID(id);
            if (p != null) left.add(p);
        }
        float time = (mc.level.getGameTime() % 72000L) + pt;
        Vec3 eye = cam.getPosition();
        while (!left.isEmpty()) {
            // everyone in reach of someone already in the circle belongs to it
            List<Player> group = new ArrayList<>();
            group.add(left.remove(left.size() - 1));
            for (int i = 0; i < group.size(); i++) {
                for (Iterator<Player> it = left.iterator(); it.hasNext(); ) {
                    Player o = it.next();
                    if (o.distanceToSqr(group.get(i)) <= Telekinesis.CIRCLE * Telekinesis.CIRCLE) {
                        group.add(o);
                        it.remove();
                    }
                }
            }
            constellation(ps, buffers, cam, eye, group, time, pt);
        }
    }

    private static void constellation(PoseStack ps, MultiBufferSource.BufferSource buffers, Camera cam, Vec3 eye, List<Player> group, float time, float pt) {
        Vec3 mid = Vec3.ZERO;
        float full = 0.0F;
        for (Player p : group) {
            mid = mid.add(p.getPosition(pt));
            float[] v = RISEN.get(p.getUUID());
            full = Math.max(full, Mth.lerp(pt, v[0], v[1]));
        }
        mid = mid.scale(1.0 / group.size());
        final Vec3 c = mid;
        group.sort(java.util.Comparator.comparingDouble(p -> Math.atan2(p.getZ() - c.z, p.getX() - c.x)));
        int n = group.size(), extra = Math.min(7, 2 + n);
        Vector3f[] at = new Vector3f[n + extra];
        float[] lit = new float[n + extra];
        for (int i = 0; i < n; i++) {
            Player p = group.get(i);
            float[] v = RISEN.get(p.getUUID());
            float k = Mth.lerp(pt, v[0], v[1]), up = k * k * (3 - 2 * k);
            Vec3 q = p.getPosition(pt).lerp(c, 0.25 * up);
            // out of the crown of the head, up to its place
            at[i] = rel(q.add(0, Mth.lerp(up, 1.4F, 3.7F) + 0.08 * Math.sin(time * 0.05 + i * 2.0), 0), eye);
            lit[i] = Math.min(1.0F, k * 3.0F);
        }
        for (int i = 0; i < extra; i++) {
            double a = i * 2.39996 + time * 0.0015, r = 0.7 + 0.45 * i;
            at[n + i] = rel(c.add(Math.cos(a) * r, 4.6 + 0.35 * Math.sin(i * 1.7) + 0.07 * Math.sin(time * 0.04 + i), Math.sin(a) * r), eye);
            lit[n + i] = Mth.clamp((full - 0.45F - i * 0.05F) * 5.0F, 0.0F, 1.0F); // they come out one by one, after the people's own
        }
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);
        float pulse = 0.8F + 0.2F * Mth.sin(time * 0.06F);
        for (int i = 0; i < n; i++) {
            if (n > 1 && (n > 2 || i == 0)) join(vc, m, at[i], at[(i + 1) % n], Mth.clamp((Math.min(lit[i], lit[(i + 1) % n]) * full - 0.3F) * 2.5F, 0.0F, 1.0F) * pulse);
            join(vc, m, at[i], at[n + i % extra], lit[n + i % extra] * lit[i] * pulse * 0.8F);
        }
        for (int i = 1; i < extra; i++) join(vc, m, at[n + i - 1], at[n + i], Math.min(lit[n + i - 1], lit[n + i]) * pulse * 0.8F);
        buffers.endBatch(AstralRenderTypes.CORD);

        RenderType stars = PocketSky.starType();
        vc = buffers.getBuffer(stars);
        Vector3f l = cam.getLeftVector(), u = cam.getUpVector();
        for (int i = 0; i < at.length; i++) {
            float tw = 0.75F + 0.25F * Mth.sin(time * 0.11F + i * 1.9F), s = i < n ? 1.0F : 0.6F;
            PocketSky.quad(vc, m, at[i], l, u, 0.42F * s, 0.0F, 0.5F, 0.6F, 0.6F, 1.0F, lit[i] * 0.8F);
            PocketSky.quad(vc, m, at[i], l, u, 0.55F * s * tw, 0.5F, 1.0F, 0.95F, 0.85F, 1.0F, lit[i]);
        }
        buffers.endBatch(stars);
    }

    private static Vector3f rel(Vec3 p, Vec3 eye) {
        return new Vector3f((float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z));
    }

    private static void join(VertexConsumer vc, Matrix4f m, Vector3f a, Vector3f b, float k) {
        if (k <= 0.01F) return;
        PocketSky.line(vc, m, a, b, 0.045F, 0.55F, 0.35F, 1.0F, 0.3F * k);
        PocketSky.line(vc, m, a, b, 0.012F, 0.85F, 0.8F, 1.0F, 0.9F * k);
    }
}

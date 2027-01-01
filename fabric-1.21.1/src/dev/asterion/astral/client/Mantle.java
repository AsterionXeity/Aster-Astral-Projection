package dev.asterion.astral.client;

import dev.asterion.astral.Telekinesis;
import dev.asterion.astral.TelekineticBlockEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * What a player wears of the great effects: the shield round them, the air they tear open in flight, the threads from
 * their hand to what their mind holds, and the light of a soul leaving its body and coming home.
 */
final class Mantle {
    private static final float[] HOT = {0.66F, 0.80F, 1.0F}, WARM = {0.46F, 0.24F, 1.0F};
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private static final Motes.Look THREAD = Motes.look(Motes.SPARK, new float[] {2.0F, 2.4F, 4.0F}, new float[] {0.6F, 0.2F, 1.8F}).fly(0.9F, 0.0F).streak(0.03F),
            // the same, for the flyer's own eyes: a view to look through
            VEIL = Motes.look(Motes.GLOW, new float[] {1.0F, 1.2F, 2.6F}, new float[] {0.35F, 0.08F, 1.2F}).fly(1.4F, -0.4F).toss(1.6F).twinkle(0.4F),
            SPARKLE = Motes.look(Motes.STAR, new float[] {2.0F, 2.1F, 3.4F}, new float[] {0.7F, 0.25F, 2.0F}).fly(0.8F, 0.3F).toss(1.2F).twinkle(1.0F),
            GROUND = Motes.look(Motes.SMOKE, new float[] {0.09F, 0.075F, 0.16F}, new float[] {0.03F, 0.022F, 0.06F}).fly(2.0F, 0.0F).toss(2.0F).grow(3.0F).cover(0.3F),
            DRIFT = Motes.look(Motes.STAR, new float[] {0.9F, 1.0F, 2.0F}, new float[] {0.6F, 0.25F, 1.7F}).fly(0.3F, -0.05F).toss(0.5F).twinkle(1.0F);

    private Mantle() {}

    // ------------------------------------------------------------------ the shield

    private static final class Shell {
        float up, held;
        final List<double[]> hits = new ArrayList<>();
        Vec3 was, dir, face;
        float speed, sure;
        /** How far the flight still hangs behind a turning look, and the swing of the air into the turn (a spring, and its speed). */
        Vec3 lag = Vec3.ZERO, lead = Vec3.ZERO, sway = Vec3.ZERO;
    }

    private static final Map<UUID, Shell> SHELLS = new HashMap<>();

    /** Something struck a shield here. */
    static void struck(Vec3 at, float power) {
        Minecraft mc = Minecraft.getInstance();
        Player best = null;
        double near = 100.0;
        for (Player p : mc.level.players()) {
            double d = p.getBoundingBox().getCenter().distanceTo(at);
            if ((ClientTelekinesis.flags(p) & Telekinesis.F_SHIELD) != 0 && d < near) {
                near = d;
                best = p;
            }
        }
        if (best == null || near > Telekinesis.shieldRadius() * 3.0 + 3.0) return;
        Vec3 d = at.subtract(best.getBoundingBox().getCenter());
        d = d.lengthSqr() < 1.0E-4 ? UP : d.normalize();
        Shell s = SHELLS.computeIfAbsent(best.getUUID(), id -> new Shell());
        if (s.hits.size() >= 8) s.hits.remove(0);
        s.hits.add(new double[] {d.x, d.y, d.z, Lumen.clock(), power});
        s.held = Math.min(1.0F, s.held + 0.06F + power * 0.3F);
        Motes.emit(THREAD, 500 + 2_200 * power).at(at).cone(0.1, 0.9, d.x, d.y, d.z).speed(3.0, 13.0 + 16.0 * power).life(0.25, 0.9).size(0.02, 0.07).go();
        Motes.emit(SPARKLE, 260 + 700 * power).at(at).cone(0.2, 1.0, d.x, d.y, d.z).speed(1.0, 6.0).life(0.5, 1.6).size(0.05, 0.16).go();
        if (best == mc.player) {
            Lumen.kick(2.0F + 7.0F * power);
            ScreenFx.shake(0.12F + 0.5F * power);
        }
    }

    /** What a shield took in goes out again. */
    static void release(Vec3 at, double r, float power) {
        float near = ScreenFx.within(at.x, at.y, at.z, r * 1.5, r * 6.0 + 40.0);
        Lumen.front(at, 38.0, r * 2.2, 1.6, 1.0 + power, 0.9);
        Lumen.front(at, 24.0, r * 1.6, 1.2, 0.6 + 0.6 * power, 0.5);
        Lumen.flood(HOT, (0.2F + 0.4F * power) * near);
        Lumen.kick((8.0F + 14.0F * power) * near);
        ScreenFx.shake((0.4F + 0.5F * power) * near);
        Motes.emit(THREAD, 16_000 + 40_000 * power).at(at).shell(Telekinesis.shieldRadius()).speed(r * 1.4, r * 4.0).life(0.3, 1.1).size(0.04, 0.16).go();
        Motes.emit(SPARKLE, 9_000 + 20_000 * power).at(at).shell(Telekinesis.shieldRadius()).speed(r * 0.4, r * 1.6).life(0.8, 2.6).size(0.06, 0.26).go();
        Motes.emit(GROUND, 380).at(at).land(r * 0.6, 0.4).speed(r, r * 2.5).life(0.8, 2.2).size(0.5, 1.6).go();
    }

    private static void shield(Player p, Shell s, float pt, float dt, boolean mine) {
        boolean on = (ClientTelekinesis.flags(p) & Telekinesis.F_SHIELD) != 0 && !p.isInvisible() && !p.isSpectator();
        float was = s.up;
        s.up = Mth.clamp(s.up + (on ? dt * 1.9F : -dt * 4.0F), 0.0F, 1.0F);
        s.held = on ? Math.max(0.0F, s.held - dt * 0.025F) : 0.0F;
        if (s.up <= 0.0F) return;
        double r = Telekinesis.shieldRadius();
        Vec3 c = p.getPosition(pt).add(0, p.getBbHeight() * 0.5, 0);
        if (on && was <= 0.0F) {
            Lumen.front(c, 16.0, r * 4.0, 0.7, 0.8, 0.7);
            Motes.emit(THREAD, 7_000).at(c.add(0, -r * 0.8, 0)).ring(r, 0.1, 0, 1, 0).speed(-1.0, 1.0).whirl(0.0, 9.0).life(0.4, 1.0).size(0.02, 0.08).drift(0, 7.0, 0).over(0.35, 0.0).go();
        }
        s.hits.removeIf(h -> Lumen.clock() - h[3] > 2.0);
        float[] way = new float[32];
        int n = s.hits.size();
        for (int i = 0; i < n; i++) {
            double[] h = s.hits.get(i);
            way[i * 4] = (float) h[0];
            way[i * 4 + 1] = (float) h[1];
            way[i * 4 + 2] = (float) h[2];
            way[i * 4 + 3] = (float) (Lumen.clock() - h[3]);
        }
        float up = s.up, held = s.held;
        double[][] all = s.hits.toArray(new double[0][]);
        Lumen.body("shield", c, q -> {
            q.f("R", (float) (r * (0.92 + 0.08 * up))).f("Up", up).f("Power", mine ? 0.8F : 1.0F).f("Held", held).f("Hot", HOT[0], HOT[1], HOT[2]).f("Warm", WARM[0], WARM[1], WARM[2]);
            q.i("Hits", all.length);
            if (all.length == 0) return;
            q.v4("Hit", way);
            for (int i = 0; i < all.length; i++) q.f("HitPower[" + i + "]", (float) all[i][4]);
        });
        Motes.emit(VEIL, 700 * dt).at(c).shell(r).speed(0.0, 0.4).whirl(0.0, 1.0).life(0.6, 1.8).size(0.02, 0.06).go();
    }

    // ------------------------------------------------------------------ flight

    /** Which way your own flight carries you, as long as its streaks show; how strong they are in {@link #rush}. */
    static Vec3 stream;
    static float rush;

    /** Where the far end of your own streaks lies: swung off {@link #stream} into a turn. */
    static Vec3 far;

    /** Seconds the flight takes to come round to a new look; how far the air swings ahead of a turn at most (radians). */
    private static final double BEHIND = 0.16, AHEAD = 0.26;

    /**
     * How the air about a flyer bends. It goes by how fast they turn their eyes, frame by frame, so it starts with the
     * turn and not after it; a spring carries it, which swings a little past and settles when the turn is over.
     */
    private static void carve(Shell s, Vec3 face, boolean sure, float dt) {
        if (s.face != null && dt > 1.0E-4F) {
            Vec3 rate = face.subtract(s.face).scale(1.0 / dt);
            double w = rate.length(), keep = Math.exp(-dt / BEHIND);
            if (w > 14.0) rate = rate.scale(14.0 / w);
            s.lag = s.lag.scale(keep).add(rate.scale(BEHIND * (1.0 - keep)));
            Vec3 want = rate.scale(AHEAD / 2.0 / Math.cbrt(1.0 + Math.pow(w / 2.0, 3.0)));
            int n = Math.min(20, (int) Math.ceil(dt / 0.008));
            double h = Math.min(dt, 0.16) / n;
            for (int i = 0; i < n; i++) {
                s.sway = s.sway.add(want.subtract(s.lead).scale(210.0 * h)).scale(1.0 / (1.0 + 17.0 * h));
                s.lead = s.lead.add(s.sway.scale(h));
            }
            s.sure += ((sure ? 1.0F : 0.0F) - s.sure) * (1.0F - (float) Math.exp(-dt * 9.0F));
        }
        s.face = face;
    }

    static void liftOff(Vec3 at) {
        Lumen.front(at, 26.0, 26.0, 1.2, 0.9, 0.6);
        Motes.emit(GROUND, 320).at(at).land(1.6, 0.8).speed(4.0, 15.0).life(0.8, 2.4).size(0.4, 1.3).go();
        Motes.emit(THREAD, 5_000).at(at).ring(1.1, 0.4, 0, 1, 0).speed(0.5, 3.0).whirl(0.0, 10.0).life(0.4, 1.3).size(0.02, 0.09).drift(0, 11.0, 0).go();
        Motes.emit(SPARKLE, 4_000).at(at).land(2.4, 0.9).speed(1.0, 9.0).life(0.8, 2.4).size(0.05, 0.2).drift(0, 3.0, 0).go();
    }

    static void boom(Player p, Vec3 at, Vec3 dir) {
        if (!TkFlight.effects()) return;
        float near = ScreenFx.within(at.x, at.y, at.z, 20.0, 120.0);
        Lumen.front(at, 95.0, 90.0, 3.0, 1.5, 0.9);
        Lumen.front(at, 55.0, 60.0, 2.0, 0.8, 0.4);
        Lumen.flood(HOT, 0.30F * near);
        if (p == Minecraft.getInstance().player) Lumen.kick(24.0F);
        ScreenFx.shake(0.6F * near);
        Motes.emit(THREAD, 26_000).at(at).ring(1.6, 0.5, dir.x, dir.y, dir.z).speed(18.0, 62.0).life(0.3, 1.1).size(0.04, 0.18).go();
        Motes.emit(SPARKLE, 12_000).at(at).ring(2.4, 0.8, dir.x, dir.y, dir.z).speed(4.0, 26.0).life(1.0, 3.0).size(0.06, 0.28).go();
        Motes.emit(GROUND, 420).at(at).land(7.0, 0.9).speed(8.0, 24.0).life(1.0, 2.8).size(0.7, 2.2).go();
    }

    private static void flight(Player p, Shell s, float pt, float dt, boolean first) {
        Vec3 at = p.getPosition(pt).add(0, p.getBbHeight() * 0.5, 0);
        Vec3 move = new Vec3(p.getX() - p.xo, p.getY() - p.yo, p.getZ() - p.zo);
        double raw = move.length();
        boolean mine = p == Minecraft.getInstance().player;
        if (mine) stream = far = null;
        boolean fly = TkFlight.effects() && TkFlight.isFlying(p) && raw < 8.0 && !p.isInvisible();
        float to = fly ? (float) raw : 0.0F;
        s.speed += (to - s.speed) * (1.0F - (float) Math.exp(-dt * (to > s.speed ? 24.0F : 16.0F)));
        Vec3 was = s.was;
        s.was = at;
        if (!fly || s.speed < 0.25F || raw < 1.0E-3) {
            s.dir = s.face = null;
            s.lag = s.lead = s.sway = Vec3.ZERO;
            return;
        }
        carve(s, p.getViewVector(pt), !mine || TkFlight.boosting, dt);
        // the way they are truly carried, not the way they look: drifting sideways or in a turn it all runs along with the drift
        Vec3 want = move.scale(1.0 / raw);
        s.dir = s.dir == null || s.dir.dot(want) < -0.5 ? want : s.dir.lerp(want, 1.0 - Math.exp(-dt * 30.0)).normalize();
        Vec3 dir = s.dir, from = first ? Minecraft.getInstance().gameRenderer.getMainCamera().getPosition() : at;
        float k = Mth.clamp((s.speed - 0.55F) / 1.3F, 0.0F, 1.0F);
        if (k > 0.02F) {
            float len = 5.0F + 9.0F * k;
            Vec3 in = s.lag.scale(s.sure).add(s.lead), lead = s.lead.subtract(dir.scale(s.lead.dot(dir)));
            in = in.subtract(dir.scale(in.dot(dir)));
            if (in.length() > 0.6) in = in.normalize().scale(0.6);
            Vec3 veer = first ? in : Vec3.ZERO, bend = first ? Vec3.ZERO : lead.scale(0.17);
            float hard = Mth.clamp((float) (lead.length() / AHEAD), 0.0F, 1.0F);
            // to the right of the way they go, level: a turn that way winds the far end like a banking wing
            Vec3 right = dir.cross(UP);
            float roll = right.lengthSqr() < 0.01 ? 0.0F : (float) (lead.dot(right.normalize()) / AHEAD) * 0.16F;
            if (mine) far = dir.add(veer).normalize();
            Lumen.body("wake", from, q -> q.f("Dir", (float) dir.x, (float) dir.y, (float) dir.z).f("Fast", k).f("Long", len).f("Mine", first ? 1.0F : 0.0F)
                    .f("Veer", (float) veer.x, (float) veer.y, (float) veer.z).f("Bend", (float) bend.x, (float) bend.y, (float) bend.z).f("Carve", hard).f("Roll", roll).f("Hot", HOT[0], HOT[1], HOT[2]).f("Warm", WARM[0], WARM[1], WARM[2]));
        }
        if (mine) {
            stream = dir;
            rush = k;
            Lumen.hold(9.0F * k);
            Lumen.split((first ? 0.16F : 0.30F) * k);
            Lumen.tint(WARM, (first ? 0.08F : 0.18F) * k);
        }
        // what hangs in the air is for those who see you from outside; your own streaks are drawn with the air (wake.fsh)
        if (first || was == null || dt <= 0.0F || was.distanceToSqr(at) > 400.0) return;
        // light left hanging where they flew: two ribbons wound about each other, and a veil between
        Vec3 way = at.subtract(was);
        double len = way.length(), slow = Mth.clamp(s.speed / 1.2, 0.2, 1.0);
        if (len < 1.0E-3) return;
        Vec3 n = way.scale(1.0 / len), side = Math.abs(n.y) < 0.95 ? n.cross(UP).normalize() : n.cross(new Vec3(1, 0, 0)).normalize(), over = n.cross(side);
        double a = Lumen.clock() * 7.0, w = 0.45 + 0.35 * k;
        Vec3 off = side.scale(Math.cos(a) * w).add(over.scale(Math.sin(a) * w)), back = n.scale(-0.7);
        double many = (2_600 + 9_000 * k) * dt * slow;
        for (int i = -1; i <= 1; i += 2) Motes.emit(VEIL, many).at(was.add(back).add(off.scale(i))).line(0.05, len, n.x, n.y, n.z).speed(-0.3, 0.3).life(0.3, 1.0).size(0.025, 0.09).go();
        Motes.emit(SPARKLE, (500 + 3_500 * k) * dt).at(was.add(back)).line(0.7 + k, len, n.x, n.y, n.z).speed(-1.0, 1.0).life(0.35, 1.3).size(0.04, 0.17).go();
        if (k > 0.35F) {
            Motes.emit(THREAD, 5_000 * k * dt).at(from.add(dir.scale(1.5))).ring(1.2, 0.7, dir.x, dir.y, dir.z).speed(0.0, 1.5).life(0.10, 0.30).size(0.01, 0.045).drift(-dir.x * 34.0, -dir.y * 34.0, -dir.z * 34.0).go();
            // low over the ground they raise a wake in it
            double h = at.y - Minecraft.getInstance().level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(at.x), Mth.floor(at.z));
            if (h < 9.0 && h > -2.0) Motes.emit(GROUND, 260 * k * dt).at(at).land(2.5, 0.9).speed(2.0, 11.0).life(0.8, 2.2).size(0.5, 1.8).go();
        }
    }

    // ------------------------------------------------------------------ telekinesis

    /** The hand a mind reaches out with, near enough. */
    private static Vec3 hand(Player p, float pt, boolean first, Camera cam) {
        if (first) {
            Vector3f f = cam.getLookVector(), l = cam.getLeftVector(), u = cam.getUpVector();
            return cam.getPosition().add(f.x() * 0.8 - l.x() * 0.45 - u.x() * 0.35, f.y() * 0.8 - l.y() * 0.45 - u.y() * 0.35, f.z() * 0.8 - l.z() * 0.45 - u.z() * 0.35);
        }
        float yaw = Mth.lerp(pt, p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), right = new Vec3(-f.z, 0, f.x);
        return p.getPosition(pt).add(f.scale(0.45)).add(right.scale(0.36)).add(0, p.getBbHeight() * 0.66, 0);
    }

    private static void held(Minecraft mc, float pt, float dt) {
        float[] from = new float[64], to = new float[64];
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 eye = cam.getPosition(), mid = null;
        int n = 0;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof TelekineticBlockEntity b)) continue;
            Vec3 at = b.visualPosition(pt).add(0, 0.5, 0);
            if (b.getMode() == TelekineticBlockEntity.THROWN) {
                Vec3 v = b.getDeltaMovement(), d = v.lengthSqr() < 1.0E-4 ? UP : v.normalize().scale(-1.0);
                Motes.emit(THREAD, 9_000 * dt).at(at).line(0.35, 3.0, d.x, d.y, d.z).speed(0.0, 5.0).life(0.2, 0.8).size(0.02, 0.10).go();
                Motes.emit(SPARKLE, 3_500 * dt).at(at).line(0.5, 3.0, d.x, d.y, d.z).speed(0.0, 2.0).life(0.6, 1.8).size(0.05, 0.2).go();
            } else {
                Motes.emit(VEIL, 420 * dt).at(at).shell(0.72).speed(-0.2, 0.3).whirl(0.0, 2.6).life(0.4, 1.3).size(0.015, 0.055).go();
            }
            if (n >= 16 || at.distanceToSqr(eye) > 90.0 * 90.0) continue;
            float k = b.getMode() == TelekineticBlockEntity.HELD ? 1.0F : b.getMode() == TelekineticBlockEntity.ORBIT ? (b.owner() == mc.player && mc.options.getCameraType().isFirstPerson() ? 0.4F : 0.6F) : 0.8F;
            Vec3 h = b.owner() instanceof Player p && b.getMode() != TelekineticBlockEntity.THROWN ? hand(p, pt, p == mc.player && mc.options.getCameraType().isFirstPerson(), cam) : at;
            Vec3 a = h.subtract(eye), c = at.subtract(eye);
            from[n * 4] = (float) a.x;
            from[n * 4 + 1] = (float) a.y;
            from[n * 4 + 2] = (float) a.z;
            from[n * 4 + 3] = k;
            to[n * 4] = (float) c.x;
            to[n * 4 + 1] = (float) c.y;
            to[n * 4 + 2] = (float) c.z;
            to[n * 4 + 3] = 0.80F;
            mid = at;
            n++;
        }
        if (n == 0) return;
        int count = n;
        Lumen.body("tether", mid, q -> q.v4("From", from).v4("To", to).i("Count", count).f("Hot", HOT[0], HOT[1], HOT[2]).f("Warm", WARM[0], WARM[1], WARM[2]));
    }

    static void grip(Vec3 at) {
        Lumen.front(at, 9.0, 7.0, 0.5, 0.7, 0.4);
        Motes.emit(THREAD, 2_600).at(at).shell(2.6).speed(-5.0, -11.0).whirl(0.0, 5.0).life(0.2, 0.5).size(0.015, 0.06).go();
        Motes.emit(SPARKLE, 1_200).at(at).ball(0.8).speed(0.2, 3.0).life(0.6, 1.8).size(0.04, 0.16).go();
    }

    static void shockwave(ClientLevel level, Vec3 at) {
        float near = ScreenFx.within(at.x, at.y, at.z, 14.0, 70.0);
        Lumen.front(at.add(0, 1, 0), 42.0, 60.0, 2.4, 1.6, 0.9);
        Lumen.front(at.add(0, 1, 0), 24.0, 34.0, 1.6, 0.8, 0.4);
        Lumen.flood(WARM, 0.22F * near);
        Lumen.kick(18.0F * near);
        ScreenFx.shake(0.75F * near);
        Motes.emit(THREAD, 34_000).at(at.add(0, 0.8, 0)).ring(1.5, 0.6, 0, 1, 0).speed(14.0, 52.0).life(0.3, 1.2).size(0.03, 0.15).drift(0, 3.0, 0).go();
        Motes.emit(SPARKLE, 16_000).at(at).land(9.0, 1.0).speed(1.0, 10.0).life(0.9, 3.0).size(0.05, 0.22).drift(0, 5.0, 0).go();
        Motes.emit(GROUND, 260).at(at).land(3.5, 0.8).speed(8.0, 26.0).life(1.0, 3.0).size(0.7, 2.4).go();
        Spectacle.tear(level, at, 1.5, 9.0, 260.0, 9.0, 13.0, 1.0, 0.12, 0.35F);
    }

    // ------------------------------------------------------------------ a soul leaving and coming home

    static void soul(Vec3 at, boolean out) {
        Vec3 c = at.add(0, 1, 0);
        float near = ScreenFx.within(c.x, c.y, c.z, 6.0, 40.0);
        Lumen.front(c, out ? 22.0 : 15.0, out ? 46.0 : 26.0, 1.5, 1.2, 0.7);
        Lumen.flood(WARM, 0.45F * near);
        Lumen.kick((out ? 26.0F : -20.0F) * near);
        ScreenFx.shake(0.3F * near);
        if (out) {
            Motes.emit(VEIL, 30_000).at(at).ring(0.7, 0.5, 0, 1, 0).speed(0.1, 1.2).whirl(0.6, 6.0).life(1.0, 3.6).size(0.025, 0.10).drift(0, 5.0, 0).over(1.1, 0.0).go();
            Motes.emit(THREAD, 12_000).at(c).shell(0.5).speed(4.0, 22.0).life(0.4, 1.4).size(0.02, 0.10).go();
            Motes.emit(SPARKLE, 16_000).at(c).ball(1.4).speed(0.5, 8.0).life(1.6, 5.0).size(0.05, 0.22).go();
        } else {
            Motes.emit(THREAD, 24_000).at(c).shell(9.0).speed(-9.0, -18.0).whirl(0.0, 8.0).life(0.4, 0.8).size(0.02, 0.10).over(0.3, 0.0).go();
            Motes.emit(SPARKLE, 12_000).at(c).ball(0.9).speed(0.3, 7.0).life(1.2, 3.8).size(0.05, 0.2).over(0.1, 0.55).go();
        }
    }

    // ------------------------------------------------------------------ each frame

    static void frame(Minecraft mc, float pt, float dt) {
        boolean first = mc.options.getCameraType().isFirstPerson();
        for (Player p : mc.level.players()) {
            Shell s = SHELLS.get(p.getUUID());
            boolean wants = (ClientTelekinesis.flags(p) & Telekinesis.F_SHIELD) != 0 || TkFlight.isFlying(p);
            if (s == null && !wants) continue;
            if (s == null) SHELLS.put(p.getUUID(), s = new Shell());
            boolean mine = p == mc.player && first;
            shield(p, s, pt, dt, mine);
            flight(p, s, pt, dt, mine);
        }
        if (SHELLS.size() > 64) SHELLS.keySet().removeIf(id -> mc.level.getPlayerByUUID(id) == null);
        held(mc, pt, dt);
        if (ClientAstral.isLocalAstral()) {
            // between the planes the air is full of slow lights
            Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
            Motes.emit(DRIFT, 1_900 * dt).at(eye).ball(34.0).speed(0.0, 0.5).life(3.0, 7.5).size(0.02, 0.09).go();
            Motes.emit(VEIL, 900 * dt).at(eye).ball(22.0).speed(0.0, 0.8).life(1.5, 4.0).size(0.02, 0.06).go();
        }
    }

    static void reset() {
        SHELLS.clear();
    }
}

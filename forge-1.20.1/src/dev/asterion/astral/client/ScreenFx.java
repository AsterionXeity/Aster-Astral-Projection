package dev.asterion.astral.client;

import dev.asterion.astral.AstralConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What a great effect does to the view itself: the camera shakes, the screen flashes, colour splits at the edges, the
 * picture smears toward its middle, and a ripple runs out over the screen from where something struck. All of it dies
 * away by itself within a second or so. Under falling stars and black holes night falls for as long as they last (the
 * picture is darkened; the sun and the clock stay where they are), with a galaxy in the sky, and what shines throws its light over the land.
 * <p>
 * The shake moves the camera; the rest is done by the astral screen shader (see {@link AstralFx}), so it goes when
 * screen effects are switched off.
 */
public final class ScreenFx {
    private static float trauma, flash, flashO, chroma, chromaO, blur, blurO, bloom, bloomO;
    private static float night, nightO, nightWant, gateR, gateRO, gateWant, hole, holeO, holeWant, spin, spinO;
    private static float fr = 1.0F, fg = 1.0F, fb = 1.0F;

    private static final class Shock {
        double x, y, z;
        int age = -1, life;
        float power;
    }

    private static final Shock[] SHOCKS = {new Shock(), new Shock()};

    private ScreenFx() {}

    /** How much of an effect at this place reaches the eye: all of it close by, none past {@code range}. */
    public static float near(double x, double y, double z, double range) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer == null || mc.level == null) return 0.0F;
        Vec3 c = mc.gameRenderer.getMainCamera().getPosition();
        double d = Math.sqrt(c.distanceToSqr(x, y, z));
        float k = (float) Mth.clamp(1.0 - d / range, 0.0, 1.0);
        return k * k * (3.0F - 2.0F * k);
    }

    /** Shakes the camera: 1 is a blast at your feet. */
    public static void shake(float amount) {
        trauma = Math.min(1.4F, Math.max(trauma, amount));
    }

    /** Floods the screen with a colour for a moment. */
    public static void flash(float[] c, float amount) {
        if (AstralConfig.REDUCE_FLASHING.get()) amount *= 0.12F;
        if (amount <= flash) return;
        flash = Math.min(1.0F, amount);
        fr = c[0];
        fg = c[1];
        fb = c[2];
    }

    /** Splits colour toward the screen's edges. */
    public static void chroma(float amount) {
        chroma = Math.min(1.0F, Math.max(chroma, amount));
    }

    /** Smears the picture toward its middle. */
    public static void blur(float amount) {
        blur = Math.min(1.0F, Math.max(blur, amount));
    }

    /** A ripple over the screen, running out from this place in the world. */
    public static void shock(double x, double y, double z, float power, int life) {
        Shock s = SHOCKS[0].age < 0 || (SHOCKS[1].age >= 0 && SHOCKS[0].age > SHOCKS[1].age) ? SHOCKS[0] : SHOCKS[1];
        s.x = x;
        s.y = y;
        s.z = z;
        s.age = 0;
        s.life = Math.max(4, life);
        s.power = power;
    }

    /**
     * Asked for every tick it is wanted: night falls over the world, 0 to 1. {@code hole} is how much of that is a black
     * hole's doing, which takes the light away as well.
     */
    static void night(float amount, float hole) {
        if (amount > nightWant) nightWant = Math.min(1.0F, amount);
        if (hole > holeWant) holeWant = Math.min(1.0F, hole);
    }

    /** How much of something far-reaching is there for the eye: all of it out to {@code full} blocks, none past {@code none}. */
    static float within(double x, double y, double z, double full, double none) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer == null || mc.level == null) return 0.0F;
        double d = Math.sqrt(mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z));
        float k = (float) Mth.clamp((none - d) / (none - full), 0.0, 1.0);
        return k * k * (3.0F - 2.0F * k);
    }

    // ------------------------------------------------------------------ light and waves over the land

    /** A light the screen shader throws on the world: held by its owner while asked for every tick, or a flash that dies away. */
    private static final class Lamp {
        Object owner;
        double x, y, z, xo, yo, zo;
        float reach, r, g, b, air, power, powerO, want;
        int age, life; // life 0: held

        float now(float pt) {
            return Mth.lerp(pt, powerO, power);
        }
    }

    private static final class Wave {
        double x, y, z;
        int age = -1, life;
        float reach, power, r, g, b;
    }

    private static final java.util.List<Lamp> LAMPS = new java.util.ArrayList<>();
    private static final Wave[] WAVES = {new Wave(), new Wave()};

    /** A light held up by {@code owner} for as long as it asks every tick; {@code air} is how much it hangs in the air (0 to 1). */
    static void lamp(Object owner, double x, double y, double z, float reach, float[] c, float power, float air) {
        Lamp l = null;
        for (Lamp o : LAMPS) if (o.owner == owner && o.life == 0) l = o;
        if (l == null) {
            l = new Lamp();
            l.owner = owner;
            l.x = x;
            l.y = y;
            l.z = z;
            LAMPS.add(l);
        }
        l.xo = l.x;
        l.yo = l.y;
        l.zo = l.z;
        l.x = x;
        l.y = y;
        l.z = z;
        l.reach = reach;
        l.r = c[0];
        l.g = c[1];
        l.b = c[2];
        l.air = air;
        l.want = power;
    }

    /** A flash of light over the land, gone within {@code life} ticks. */
    static void flare(double x, double y, double z, float reach, float[] c, float power, int life) {
        if (LAMPS.size() > 48) return;
        Lamp l = new Lamp();
        l.x = l.xo = x;
        l.y = l.yo = y;
        l.z = l.zo = z;
        l.reach = reach;
        l.r = c[0];
        l.g = c[1];
        l.b = c[2];
        l.air = 0.7F;
        l.power = l.powerO = l.want = power;
        l.life = Math.max(2, life);
        LAMPS.add(l);
    }

    /** A wave of light running out over the land from here, showing the edges of what it passes. */
    static void wave(double x, double y, double z, float reach, int life, float[] c, float power) {
        Wave w = WAVES[0].age < 0 || (WAVES[1].age >= 0 && WAVES[0].age * WAVES[1].life > WAVES[1].age * WAVES[0].life) ? WAVES[0] : WAVES[1];
        w.x = x;
        w.y = y;
        w.z = z;
        w.reach = reach;
        w.life = Math.max(4, life);
        w.age = 0;
        w.power = power;
        w.r = c[0];
        w.g = c[1];
        w.b = c[2];
    }

    private static void tickLights() {
        for (int i = LAMPS.size() - 1; i >= 0; i--) {
            Lamp l = LAMPS.get(i);
            l.powerO = l.power;
            if (l.life > 0) {
                float t = ++l.age / (float) l.life;
                l.power = l.want * Math.max(0.0F, 1.0F - t) * Math.max(0.0F, 1.0F - t);
                if (l.age > l.life) LAMPS.remove(i);
                continue;
            }
            l.power += (l.want - l.power) * (l.want > l.power ? 0.4F : 0.22F);
            if (l.want <= 0.0F) {
                l.xo = l.x;
                l.yo = l.y;
                l.zo = l.z;
                if (l.power < 0.01F) LAMPS.remove(i);
            }
            l.want = 0.0F;
        }
        for (Wave w : WAVES) if (w.age >= 0 && ++w.age >= w.life) w.age = -1;
    }

    /**
     * A blast at a place in the world, as it reaches the eye: shake, split colour and a ripple, weaker with distance,
     * and a flash of its colour for those close in. {@code power} 1 is a strike you would not want to stand under.
     */
    public static void blast(double x, double y, double z, float power, double range, float[] c) {
        float k = near(x, y, z, range);
        if (k <= 0.01F) return;
        flare(x, y + 2.0, z, 12.0F + 26.0F * power, c, 1.5F * power, 10 + (int) (16 * power));
        shake(power * k);
        chroma(power * k * 0.8F);
        shock(x, y, z, power * (0.35F + 0.65F * k), 16 + (int) (10 * power));
        float f = power * k * k * 0.55F;
        if (f > 0.04F) flash(c, f);
    }

    static void tick(Minecraft mc) {
        flashO = flash;
        chromaO = chroma;
        blurO = blur;
        nightO = night;
        holeO = hole;
        spinO = spin;
        bloomO = bloom;
        if (mc.isPaused()) return;
        trauma = trauma < 0.01F ? 0.0F : trauma * 0.88F;
        flash = flash < 0.005F ? 0.0F : flash * 0.78F;
        chroma = chroma < 0.005F ? 0.0F : chroma * 0.86F;
        blur = blur < 0.005F ? 0.0F : blur * 0.85F;
        // night comes down in a second and a half, and the day takes its time to come back
        if (nightWant >= night) nightHold = 50;
        else if (nightHold > 0) {
            // what brought the night is only just over: let the dark hang a moment before the day breaks
            nightHold--;
            nightWant = night;
        }
        night += Mth.clamp(nightWant - night, -1.0F / 70.0F, 1.0F / 30.0F);
        hole += Mth.clamp(holeWant - hole, -1.0F / 50.0F, 1.0F / 30.0F);
        spin = (spin + 0.0015F * hole) % Mth.TWO_PI;
        if (spin < spinO) spinO -= Mth.TWO_PI;
        nightWant = holeWant = 0.0F;
        gateRO = gateR;
        gateR += Mth.clamp(gateWant - gateR, -0.6F, 1.5F);
        gateWant = 0.0F;
        tickLights();
        // bright things bleed light while anything of ours is in the air
        float want = Vfx.alive() > 0 || GlitterFx.alive() > 400 ? 1.0F : 0.0F;
        bloom += (want - bloom) * 0.15F;
        if (bloom < 0.01F && want <= 0.0F) bloom = 0.0F;
        for (Shock s : SHOCKS) if (s.age >= 0 && ++s.age >= s.life) s.age = -1;
    }

    static void reset() {
        Lumen.reset();
        Spectacle.reset();
        trauma = flash = flashO = chroma = chromaO = blur = blurO = bloom = bloomO = 0.0F;
        night = nightO = nightWant = hole = holeO = holeWant = spin = spinO = gateR = gateRO = gateWant = 0.0F;
        nightHold = 0;
        LAMPS.clear();
        for (Wave w : WAVES) w.age = -1;
        for (Shock s : SHOCKS) s.age = -1;
    }

    /** Whether the screen shader has anything of ours to show. */
    static boolean wanted() {
        return flash > 0.0F || chroma > 0.0F || blur > 0.0F || night > 0.0F || !LAMPS.isEmpty() || WAVES[0].age >= 0 || WAVES[1].age >= 0 || bloom > 0.02F || SHOCKS[0].age >= 0 || SHOCKS[1].age >= 0;
    }

    /** Degrees to add to the view: yaw, pitch and roll. */
    static float[] shakeAngles(float pt) {
        float k = trauma * trauma * (float) (double) AstralConfig.SCREEN_SHAKE.get() * dev.asterion.astral.Tune.SHAKE.f();
        if (k <= 1.0E-4F) return null;
        Minecraft mc = Minecraft.getInstance();
        float t = mc.level == null ? 0.0F : (mc.level.getGameTime() % 100000L) + pt;
        return new float[] {k * 1.8F * wave(t, 1.9F, 0.0F), k * 1.5F * wave(t, 2.3F, 11.0F), k * 2.4F * wave(t, 1.6F, 23.0F)};
    }

    private static float wave(float t, float rate, float off) {
        return Mth.sin(t * rate + off) * 0.6F + Mth.sin(t * rate * 2.7F + off * 1.7F) * 0.4F;
    }

    static void upload(EffectInstance fx, Camera cam, float pt) {
        fx.safeGetUniform("Kick").set(Mth.lerp(pt, flashO, flash), Mth.lerp(pt, chromaO, chroma), Mth.lerp(pt, blurO, blur), 0.0F);
        float[] w = flow(cam);
        fx.safeGetUniform("Flow").set(w[0], w[1]);
        fx.safeGetUniform("KickCol").set(fr, fg, fb);
        fx.safeGetUniform("Bloom").set(Mth.lerp(pt, bloomO, bloom));
        for (int i = 0; i < SHOCKS.length; i++) {
            float[] s = place(SHOCKS[i], cam, pt);
            fx.safeGetUniform(i == 0 ? "Shock" : "Shock2").set(s[0], s[1], s[2], s[3]);
        }
    }

    private static float smooth(float k) {
        return k * k * (3.0F - 2.0F * k);
    }

    private static int nightHold;
    private static double gateX, gateY, gateZ;

    /** The sky of a constellation stands open here, this wide: the galaxy leaves it dark, so its own stars can be read. */
    static void gate(double x, double y, double z, float radius) {
        gateX = x;
        gateY = y;
        gateZ = z;
        gateWant = radius;
    }

    private static final Vector3f WELL = new Vector3f(0.0F, 1.0F, 0.0F);
    private static float wellFar = 1.0F;

    /** What the first screen pass needs: the night, the lights nearest the eye, the waves, and how to find a place from its depth. */
    static void uploadHeavens(EffectInstance fx, Camera cam, Matrix4f invProjView, float spirit, float shown, float pt) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 c = cam.getPosition();
        fx.safeGetUniform("InvProjView").set(invProjView);
        fx.safeGetUniform("CamPos").set((float) Mth.positiveModulo(c.x, 1024.0), (float) Mth.positiveModulo(c.y, 1024.0), (float) Mth.positiveModulo(c.z, 1024.0));
        float n = smooth(Mth.lerp(pt, nightO, night)) * shown, h = smooth(Mth.lerp(pt, holeO, hole)) * shown;
        fx.safeGetUniform("Night").set(n, h, 1.0F, mc.level.dimensionType().hasCeiling() ? 0.0F : shown);
        Vec3 at = ClientHoles.wellAt(pt);
        if (at != null) {
            Vec3 d = at.subtract(c);
            wellFar = (float) Math.max(0.5, d.length());
            WELL.set((float) (d.x / wellFar), (float) (d.y / wellFar), (float) (d.z / wellFar));
        }
        fx.safeGetUniform("Well").set(WELL.x(), WELL.y(), WELL.z(), h);
        fx.safeGetUniform("WellAt").set(wellFar, Mth.lerp(pt, spinO, spin));
        fx.safeGetUniform("Gate").set((float) (gateX - c.x), (float) (gateY - c.y), (float) (gateZ - c.z), Mth.lerp(pt, gateRO, gateR));
        fx.safeGetUniform("Spirit").set(spirit * shown);
        java.util.List<Lamp> best = new java.util.ArrayList<>(LAMPS);
        best.sort(java.util.Comparator.comparingDouble(l -> -l.now(pt) * l.reach / (8.0 + Math.sqrt(c.distanceToSqr(l.x, l.y, l.z)))));
        for (int i = 0; i < 4; i++) {
            Lamp l = i < best.size() ? best.get(i) : null;
            float p = l == null ? 0.0F : l.now(pt) * shown;
            if (p <= 0.001F) {
                fx.safeGetUniform("Lamp" + i).set(0.0F, 0.0F, 0.0F, 0.0F);
                fx.safeGetUniform("LampCol" + i).set(0.0F, 0.0F, 0.0F, 0.0F);
                continue;
            }
            fx.safeGetUniform("Lamp" + i).set((float) (Mth.lerp(pt, l.xo, l.x) - c.x), (float) (Mth.lerp(pt, l.yo, l.y) - c.y), (float) (Mth.lerp(pt, l.zo, l.z) - c.z), l.reach);
            fx.safeGetUniform("LampCol" + i).set(l.r * p, l.g * p, l.b * p, l.air);
        }
        for (int i = 0; i < WAVES.length; i++) {
            Wave w = WAVES[i];
            float t = w.age < 0 ? 1.0F : Mth.clamp((w.age + pt) / w.life, 0.0F, 1.0F);
            fx.safeGetUniform("Wave" + i).set((float) (w.x - c.x), (float) (w.y - c.y), (float) (w.z - c.z), w.reach * (1.0F - (1.0F - t) * (1.0F - t)));
            fx.safeGetUniform("WaveCol" + i).set(w.r, w.g, w.b, w.power * (1.0F - t * t) * shown);
        }
    }

    /** Where a ripple is on screen (0..1), how far out it has run (in screen heights) and how strong it still is. */
    private static float[] place(Shock s, Camera cam, float pt) {
        float[] none = {0.5F, 0.5F, 0.0F, 0.0F};
        if (s.age < 0) return none;
        Vec3 c = cam.getPosition();
        float[] at = toScreen(s.x - c.x, s.y - c.y, s.z - c.z, cam, 0.3);
        float t = Mth.clamp((s.age + pt) / s.life, 0.0F, 1.0F);
        float grow = 1.0F - (1.0F - t) * (1.0F - t);
        return new float[] {at[0], at[1], 0.02F + 1.5F * grow, s.power * (1.0F - t) * (1.0F - t)};
    }

    /** The point on screen everything streams out of: where your flight carries you, or the middle when it carries you nowhere. */
    static float[] flow(Camera cam) {
        Vec3 d = Mantle.far != null ? Mantle.far : Mantle.stream;
        if (d == null) return new float[] {0.5F, 0.5F};
        Vector3f f = cam.getLookVector();
        double z = d.x * f.x() + d.y * f.y() + d.z * f.z();
        if (z < 0.0) d = d.scale(-1.0); // flying backward it closes in on the point you leave
        float[] at = toScreen(d.x, d.y, d.z, cam, 0.05);
        // flying across the view that point is far off to the side: back to the middle, or all of the picture would smear
        float k = smooth((float) Mth.clamp((Math.abs(z) - 0.2) / 0.4, 0.0, 1.0)) * Math.min(1.0F, Mantle.rush * 3.0F);
        return new float[] {Mth.lerp(k, 0.5F, at[0]), Mth.lerp(k, 0.5F, at[1])};
    }

    /** Where something that lies this way from the eye is on screen (0..1); the middle if it is not ahead. */
    private static float[] toScreen(double rx, double ry, double rz, Camera cam, double least) {
        Minecraft mc = Minecraft.getInstance();
        Vector3f f = cam.getLookVector(), u = cam.getUpVector(), l = cam.getLeftVector();
        double z = rx * f.x() + ry * f.y() + rz * f.z();
        double fov = Math.toRadians(mc.options.fov().get()) * AstralFx.fovScale();
        double th = Math.tan(fov * 0.5);
        double aspect = mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight());
        float sx = 0.5F, sy = 0.5F;
        if (z > least) {
            double x = -(rx * l.x() + ry * l.y() + rz * l.z());
            double y = rx * u.x() + ry * u.y() + rz * u.z();
            sx = (float) Mth.clamp(0.5 + 0.5 * x / (z * th * aspect), -0.5, 1.5);
            sy = (float) Mth.clamp(0.5 + 0.5 * y / (z * th), -0.5, 1.5);
        }
        return new float[] {sx, sy};
    }
}

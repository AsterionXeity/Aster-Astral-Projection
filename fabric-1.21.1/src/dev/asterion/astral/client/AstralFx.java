package dev.asterion.astral.client;

import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralProjection;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The astral screen effect: a veil of woven light that sweeps in from the screen edges when you leave your
 * body, stars rushing past, down to one star, and opens back out when you return. While projecting it hangs
 * round the border with the starry void behind it, and closes inward as the cord strains.
 *
 * Values animate per tick through queued segments; the post shader reads them as uniforms each frame.
 */
public final class AstralFx {
    public static final ResourceLocation SHADER = AstralProjection.id("shaders/post/astral.json");
    /** Hole radius at which the rim is fully off screen. */
    static final float OPEN = 3.0F;

    private record Segment(int ticks, float hole, float voidA, float mix, boolean easeIn) {}

    private static final ArrayDeque<Segment> QUEUE = new ArrayDeque<>();
    private static Segment current;
    private static int segTick;
    private static float fromHole, fromVoid, fromMix;

    private static float hole = OPEN, holeO = OPEN;
    private static float voidA, voidAO;
    private static float mix, mixO;
    private static float strain, strainO;
    private static boolean astral, physical, etheric;
    private static float danger, dangerO, dirX, dirY = -1.0F, bodyDanger, bodyDangerO;
    private static float power, powerO;
    /** Hole radius of the resting rift (a band of void around the screen border), and of the power rim outside projection. */
    private static final float ASTRAL_HOLE = 0.98F, POWER_HOLE = 1.01F;
    /** How much of the astral look shows: all of it on the astral plane, 70% on the etheric, 40% on the physical. */
    private static float strength = 1.0F, strengthO = 1.0F;

    private static boolean loadFailed;
    private static boolean warnedReflection;
    private static Field passesField;

    // ------------------------------------------------------------------ triggers

    static void enter() {
        QUEUE.clear();
        current = null;
        if (hole > 1.9F) hole = holeO = 1.9F;
        QUEUE.add(new Segment(12, 0.0F, 1.0F, 0.45F, true));   // the rim sweeps in and closes to a point
        QUEUE.add(new Segment(4, 0.0F, 1.0F, 1.0F, false));    // a breath inside the void
        QUEUE.add(new Segment(16, ASTRAL_HOLE, 0.85F, 1.0F, false)); // opens onto the astral world
    }

    /** Starts closing the rift before a manual return; answers how many ticks until it is shut. */
    static int beginManualReturn() {
        if (!effectsWanted()) return 0;
        QUEUE.clear();
        current = null;
        QUEUE.add(new Segment(9, 0.0F, 1.0F, mix, true));
        return 9;
    }

    static void cancelReturn() {
        QUEUE.clear();
        current = null;
    }

    static void exit(boolean alreadyClosing) {
        if (!alreadyClosing) {
            QUEUE.clear();
            current = null;
            QUEUE.add(new Segment(6, 0.0F, 1.0F, mix, true));
        }
        QUEUE.add(new Segment(4, 0.0F, 1.0F, 0.5F, false));
        QUEUE.add(new Segment(16, OPEN, 0.0F, 0.0F, false));   // the reverse: opens from a point back out to the world
    }

    /** Changing plane leaves the rift where it is: only the colour eases over to the new plane's (see tick). */
    static void planeShift() {
    }

    // ------------------------------------------------------------------ ticking

    static void tick(Minecraft mc, ClientAstral.Info me, float newStrain) {
        holeO = hole;
        voidAO = voidA;
        mixO = mix;
        strainO = strain;
        powerO = power;
        astral = me != null;
        physical = me != null && me.physical;
        etheric = me != null && me.etheric;
        strain += (newStrain - strain) * 0.25F;
        strengthO = strength;
        float floor = physical ? 0.4F : etheric ? 0.7F : 1.0F;
        float wantStrength = astral && current == null && QUEUE.isEmpty() ? floor + (1.0F - floor) * strain : 1.0F;
        strength += (wantStrength - strength) * 0.1F;
        float wantPower = AstralConfig.POWER_EFFECTS.get() ? ClientTelekinesis.powerLevel() : 0.0F;
        power += (wantPower - power) * (wantPower > power ? 0.3F : 0.12F);
        if (power < 0.003F) power = 0.0F;
        updateDanger(mc, me);

        if (current == null && !QUEUE.isEmpty()) startNext();
        if (current != null) {
            segTick++;
            float t = Math.min(1.0F, segTick / (float) current.ticks);
            float e = current.easeIn ? t * t : 1.0F - (1.0F - t) * (1.0F - t);
            hole = Mth.lerp(e, fromHole, current.hole);
            voidA = Mth.lerp(e, fromVoid, current.voidA);
            mix = Mth.lerp(t, fromMix, current.mix);
            if (segTick >= current.ticks) {
                current = null;
                if (!QUEUE.isEmpty()) startNext();
            }
        } else {
            float th, tv, tm;
            if (astral) {
                // the cord giving out: the border closes in, gently at first, until only a point of the world is left
                th = Mth.lerp((float) Math.pow(Mth.clamp(strain, 0.0F, 1.0F), 1.5), ASTRAL_HOLE, 0.06F);
                tv = 0.85F;
                tm = 1.0F;
            } else {
                // in the body, using a power draws just the crackling rim in at the edges
                th = power > 0.0F ? Mth.lerp(power, OPEN, POWER_HOLE) : OPEN;
                tv = 0.0F;
                tm = 0.0F;
            }
            hole += (th - hole) * 0.15F;
            voidA += (tv - voidA) * 0.15F;
            mix += (tm - mix) * 0.15F;
            if (!astral && power <= 0.0F && hole > OPEN - 0.02F) hole = OPEN;
            if (!astral && mix < 0.003F) mix = 0;
        }
        manageShader(mc);
    }

    /** Hostile creatures within reach of the spirit pull the screen edges red toward them; danger to the body comes from the server. */
    private static void updateDanger(Minecraft mc, ClientAstral.Info me) {
        dangerO = danger;
        bodyDangerO = bodyDanger;
        float target = 0.0F, tx = 0.0F, ty = 0.0F;
        LocalPlayer pl = mc.player;
        boolean sense = me != null && pl != null && mc.level != null && AstralConfig.DANGER_SENSE.get();
        if (sense) {
            double r = dev.asterion.astral.Telekinesis.DANGER_RADIUS;
            Vec3 eye = pl.getEyePosition();
            Vec3 f = pl.getViewVector(1.0F);
            Vec3 right = f.cross(new Vec3(0, 1, 0));
            right = right.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : right.normalize();
            Vec3 up = right.cross(f);
            for (Entity e : mc.level.getEntities(pl, pl.getBoundingBox().inflate(r), e -> e instanceof Enemy && e instanceof LivingEntity && e.isAlive())) {
                Vec3 d = e.getBoundingBox().getCenter().subtract(eye);
                double dist = d.length();
                if (dist > r) continue;
                float prox = (float) (1.0 - dist / r);
                target = Math.max(target, prox);
                double sx = d.dot(right), sy = d.dot(up);
                double l = Math.sqrt(sx * sx + sy * sy);
                if (l < 1.0E-3) {
                    sx = 0;
                    sy = -1;
                    l = 1;
                }
                float w = prox * prox;
                tx += (float) (sx / l) * w;
                ty += (float) (sy / l) * w;
            }
        }
        danger += (target - danger) * 0.2F;
        float tl = (float) Math.sqrt(tx * tx + ty * ty);
        if (tl > 1.0E-4F) {
            dirX += (tx / tl - dirX) * 0.35F;
            dirY += (ty / tl - dirY) * 0.35F;
        }
        float bt = sense ? ClientTelekinesis.bodyThreat() : 0.0F;
        bodyDanger += (bt - bodyDanger) * 0.2F;
    }

    static float danger(float pt) {
        return Mth.lerp(pt, dangerO, danger);
    }

    static float bodyDanger(float pt) {
        return Mth.lerp(pt, bodyDangerO, bodyDanger);
    }

    /** How much of the glowing border stands at the edges of the screen, 0..1. */
    static float border(float pt) {
        return shaderRunning() ? Mth.clamp((1.6F - Mth.lerp(pt, holeO, hole)) / 0.4F, 0.0F, 1.0F) : 0.0F;
    }

    static float power(float pt) {
        return Mth.lerp(pt, powerO, power);
    }

    private static void startNext() {
        current = QUEUE.poll();
        segTick = 0;
        fromHole = hole;
        fromVoid = voidA;
        fromMix = mix;
    }

    private static boolean effectsWanted() {
        return AstralConfig.SCREEN_EFFECTS.get() && !loadFailed;
    }

    private static boolean animating() {
        return current != null || !QUEUE.isEmpty() || hole < OPEN - 0.01F || mix > 0.002F;
    }

    private static void manageShader(Minecraft mc) {
        GameRenderer gr = mc.gameRenderer;
        PostChain chain = gr.currentEffect();
        boolean ours = chain != null && SHADER.toString().equals(chain.getName());
        boolean want = effectsWanted() && (astral || animating() || ClientTeleport.active() || ClientHoles.lensWanted() || ScreenFx.wanted());
        if (want && chain == null) {
            ((dev.asterion.astral.fabric.mixin.client.GameRendererAccess) gr).asterian_astral$load(SHADER);
            if (gr.currentEffect() == null) {
                loadFailed = true;
                AstralProjection.LOG.warn("Astral screen effect could not be loaded; falling back to the plain overlay");
            }
        } else if (!want && ours) {
            gr.shutdownEffect();
        }
    }

    /** The astral screen effect is up: it is not to be switched off from outside. */
    public static boolean running() {
        return shaderRunning();
    }

    static boolean shaderRunning() {
        PostChain chain = Minecraft.getInstance().gameRenderer.currentEffect();
        return chain != null && SHADER.toString().equals(chain.getName());
    }

    static void reset(Minecraft mc) {
        QUEUE.clear();
        current = null;
        hole = holeO = OPEN;
        voidA = voidAO = mix = mixO = strain = strainO = 0;
        danger = dangerO = bodyDanger = bodyDangerO = power = powerO = 0;
        strength = strengthO = 1.0F;
        astral = physical = etheric = false;
        loadFailed = false;
        ScreenFx.reset();
        if (mc != null && mc.gameRenderer != null && shaderRunning()) mc.gameRenderer.shutdownEffect();
    }

    // ------------------------------------------------------------------ per frame

    private static final Matrix4f INV = new Matrix4f();

    /**
     * Before the hand is drawn, which wipes the depth of the world: keeps that depth for the screen shader, and tells it
     * all it needs to know this frame.
     */
    static void upload(Camera camera, Matrix4f projection, Matrix4f view, float pt) {
        Lumen.world(camera, projection, view, pt);
        Minecraft mc = Minecraft.getInstance();
        PostChain chain = mc.gameRenderer.currentEffect();
        if (chain == null || mc.level == null || !SHADER.toString().equals(chain.getName())) return;
        List<?> passes = passes(chain);
        if (passes == null) return;
        RenderTarget main = mc.getMainRenderTarget(), keep = chain.getTempTarget("keep");
        if (keep != null) {
            keep.copyDepthFrom(main);
            main.bindWrite(false);
        }
        INV.set(projection).mul(view).invert();
        float h = Mth.lerp(pt, holeO, hole);
        float v = Mth.lerp(pt, voidAO, voidA) * (float) (double) AstralConfig.VOID_OPACITY.get();
        // the grey, outlined look is for the world: the pocket realm keeps its own colours
        float m = Mth.lerp(pt, mixO, mix) * (StarTreeScreen.showing() ? 0.0F : 1.0F - ClientPocket.covering(pt));
        float s = Mth.lerp(pt, strainO, strain);
        v = Mth.lerp(s, v, 1.0F); // and the void beyond it turns solid, whatever its opacity setting
        float time = ((mc.level.getGameTime() % 72000L) + pt) / 20.0F;
        float yaw = camera.getYRot() * Mth.DEG_TO_RAD;
        float pitch = camera.getXRot() * Mth.DEG_TO_RAD;
        float fov = (float) Math.toRadians(mc.options.fov().get());
        float[] lens = ClientHoles.lens(camera, pt);
        for (Object o : passes) {
            if (!(o instanceof PostPass pass)) continue;
            EffectInstance fx = pass.getEffect();
            fx.safeGetUniform("AstralTime").set(time);
            fx.safeGetUniform("Hole").set(h);
            fx.safeGetUniform("VoidAlpha").set(v);
            fx.safeGetUniform("Mix").set(m);
            fx.safeGetUniform("Strain").set(s);
            fx.safeGetUniform("Cam").set(yaw, pitch, fov);
            float dl = (float) Math.sqrt(dirX * dirX + dirY * dirY);
            fx.safeGetUniform("Danger").set(danger(pt), dl > 1.0E-4F ? dirX / dl : 0.0F, dl > 1.0E-4F ? dirY / dl : -1.0F, bodyDanger(pt));
            fx.safeGetUniform("Power").set(power(pt));
            fx.safeGetUniform("Strength").set(Mth.lerp(pt, strengthO, strength));
            fx.safeGetUniform("Warp").set(ClientTeleport.warp(pt));
            fx.safeGetUniform("Lens").set(lens[0], lens[1], lens[2], lens[3]);
            ScreenFx.upload(fx, camera, pt);
            float shown = StarTreeScreen.showing() ? 0.0F : 1.0F - ClientPocket.covering(pt);
            ScreenFx.uploadHeavens(fx, camera, INV, m * Mth.lerp(pt, strengthO, strength), shown, pt);
        }
    }

    static List<?> passes(PostChain chain) {
        try {
            if (passesField == null) {
                for (Field f : PostChain.class.getDeclaredFields()) {
                    if (!List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    if (f.get(chain) instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof PostPass) {
                        passesField = f;
                        break;
                    }
                }
                if (passesField == null) return null;
            }
            return (List<?>) passesField.get(chain);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            if (!warnedReflection) {
                warnedReflection = true;
                AstralProjection.LOG.warn("Could not reach the astral shader's passes; the rift will not animate", ex);
            }
            return null;
        }
    }

    /** A slight widening of view while the rift is closed. */
    static float fovScale() {
        if (current == null && QUEUE.isEmpty()) return 1.0F;
        float closed = 1.0F - Mth.clamp(hole / 1.4F, 0.0F, 1.0F);
        return 1.0F + 0.08F * closed;
    }

    /** Fallback when the shader is off: a soft flash while a transition plays. */
    static float flash() {
        if (shaderRunning() || (current == null && QUEUE.isEmpty())) return 0;
        return 1.0F - Mth.clamp(hole / 1.4F, 0.0F, 1.0F);
    }

    private AstralFx() {}
}

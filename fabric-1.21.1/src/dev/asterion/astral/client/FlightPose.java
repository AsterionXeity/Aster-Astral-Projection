package dev.asterion.astral.client;

import dev.asterion.astral.AstralConfig;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The limb pose shared by every way of flying (a spirit, or telekinetic flight). It has two postures:
 * <ul>
 * <li>Cruising and hovering, the body only tips a little forward and the limbs move with the Asterian Flight
 * creative-flight motion (ported from the asterian_flight add-on, whose formulas come from Fresh Animations' Player
 * add-on by FreshLX: personal use only). Other cruise postures can be picked in the client config.</li>
 * <li>Boosting, the body lies level and holds a superhero posture (one fist forward, both fists, or arms swept
 * back), in the spirit of Enhanced Flight's postures but written from scratch.</li>
 * </ul>
 */
public final class FlightPose {
    /** Postures while cruising or hovering. */
    public enum Cruise { FLOWING, ARMS_DOWN, ARMS_OUT, ARMS_FORWARD }

    /** Postures while boosting, lying level. */
    public enum Boost { ONE_FIST, BOTH_FISTS, ARMS_BACK }

    private static final float PI = Mth.PI;

    /** Degrees the body tips forward when cruising at full speed (boosting it lies level instead). */
    static final float CRUISE_LEAN = 20.0F;

    private static final class State {
        final float r, rid;
        float limbPos, limbPosO;
        final FlightMotion.Ease limbSpeed = new FlightMotion.Ease();
        boolean init;
        long last;
        float forwdDrag, sidwdDrag, speedDrag, strafe, carveDrag, turnDrag, open;

        State(Player p) {
            Random rnd = new Random(p.getUUID().hashCode() * 31L + 7L);
            r = rnd.nextFloat() * 2.0F * PI;
            rid = rnd.nextFloat();
        }
    }

    private static final Map<Player, State> STATES = new WeakHashMap<>();
    /** Models whose part positions were moved: put back before their next pose, since the models are shared. */
    private static final Set<PlayerModel<?>> MOVED = Collections.newSetFromMap(new IdentityHashMap<>());

    /** Once a tick for each flyer: the stride clock the motion runs on (flying, the walk animation itself is held still). */
    static void tick(Player p) {
        State s = STATES.computeIfAbsent(p, State::new);
        double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
        s.limbPosO = s.limbPos;
        float f = Math.min((float) Math.sqrt(dx * dx + dz * dz) * 4.0F, 1.0F);
        s.limbSpeed.to(f, 0.35F);
        s.limbPos += s.limbSpeed.x;
    }

    /**
     * How far the body tips forward, in degrees: a little while cruising (more when diving), lining up with the
     * flight path once boosting ({@code level}, the full lean), and back a touch when drifting backward.
     */
    static float lean(float fwdN, float vertN, float boost, float level) {
        float cruise = fwdN <= 0.0F ? fwdN * 12.0F
                : CRUISE_LEAN * fwdN + 15.0F * Mth.clamp(-vertN, 0.0F, 1.0F) * fwdN;
        return Mth.lerp(boost, cruise, level);
    }

    /** Before a model is posed: undo the part positions a flight pose moved last time. */
    public static void restore(PlayerModel<?> model) {
        if (MOVED.isEmpty() || !MOVED.remove(model)) return;
        for (ModelPart part : new ModelPart[] {model.head, model.hat, model.body, model.jacket, model.rightArm, model.leftArm,
                model.rightSleeve, model.leftSleeve, model.rightLeg, model.leftLeg, model.rightPants, model.leftPants}) {
            PartPose ip = part.getInitialPose();
            part.x = ip.x;
            part.y = ip.y;
            part.z = ip.z;
            part.xRot = ip.xRot;
            part.yRot = ip.yRot;
            part.zRot = ip.zRot;
        }
    }

    private static float rad(float deg) {
        return deg * Mth.DEG_TO_RAD;
    }

    /**
     * Poses a flyer.
     *
     * @param yaw   which way the body points, in degrees
     * @param amt   how far the flight pose shows (0 to 1, easing in and out)
     * @param fwd   forward speed, -1 to 1 (1 is cruising speed)
     * @param side  sideways speed, -1 to 1, + to the right
     * @param boost how far into the boost posture (0 to 1)
     * @param rise  vertical speed, -1 to 1, + rising
     * @param lean  degrees the whole body is tipped forward (the head turns back up by most of it)
     * @param turn  how fast the flyer turns, -1 to 1, + to the right
     * @param carve bank intensity in -1..1 (-1 banking left, +1 banking right)
     */
    static void apply(PlayerModel<?> model, Player p, float age, float yaw, float amt, float fwd, float side, float boost, float rise, float lean, float carve, float turn) {
        if (amt <= 0.001F) return;
        State s = STATES.computeIfAbsent(p, State::new);
        float pt = Mth.clamp(age - p.tickCount, 0.0F, 1.0F);
        long now = System.nanoTime();
        float dt = s.init ? Mth.clamp((now - s.last) / 1.0E9F, 0.0F, 0.1F) : 0.0F;
        s.last = now;
        float limbPos = Mth.lerp(pt, s.limbPosO, s.limbPos);
        float ls = Mth.clamp(s.limbSpeed.at(pt), 0.0F, 1.0F);
        s.init = true;

        // ---- Asterian Flight: the creative-flight motion (var.fly_*), always fully flying
        float a8 = Math.min(1.0F, dt * 8.0F), b8 = Math.max(0.0F, 1.0F - dt * 8.0F);
        s.forwdDrag = fwd * a8 + s.forwdDrag * b8;
        s.sidwdDrag = side * a8 + s.sidwdDrag * b8;
        s.speedDrag = ls * a8 + s.speedDrag * b8;
        s.carveDrag = carve * a8 + s.carveDrag * b8;
        s.turnDrag += (turn - s.turnDrag) * Math.min(1.0F, dt * 5.0F);
        float speedDelta = s.speedDrag - ls;
        s.strafe += (FlightMotion.smooth((Math.abs(side) - 0.2F) / 0.6F) - s.strafe) * Math.min(1.0F, dt * 4.0F);

        float fd = s.forwdDrag, sd = s.sidwdDrag, spd = s.speedDrag, st = s.strafe;
        float idle = s.r + age / (11.5F - 2.0F * s.rid);
        float t = limbPos / 6.0F + age / 16.0F;
        float legT = limbPos * 0.58F + PI / 2.0F;
        float still = 1.0F - Math.min(1.0F, 3.0F * ls);
        float accNeg = Mth.clamp(speedDelta * 2.5F * fd, -1.0F, 0.0F);
        float acc = Mth.clamp(speedDelta * 2.5F * fd, -1.0F, 1.0F);

        float bodyRx = rad(3.0F * Mth.cos(PI / 4.0F + t) * ls - 15.0F * spd * Math.min(0.0F, fd) - 30.0F * accNeg);
        float bodyBob = 0.7F * Mth.sin(idle) + 0.5F * Mth.cos(-PI / 4.0F + t) * ls;
        float headRx = -bodyRx / 2.0F + rad(-15.0F * accNeg);

        float laX = rad(-7.0F * Mth.cos(t) * ls + 30.0F * spd * (fd + Math.max(0.0F, sd * st) / 2.0F) - 60.0F * acc);
        float laY = rad(-10.0F);
        float laZ = rad(-10.0F + 12.0F * speedDelta - 3.0F * Mth.cos(0.5235988F * Mth.sin(t) * (1.0F - ls) + idle)
                - Math.max(0.0F, 20.0F * spd * sd * st));
        float raX = rad(-7.0F * Mth.sin(t) * ls + 30.0F * spd * (fd + Math.max(0.0F, -sd * st) / 2.0F) - 60.0F * acc);
        float raY = rad(10.0F);
        float raZ = rad(10.0F - 12.0F * speedDelta + 3.0F * Mth.cos(-0.5235988F * Mth.sin(t) * (1.0F - ls) + idle)
                - Math.min(0.0F, 20.0F * spd * sd * st));
        float armTzR = raX, armTzL = laX;

        float pullL = (Math.min(0.0F, fd) + 2.0F * Math.min(0.0F, sd)) * ls;
        float pullR = (Math.min(0.0F, fd) + 2.0F * Math.min(0.0F, -sd)) * ls;
        float lLegTy = bodyBob - (1.0F + Mth.sin(legT / 3.0F - Mth.cos(legT / 3.0F) * still)) * (1.0F - 0.9F * ls) + pullL;
        float rLegTy = bodyBob - (1.0F - Mth.sin(legT / 3.0F + Mth.cos(legT / 3.0F) * still)) * (1.0F - 0.9F * ls) + pullR;
        float lLegTz = lLegTy - bodyBob + pullL, rLegTz = rLegTy - bodyBob + pullR;
        float llX = rad(5.0F + 8.0F * Mth.cos(-0.5235988F * Mth.sin(t / 1.2F) * (1.0F - ls) + idle) + 7.0F * Mth.cos(t) * ls
                - 3.0F * lLegTy + 25.0F * spd * (fd + Math.abs(sd * st) / 2.0F));
        float rlX = rad(5.0F + 8.0F * Mth.cos(0.5235988F * Mth.sin(t / 1.2F) * (1.0F - ls) + idle) + 7.0F * Mth.sin(t) * ls
                - 3.0F * rLegTy + 25.0F * spd * (fd + Math.abs(sd * st) / 2.0F));
        float llY = rad(-4.0F * (1.0F - still)), rlY = rad(4.0F * (1.0F - still));
        float legZ = rad(-20.0F * spd * sd * st);
        float llZ = llX * llY + legZ, rlZ = rlX * rlY + legZ;

        // ---- left and right: turning on the spot, arms and feet trail a little behind the turn. Drifting sideways, the
        // body leans into it, the arm on the far side streams out, the near one tucks in, and the legs trail together
        float tn = s.turnDrag, spin = Math.abs(tn);
        float sw = FlightMotion.smooth(Math.abs(sd) / 0.7F) * Math.abs(sd) / (Math.abs(sd) + Math.abs(fd) + 1.0E-4F);
        float sway = rad(3.0F * Mth.cos(idle));
        raX = Mth.lerp(sw, raX, 0.06F + sway) - 0.10F * tn;
        laX = Mth.lerp(sw, laX, 0.06F - sway) + 0.10F * tn;
        raY = Mth.lerp(sw, raY, 0.0F);
        laY = Mth.lerp(sw, laY, 0.0F);
        raZ = Mth.lerp(sw, raZ, 0.24F + (sd < 0.0F ? -0.42F : -0.14F) * sd) + 0.14F * spin;
        laZ = Mth.lerp(sw, laZ, -0.24F - (sd > 0.0F ? 0.42F : 0.14F) * sd) - 0.14F * spin;
        rlX = Mth.lerp(sw, rlX, 0.06F + (sd > 0.0F ? 0.16F * sd : 0.0F) + 0.5F * sway);
        llX = Mth.lerp(sw, llX, 0.06F + (sd < 0.0F ? -0.16F * sd : 0.0F) - 0.5F * sway);
        rlY = Mth.lerp(sw, rlY, 0.0F);
        llY = Mth.lerp(sw, llY, 0.0F);
        rlZ = Mth.lerp(sw, rlZ, 0.035F - 0.24F * sd) - 0.09F * tn;
        llZ = Mth.lerp(sw, llZ, -0.035F - 0.24F * sd) - 0.09F * tn;
        lLegTy = Mth.lerp(sw, lLegTy, bodyBob);
        rLegTy = Mth.lerp(sw, rLegTy, bodyBob);
        lLegTz *= 1.0F - sw;
        rLegTz *= 1.0F - sw;
        armTzR *= 1.0F - sw;
        armTzL *= 1.0F - sw;

        // ---- other cruise postures
        Cruise cruise = AstralConfig.CRUISE_POSE.get();
        boolean flowing = cruise == Cruise.FLOWING, rightLeads = p.getMainArm() == HumanoidArm.RIGHT;
        if (!flowing) {
            float swayA = Mth.sin(age * 0.07F) * 0.03F, swayB = Mth.sin(age * 0.07F + 1.7F) * 0.03F;
            float drift = Mth.sin(age * 0.055F) * 0.04F, flutter = Mth.sin(age * 0.45F) * 0.05F * ls;
            raY = laY = rlY = llY = 0.0F;
            rlX = 0.1F + flutter + swayB;
            llX = 0.1F - flutter + swayA;
            rlZ = 0.02F;
            llZ = -0.02F;
            switch (cruise) {
                case ARMS_OUT -> {
                    raX = 0.05F + swayA; raZ = 1.15F + drift;
                    laX = 0.05F + swayB; laZ = -1.15F - drift;
                    rlZ = 0.07F; llZ = -0.07F;
                }
                case ARMS_FORWARD -> {
                    raX = -1.3F + swayA; raZ = -0.05F;
                    laX = -1.3F + swayB; laZ = 0.05F;
                }
                default -> { // ARMS_DOWN
                    raX = 0.12F + swayA; raZ = 0.08F + drift;
                    laX = 0.12F + swayB; laZ = -0.08F - drift;
                }
            }
        }
        if (rise > 0.0F) {
            // rising: arms pressed down and back, legs trailing below
            raX += 0.25F * rise;
            laX += 0.25F * rise;
            rlX += 0.08F * rise;
            llX += 0.08F * rise;
        } else if (rise < 0.0F) {
            // sinking: arms lift outward
            float f = -rise;
            raZ += 0.5F * f;
            laZ -= 0.5F * f;
            raX -= 0.2F * f;
            laX -= 0.2F * f;
        }

        // ---- boost postures, lying level
        float bf = Mth.sin(age * 0.6F) * 0.02F;
        float c = s.carveDrag, hard = Math.abs(c); // + banking right
        float braX, braY = 0.0F, braZ, blaX, blaY = 0.0F, blaZ;
        switch (AstralConfig.BOOST_POSE.get()) {
            case BOTH_FISTS -> {
                braX = -2.9F; braY = -c * 0.10F; braZ = 0.12F - c * 0.24F;
                blaX = -2.9F; blaY = -c * 0.10F; blaZ = -0.12F - c * 0.24F;
            }
            case ARMS_BACK -> {
                braX = 0.3F + c * 0.12F; braZ = 0.2F + Math.max(0.0F, c) * 0.30F - Math.min(0.0F, c) * 0.08F;
                blaX = 0.3F - c * 0.12F; blaZ = -0.2F - Math.max(0.0F, -c) * 0.30F + Math.min(0.0F, -c) * 0.08F;
            }
            default -> { // ONE_FIST: the leading fist thrust out ahead, the other arm along the side
                // the arm on the inside of a bank opens like a wing, whichever arm it is: the leading one sweeps out from
                // ahead until it mirrors what the other does. On the outside, the leading fist leans in and the other arm is
                // swept up and back
                float wingIn = Math.max(0.0F, rightLeads ? -c : c), wingOut = Math.max(0.0F, rightLeads ? c : -c);
                float wingX = 0.20F + 0.12F * wingIn + 0.45F * wingOut, wing = 0.16F + 0.95F * wingIn + 0.50F * wingOut;
                s.open += (FlightMotion.smooth(wingOut / 0.75F) - s.open) * Math.min(1.0F, dt * 5.0F);
                float open = s.open; // it has the longest way to go, so it takes its time; wingOut: banking to the leading arm's own side
                float leadX = Mth.lerp(open, -2.98F, -PI - 0.20F - 0.12F * wingOut);
                float leadOut = Mth.lerp(open, 0.06F - 0.40F * wingIn, PI - 0.16F - 0.95F * wingOut);
                if (rightLeads) {
                    braX = leadX; braZ = -leadOut;
                    blaX = wingX; blaZ = -wing;
                } else {
                    blaX = leadX; blaZ = leadOut;
                    braX = wingX; braZ = wing;
                }
            }
        }

        float b = boost;
        raX = Mth.lerp(b, raX, braX);
        raY = Mth.lerp(b, raY, braY);
        raZ = Mth.lerp(b, raZ, braZ);
        laX = Mth.lerp(b, laX, blaX);
        laY = Mth.lerp(b, laY, blaY);
        laZ = Mth.lerp(b, laZ, blaZ);
        // the back arches and the legs follow the curve of the turn together; one foot rides a little higher
        rlX = Mth.lerp(b, rlX, (rightLeads ? 0.05F : 0.20F) + bf + 0.16F * hard);
        llX = Mth.lerp(b, llX, (rightLeads ? 0.20F : 0.05F) - bf + 0.16F * hard);
        rlY = Mth.lerp(b, rlY, 0.0F);
        llY = Mth.lerp(b, llY, 0.0F);
        rlZ = Mth.lerp(b, rlZ, 0.02F - c * 0.27F);
        llZ = Mth.lerp(b, llZ, -0.02F - c * 0.27F);

        if (model.attackTime <= 0.0F) {
            model.rightArm.xRot = Mth.lerp(amt, model.rightArm.xRot, raX);
            model.rightArm.yRot = Mth.lerp(amt, model.rightArm.yRot, raY);
            model.rightArm.zRot = Mth.lerp(amt, model.rightArm.zRot, raZ);
            model.leftArm.xRot = Mth.lerp(amt, model.leftArm.xRot, laX);
            model.leftArm.yRot = Mth.lerp(amt, model.leftArm.yRot, laY);
            model.leftArm.zRot = Mth.lerp(amt, model.leftArm.zRot, laZ);
        }
        model.rightLeg.xRot = Mth.lerp(amt, model.rightLeg.xRot, rlX);
        model.rightLeg.yRot = Mth.lerp(amt, model.rightLeg.yRot, rlY);
        model.rightLeg.zRot = Mth.lerp(amt, model.rightLeg.zRot, rlZ);
        model.leftLeg.xRot = Mth.lerp(amt, model.leftLeg.xRot, llX);
        model.leftLeg.yRot = Mth.lerp(amt, model.leftLeg.yRot, llY);
        model.leftLeg.zRot = Mth.lerp(amt, model.leftLeg.zRot, llZ);

        float flow = flowing ? 1.0F - b : 0.0F; // how much of the Asterian Flight torso sway and bob shows
        float torso = bodyRx * flow;
        model.body.xRot = Mth.lerp(amt, model.body.xRot, Mth.lerp(b, torso, 0.0F));
        model.body.yRot = Mth.lerp(amt * b, model.body.yRot, 0.0F);
        model.body.zRot = Mth.lerp(amt * b, model.body.zRot, 0.0F);
        // keep the face looking ahead while the body tips into the flight, turning slightly into the carve
        model.head.xRot = Math.max(model.head.xRot - lean * amt * Mth.DEG_TO_RAD * 0.9F, -1.75F) + headRx * flow * amt;
        model.head.zRot = Mth.lerp(amt * b, model.head.zRot, -c * 0.42F);

        float w = amt * flow;
        if (w > 0.001F) {
            // the torso sways about the hips and everything above follows; the legs dangle and draw up a little
            float bodyTy = 12.0F - Mth.cos(torso) * 12.0F + bodyBob, bodyTz = -Mth.sin(torso) * 12.0F;
            move(model.body, 0.0F, bodyTy, bodyTz, w);
            move(model.head, 0.0F, bodyTy, bodyTz, w);
            if (model.attackTime <= 0.0F) {
                move(model.rightArm, 0.0F, bodyTy + Mth.cos(torso) * 2.0F - 2.0F, bodyTz + Mth.sin(torso) * 2.0F + armTzR, w);
                move(model.leftArm, 0.0F, bodyTy + Mth.cos(torso) * 2.0F - 2.0F, bodyTz + Mth.sin(torso) * 2.0F + armTzL, w);
            }
            move(model.rightLeg, 0.0F, rLegTy, rLegTz, w);
            move(model.leftLeg, 0.0F, lLegTy, lLegTz, w);
        }
        MOVED.add(model);

        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
    }

    /** Moves a part's pivot toward its resting place plus an offset, by weight w. */
    private static void move(ModelPart part, float dx, float dy, float dz, float w) {
        PartPose ip = part.getInitialPose();
        part.x = Mth.lerp(w, part.x, ip.x + dx);
        part.y = Mth.lerp(w, part.y, ip.y + dy);
        part.z = Mth.lerp(w, part.z, ip.z + dz);
    }

    private FlightPose() {}
}

package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralRegistry;
import dev.asterion.astral.Telekinesis;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.neoforge.client.event.RenderPlayerEvent;

/**
 * Telekinetic flight, superhero style: you fly where you look, with momentum, and sprint to boost (past the sound
 * barrier, see {@link SonicFx}). The body hangs
 * upright with a slow bob while hovering, leans into the direction of travel as it picks up speed (fully level, one
 * fist forward, when boosting), climbs head first, dives head down, and banks into strafes and turns.
 * A projecting spirit is steered the same way; its poses are {@link FlightAnimator}'s.
 */
public final class TkFlight {
    /** Blocks per tick: cruising, and with sprint held. */
    /** Whether you are boosting right now. */
    static boolean boosting;
    static final double CRUISE = 0.6, BOOST = 3.6;
    /** The idle hover bob: radians per tick (about 4.5 s a cycle) and height in blocks. The camera rides it too. */
    private static final float BOB_RATE = 0.07F, BOB_HEIGHT = 0.08F;
    /** Switching flight on while standing lifts you this many blocks off the ground. */
    static final double LIFT = 1.0;

    private static final class Motion {
        final FlightMotion body = new FlightMotion();
        /** How far the flight pose shows, and how fast the view itself turns: the camera banks by that, not by the body. */
        final FlightMotion.Ease amount = new FlightMotion.Ease(), look = new FlightMotion.Ease();
        /** 0..1: how far the boost pose has given way to the ordinary flight pose, once gliding down. */
        float calm, calmO;
    }

    private static final Map<UUID, Motion> MOTION = new HashMap<>();
    private static final Set<Player> PUSHED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static Vec3 vel = Vec3.ZERO;
    /** Whether flight's light, streaks and shock waves show at all, on you and on others. Unset until chosen. */
    public static final net.minecraft.client.KeyMapping KEY_EFFECTS = ClientPowers.key("flight_effects", dev.asterion.astral.fabric.neoforge.client.settings.KeyModifier.NONE, org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN);
    private static boolean controlling;
    /** Ticks spent braking against the way you were going: the brakes come on gently, so the view is not yanked back. */
    private static int brakeTicks;
    /** Whether the one being steered is your spirit, and how fast it flies next to a telekinetic flyer (the flySpeed setting). */
    private static boolean spiritSteer;
    private static double pace = 1.0;
    private static final int BRAKE_EASE = 12;
    /** Gliding down, in blocks a tick: the sideways drift, the descent, the descent while sneaking, and the touchdown. */
    private static final double GLIDE_DRIFT = 0.42, GLIDE_SINK = 0.22, GLIDE_DIVE = 0.75, GLIDE_TOUCH = 0.1;
    private static float savedSpeed = 0.05F;
    /** Ticks left to see flight switch on after the key, ticks left in the takeoff, and the height it rises to. */
    private static int liftWait, liftTicks;
    private static double liftTo;

    /** The flight key was pressed with flight off: once the server switches it on, rise off the ground. */
    static void requestLift() {
        liftWait = 40;
    }

    /** Coming down after flight was let go: until the ground, the flight pose and a gentle descent stay. */
    static boolean isGliding(Player p) {
        return (ClientTelekinesis.flags(p.getUUID()) & Telekinesis.F_GLIDE) != 0 && !p.onGround() && !p.isPassenger() && !p.isFallFlying()
                && !p.isInWater() && !p.isInLava() && !p.onClimbable() && !AstralRegistry.isAstral(p);
    }

    /** Whether this player is flying telekinetically right now, or gliding down from it (as far as this client can tell). */
    public static boolean isFlying(Player p) {
        if (isGliding(p)) return true;
        if ((ClientTelekinesis.flags(p.getUUID()) & Telekinesis.F_FLIGHT) == 0 || AstralRegistry.isAstral(p)) return false;
        if (p == Minecraft.getInstance().player) return p.getAbilities().flying;
        return !p.onGround() && !p.isPassenger();
    }

    /** Flying in a way other mods cannot tell: sinking after flight, and all of it on someone else. */
    static boolean poseAsFlying(Player p) {
        return p == Minecraft.getInstance().player ? isGliding(p) : isFlying(p);
    }

    /**
     * The view's widening while you fly telekinetically, or NaN when not steering: it follows how fast you really go
     * (wider as a boost builds, narrowing as you slow), not the sprint key, which drops the instant you fly backward
     * and would snap the view back in.
     */
    public static float fovModifier(Player p) {
        Minecraft mc = Minecraft.getInstance();
        if (!controlling || p != mc.player) return Float.NaN;
        float b = (float) Mth.clamp((vel.length() / pace - CRUISE) / (BOOST - CRUISE), 0.0, 1.0);
        float f = 1.1F * (1.0F + 0.15F * b * (2.0F - b));
        return Mth.lerp((float) (double) mc.options.fovEffectScale().get(), 1.0F, f);
    }

    /** Whether the flight pose is showing, including while it eases in and out. */
    public static boolean animating(Player p) {
        Motion m = MOTION.get(p.getUUID());
        return m != null && m.amount.x > 0.01F && AstralConfig.FLIGHT_ANIMATIONS.get();
    }

    // ------------------------------------------------------------------ steering (local player)

    /** Where the flier was a tick ago, to notice being carried off. */
    private static Vec3 lastAt;

    /** Before the player moves: steer by the look with momentum, instead of vanilla's creative flight. */
    static void preTick(Minecraft mc, LocalPlayer pl) {
        Abilities a = pl.getAbilities();
        ClientAstral.Info spirit = ClientAstral.localInfo();
        // a spirit always flies, except in the pocket realm, where the keys move the eye instead
        boolean mode = spirit != null ? !ClientPocket.inside() : (ClientTelekinesis.localFlags() & Telekinesis.F_FLIGHT) != 0;
        if (liftWait > 0) {
            liftWait--;
            if (mode) {
                liftWait = 0;
                if (pl.onGround() && !pl.isPassenger() && !pl.isFallFlying()) {
                    // flight just switched on while standing: take off and settle a block up
                    liftTo = pl.getY() + LIFT;
                    liftTicks = 25;
                    if (!a.flying) {
                        a.flying = true;
                        pl.onUpdateAbilities();
                    }
                }
            }
        }
        if (mode && !a.flying && mc.screen == null && Steering.jump(pl, mc.options) && !pl.onGround() && !pl.isPassenger()) {
            // flight is on but you landed: jumping lifts you again
            a.flying = true;
            pl.onUpdateAbilities();
        }
        boolean control = mode && a.flying && !pl.isPassenger() && !pl.isFallFlying();
        if (!control && !a.flying && isGliding(pl)) {
            glide(mc, pl, a);
            return;
        }
        if (!control) {
            boosting = false;
            liftTicks = 0;
            if (controlling) {
                controlling = false;
                if (a.getFlyingSpeed() == 0.0F) a.setFlyingSpeed(savedSpeed);
            }
            return;
        }
        if (!controlling || spiritSteer != (spirit != null)) {
            // leaving or re-entering the body starts afresh: neither carries the other's momentum
            controlling = true;
            brakeTicks = 0;
            vel = pl.getDeltaMovement();
            spiritSteer = spirit != null;
            if (spiritSteer) vel = vel.multiply(1.0, 0.4, 1.0); // this flight glides further than vanilla's: keep the rise out of the body small
        }
        // carried off in an instant (a rift gate, a swap): fly on the way you came out, not the way you went in
        Vec3 here = pl.position();
        if (lastAt != null && here.distanceTo(lastAt) > vel.length() + 2.0) vel = pl.getDeltaMovement();
        lastAt = here;
        if (a.getFlyingSpeed() != 0.0F) {
            savedSpeed = a.getFlyingSpeed();
            a.setFlyingSpeed(0.0F); // vanilla flight adds nothing; the steering below moves the player
        }
        boolean in = PowerWheelScreen.moving(mc);
        Options o = mc.options;
        float fwd = in ? Steering.forward(pl, o) : 0;
        float strafe = in ? Steering.strafe(pl, o) : 0;
        float up = in ? Steering.rise(pl, o) : 0;
        boolean boost = boosting = in && Steering.ahead(fwd, strafe) && (o.keySprint.isDown() || pl.isSprinting());
        float yaw = pl.getYRot() * Mth.DEG_TO_RAD;
        Vec3 left = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
        Vec3 want = pl.getLookAngle().scale(fwd).add(left.scale(strafe)).add(0, up, 0);
        double len = want.length();
        if (len > 1.0) want = want.scale(1.0 / len);
        pace = spirit != null ? AstralConfig.FLY_SPEED.get() / AstralConfig.FLY_SPEED.getDefault() : 1.0;
        want = want.scale((boost ? BOOST : CRUISE) * pace);
        brakeTicks = want.dot(vel) < 0.0 ? brakeTicks + 1 : 0;
        vel = follow(steer(vel, want, len < 0.01, boost, brakeTicks), vel, want, len < 0.01 || brakeTicks > 0);
        if (liftTicks > 0) {
            // takeoff: rise fast, then ease into a hover at the lift height (jump or sneak takes over)
            liftTicks--;
            double rest = liftTo - pl.getY();
            if (up != 0) liftTicks = 0;
            else if (rest < 0.02) {
                vel = new Vec3(vel.x, Math.max(0.0, rest), vel.z);
                liftTicks = 0;
            } else vel = new Vec3(vel.x, Math.min(rest, Math.max(0.03, rest * 0.3)), vel.z);
        }
        if (spirit != null && spirit.range > 0) vel = easeToCord(pl.position().subtract(spirit.body), vel, spirit.range);
        if (vel.lengthSqr() < 1.0E-5) vel = Vec3.ZERO;
        pl.setDeltaMovement(vel);
    }

    /**
     * Where you fly follows where you look within a few ticks, while the speed keeps its slow build-up and is not lost in
     * a turn. Not when you turn back against the way you fly: then you brake.
     */
    private static Vec3 follow(Vec3 next, Vec3 now, Vec3 want, boolean not) {
        double fast = now.length(), aim = want.length();
        if (not || fast < 0.05 || aim < 0.01) return next;
        Vec3 way = now.scale(1.0 / fast), to = want.scale(1.0 / aim);
        Vec3 turned = way.lerp(to, Mth.lerp(Mth.clamp(way.dot(to) / 0.4, 0.0, 1.0), 0.3, 0.5));
        double most = Math.max(next.length(), Math.min(fast, aim));
        return turned.normalize().scale(most);
    }

    /** One tick of flight momentum: building up, letting go, and braking gently when turned against the way you fly. */
    static Vec3 steer(Vec3 vel, Vec3 want, boolean idle, boolean boost, int braking) {
        double rate = idle ? 0.16 : boost ? 0.07 : 0.12;
        if (braking > 0) {
            float k = Math.min(1.0F, braking / (float) BRAKE_EASE);
            rate *= k * k * (3.0F - 2.0F * k);
        }
        return vel.lerp(want, rate);
    }

    /**
     * The way down after flight: what speed there was bleeds off into a slow, steerable descent (sneak to sink faster),
     * slower still over the last few blocks so you touch down softly.
     */
    private static void glide(Minecraft mc, LocalPlayer pl, Abilities a) {
        liftTicks = 0;
        if (a.getFlyingSpeed() == 0.0F) a.setFlyingSpeed(savedSpeed);
        if (!controlling) {
            controlling = true;
            brakeTicks = 0;
            pace = 1.0;
            vel = pl.getDeltaMovement();
        }
        spiritSteer = false;
        boolean in = PowerWheelScreen.moving(mc);
        Options o = mc.options;
        float fwd = in ? Steering.forward(pl, o) : 0;
        float strafe = in ? Steering.strafe(pl, o) : 0;
        float yaw = pl.getYRot() * Mth.DEG_TO_RAD;
        Vec3 want = new Vec3(-Mth.sin(yaw) * fwd + Mth.cos(yaw) * strafe, 0, Mth.cos(yaw) * fwd + Mth.sin(yaw) * strafe);
        double len = want.length();
        if (len > 1.0) want = want.scale(1.0 / len);
        want = want.scale(GLIDE_DRIFT);
        double sink = in && Steering.sneak(pl, o) ? GLIDE_DIVE : GLIDE_SINK;
        Vec3 feet = pl.position();
        double above = pl.level().clip(new ClipContext(feet, feet.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, pl)).getLocation().distanceTo(feet);
        sink = Math.min(sink, GLIDE_TOUCH + above * above * 0.03);
        vel = new Vec3(Mth.lerp(0.09, vel.x, want.x), Mth.lerp(vel.y > -sink ? 0.1 : 0.2, vel.y, -sink), Mth.lerp(0.09, vel.z, want.z));
        pl.resetFallDistance();
        pl.setDeltaMovement(vel);
    }

    /**
     * A boost covers the cord's whole length in a second or two: near its end the way out slows to cruising, so the
     * cord only snaps if you keep pushing. Flying back or around is untouched.
     */
    private static Vec3 easeToCord(Vec3 out, Vec3 v, double range) {
        double dist = out.length();
        if (dist < 1.0) return v;
        Vec3 n = out.scale(1.0 / dist);
        double away = v.dot(n), most = Math.max(CRUISE * pace, (range - dist) * 0.15);
        return away > most ? v.subtract(n.scale(away - most)) : v;
    }

    /** After the player moved: a wall stops the momentum along the axis it blocks. */
    static void postTick(LocalPlayer pl) {
        if (!controlling) return;
        double mx = pl.getX() - pl.xo, my = pl.getY() - pl.yo, mz = pl.getZ() - pl.zo;
        if (mx * mx + my * my + mz * mz > BOOST * BOOST * 4 * pace * pace) return; // teleported
        vel = new Vec3(Math.abs(mx) < Math.abs(vel.x) ? mx : vel.x, Math.abs(my) < Math.abs(vel.y) ? my : vel.y, Math.abs(mz) < Math.abs(vel.z) ? mz : vel.z);
    }

    // ------------------------------------------------------------------ animation (every flyer in sight)

    static boolean effects() {
        return AstralConfig.FLIGHT_EFFECTS.get();
    }

    static void toggleEffects() {
        AstralConfig.FLIGHT_EFFECTS.set(!effects());
        AstralConfig.FLIGHT_EFFECTS.save();
        Minecraft.getInstance().gui.setOverlayMessage(net.minecraft.network.chat.Component.translatable("message.asterian_astral.flight.effects." + (effects() ? "on" : "off")).withStyle(st -> st.withColor(0xC9B6FF)), false);
    }

    /** Whether they show now, in a word. */
    static net.minecraft.network.chat.Component effectsName() {
        return net.minecraft.network.chat.Component.translatable("wheel.asterian_astral.flightfx." + (effects() ? "on" : "off"));
    }

    static void tick(Minecraft mc) {
        while (KEY_EFFECTS.consumeClick()) toggleEffects();
        if (mc.level == null) {
            MOTION.clear();
            return;
        }
        for (Player p : mc.level.players()) {
            boolean fly = isFlying(p);
            Motion m = MOTION.get(p.getUUID());
            if (m == null) {
                if (!fly) continue;
                m = new Motion();
                MOTION.put(p.getUUID(), m);
            }
            m.calmO = m.calm;
            m.calm = Mth.clamp(m.calm + (isGliding(p) ? 1.0F / 14.0F : fly ? -0.1F : 0.0F), 0.0F, 1.0F);
            m.amount.to(fly && !MeditationAnimator.meditating(p) ? 1.0F : 0.0F, 0.35F); // hovering in meditation, the seated pose takes over
            FlightPose.tick(p);
            // swinging a weapon, the body squares up to where you strike instead of where you drift
            m.body.tick(p, CombatCompat.attacking(p));
            m.look.to(Mth.wrapDegrees(p.getYRot() - p.yRotO), 0.35F);
            m.body.cape(p, tilt(m, 1.0F), boost(m, 1.0F));
            if (fly) starTrail(mc, p, m.body, tilt(m, 1.0F), bankAngle(m, 1.0F), boost(m, 1.0F));
        }
        MOTION.entrySet().removeIf(en -> (en.getValue().amount.x < 0.01F && en.getValue().amount.o < 0.01F) || mc.level.getPlayerByUUID(en.getKey()) == null);
    }

    /**
     * Starlight streams off a hard bank at speed: from the hand that reaches into the turn, and from the feet.
     * (Not in your own first-person view, where it would only be in the way.)
     */
    static void starTrail(Minecraft mc, Player p, FlightMotion b, float lean, float bank, float boost) {
        float k = boost * FlightMotion.smooth((Math.abs(bank) - 14.0F) / 26.0F);
        if (k < 0.08F || mc.isPaused() || p.isInvisible() || p == mc.player && mc.options.getCameraType().isFirstPerson()) return;
        Vec3 move = new Vec3(p.getX() - p.xo, p.getY() - p.yo, p.getZ() - p.zo);
        if (move.lengthSqr() > 64.0) return; // a teleport
        Vec3 hand = b.point(p, lean, bank, bank > 0.0F ? -0.85F : 0.85F, 0.25F, -0.1F), feet = b.point(p, lean, bank, 0.0F, -0.9F, -0.2F);
        // it leaves with most of the flyer's speed and falls back slowly: a ribbon, not dust lost far behind
        Vec3 v = move.scale(0.88);
        int n = 4;
        for (int i = 0; i < n; i++) {
            Vec3 back = move.scale(0.16 * (i + mc.level.random.nextFloat()) / n);
            GlitterFx.spawn(hand.x - back.x, hand.y - back.y, hand.z - back.z, v.x, v.y, v.z, 0.06F * k + 0.02F, 10 + mc.level.random.nextInt(8), 0.55F, 0.68F, 1.0F, 0.35F);
            if ((i & 1) == 0) GlitterFx.spawn(feet.x - back.x, feet.y - back.y, feet.z - back.z, v.x, v.y, v.z, 0.05F * k + 0.015F, 8 + mc.level.random.nextInt(8), 0.72F, 0.5F, 1.0F, 0.3F);
        }
    }

    /** The cape of a flyer, right after the game has moved it (see {@link FlightMotion#cape}). */
    static void hangCape(Player p) {
        Motion m = MOTION.get(p.getUUID());
        if (m != null && m.amount.x > 0.4F) m.body.hangCape(p);
    }

    static void reset() {
        MOTION.clear();
        PUSHED.clear();
        vel = Vec3.ZERO;
        controlling = false;
        liftWait = liftTicks = 0;
    }

    /** Degrees the body leans forward: a little while cruising, lining up with the flight path when boosting. */
    private static float tilt(Motion m, float pt) {
        float fwd = m.body.along(pt), vert = m.body.vert.at(pt);
        return FlightPose.lean(FlightMotion.soft(fwd / 0.4F), FlightMotion.soft(vert / 0.4F), boost(m, pt), level(fwd, vert));
    }

    /** How far into the boost (sprint) the flyer is: past cruising speed. */
    private static float boost(Motion m, float pt) {
        float calm = Mth.lerp(pt, m.calmO, m.calm);
        return FlightMotion.smooth((m.body.along(pt) - 0.8F) / 0.6F) * (1.0F - calm * calm * (3.0F - 2.0F * calm));
    }

    /** Degrees the body leans lining up with the flight path: 90 is level flight, less climbing, more diving. */
    private static float level(float fwd, float vert) {
        if (fwd <= 0.0F) return Mth.clamp(fwd / 0.4F, -1.0F, 0.0F) * 18.0F;
        float dir = Mth.clamp((float) Math.toDegrees(Math.atan2(fwd, vert)), 0.0F, 120.0F);
        float w = Mth.clamp(fwd / 0.25F, 0.0F, 1.0F);
        float k = Mth.lerp(Mth.clamp((fwd - 0.3F) / 0.4F, 0.0F, 1.0F), 0.85F, 1.0F);
        return dir * w * k;
    }

    private static float speed(Motion m, float pt) {
        float f = m.body.fwd.at(pt), s = m.body.side.at(pt), v = m.body.vert.at(pt);
        return FlightMotion.soft(Mth.sqrt(f * f + s * s + v * v) / 0.4F);
    }

    /** How far the hover bob lifts the body right now, in blocks: full while hanging still, gone once moving. */
    private static float bob(Player p, Motion m, float pt) {
        float amt = m.amount.at(pt);
        return Mth.sin((p.tickCount + pt) * BOB_RATE) * BOB_HEIGHT * (1.0F - speed(m, pt)) * amt;
    }

    /** The camera rises and sinks with your own hover bob (Camera Sway setting, scaled by Screen Effects). */
    public static float cameraBob(Entity e, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (e != mc.player || !(e instanceof Player p) || ClientAstral.isLocalAstral() || !animating(p) || !AstralConfig.CAMERA_SWAY.get()) return 0.0F;
        Motion m = MOTION.get(p.getUUID());
        return m == null ? 0.0F : bob(p, m, pt) * (float) (double) mc.options.screenEffectScale().get();
    }

    static void preRender(RenderPlayerEvent.Pre e) {
        // a nested re-render (teleport glow, ghost layers) is already inside the outer render's lean: pushing again here
        // would leave one push unmatched, since PUSHED only remembers the player once
        if (ClientAstral.renderingGhost) return;
        Player p = e.getEntity();
        if (PUSHED.contains(p) || CombatCompat.firstPersonPass()) return;
        if (AstralDoubleRenderer.isDouble(p)) {
            if (!AstralDoubleRenderer.isHovering(p)) return;
            float bob = Mth.sin((p.tickCount + e.getPartialTick()) * BOB_RATE) * BOB_HEIGHT;
            PoseStack ps = e.getPoseStack();
            ps.pushPose();
            PUSHED.add(p);
            ps.translate(0.0F, bob, 0.0F);
            return;
        }
        if (!animating(p)) return;
        Motion m = MOTION.get(p.getUUID());
        float pt = e.getPartialTick();
        float amt = m.amount.at(pt);
        float bank = bankAngle(m, pt);
        float heading = m.body.swing(p, pt);
        float yb = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        PUSHED.add(p);
        ps.translate(0.0F, 0.9F + bob(p, m, pt), 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(-yb));
        ps.mulPose(Axis.YP.rotationDegrees(heading * amt));
        ps.mulPose(Axis.ZP.rotationDegrees(bank * amt));
        ps.mulPose(Axis.XP.rotationDegrees(tilt(m, pt) * amt));
        ps.mulPose(Axis.YP.rotationDegrees(yb));
        ps.translate(0.0F, -0.9F, 0.0F);
    }

    private static float bankAngle(Motion m, float pt) {
        float b = boost(m, pt);
        float side = m.body.side.at(pt);
        float turn = m.body.turn.at(pt);
        // while boosting, heading aligns with travel so across shrinks; feed lateral carve directly
        return bank(m.body.across(pt) + b * side * 0.55F, 0.5F, Mth.lerp(b, 25.0F, 36.0F), turn, Math.max(0.14F, speed(m, pt)))
                + b * FlightMotion.soft(turn / 6.0F) * 20.0F;
    }

    static void postRender(RenderPlayerEvent.Post e) {
        if (ClientAstral.renderingGhost) return;
        if (PUSHED.remove(e.getEntity())) e.getPoseStack().popPose();
    }

    private static final float[] SWAY = new float[3];

    /** Camera offsets in degrees (yaw, pitch, roll): a touch of pan toward the drift, and a bank into strafes. */
    static float[] cameraSway(Player p, float pt) {
        Motion m = MOTION.get(p.getUUID());
        if (m == null) {
            SWAY[0] = SWAY[1] = SWAY[2] = 0.0F;
            return SWAY;
        }
        float amt = m.amount.at(pt);
        float side = FlightMotion.soft(m.body.side.at(pt) / 0.6F);
        float vert = FlightMotion.soft(m.body.vert.at(pt) / 0.5F);
        SWAY[0] = -side * 1.5F * amt;
        SWAY[1] = -vert * 2.0F * amt;
        SWAY[2] = (-side * 4.0F + cameraBank(m.look.at(pt), speed(m, pt))) * amt;
        return SWAY;
    }

    /**
     * Degrees a flyer rolls: into a sideways drift, and, like a bird or a plane, into a turn, by how fast it turns
     * (degrees a tick) and how fast it flies (0..1); hovering on the spot it only turns, it does not tip over.
     */
    static float bank(float side, float sideFull, float sideDegrees, float turn, float speed) {
        float b = -FlightMotion.soft(side / sideFull) * sideDegrees + FlightMotion.soft(turn / 7.0F) * 50.0F * speed;
        return Mth.clamp(b, -80.0F, 80.0F);
    }

    /** The view's share of a turn's bank, in degrees of roll. */
    static float cameraBank(float turn, float speed) {
        return Mth.clamp(turn / 7.0F, -1.0F, 1.0F) * 6.0F * speed;
    }

    /** Limb poses, applied after the vanilla player pose and blended in by how far into flight the player is. */
    public static void pose(PlayerModel<?> model, Player p, float age) {
        if (ClientAstral.renderingHand) return;
        Motion m = MOTION.get(p.getUUID());
        if (m == null) return;
        float pt = Mth.clamp(age - p.tickCount, 0.0F, 1.0F);
        float amt = m.amount.at(pt), along = m.body.along(pt), look = model.head.yRot;
        float lean = tilt(m, pt);
        float carve = FlightMotion.soft(bankAngle(m, pt) / 38.0F);
        FlightPose.apply(model, p, age, m.body.bodyYaw(pt), amt, FlightMotion.soft(along / 0.4F), -FlightMotion.soft(m.body.across(pt) / 0.4F),
                boost(m, pt), FlightMotion.soft(m.body.vert.at(pt) / 0.35F) * (1.0F - 0.6F * Mth.lerp(pt, m.calmO, m.calm)) * (1.0F - FlightMotion.smooth(Math.abs(along) / 0.6F)), lean, carve, FlightMotion.soft(m.body.turn.at(pt) / 9.0F));
        // swung round while still fairly upright the face turns back toward the view, but flat out it looks where it flies
        float upright = 1.0F - Mth.clamp(lean / 70.0F, 0.0F, 1.0F);
        model.head.yRot += (1.1F * FlightMotion.soft((look + m.body.swing(p, pt) * Mth.DEG_TO_RAD) / 1.1F) * upright - look) * amt;
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
    }

    /** For the test driver: which way the body points, how far it leans, banks, and boosts. Null when not flying. */
    static float[] probe(Player p, float pt) {
        Motion m = MOTION.get(p.getUUID());
        return m == null ? null : new float[] {m.body.bodyYaw(pt) - m.body.view.at(pt), tilt(m, pt), bankAngle(m, pt), boost(m, pt)};
    }

    private TkFlight() {}
}

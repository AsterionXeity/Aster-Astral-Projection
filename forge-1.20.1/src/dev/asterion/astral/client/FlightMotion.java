package dev.asterion.astral.client;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * How one flyer moves, as the flight poses see it. Everything here gathers way and comes to rest softly, so a change of
 * direction flows through the body instead of snapping. The body's bearing is worked out from where the flyer looks: the
 * game's own body turn, which jumps to one side the moment you strafe, is left out of it.
 */
final class FlightMotion {
    /** A value that follows its target like a weight on a damped spring: it starts and stops without a jerk, and never overshoots. */
    static final class Ease {
        float x, o;
        private float v;

        /** One tick on; w is how firmly it follows (it is mostly there after 4 / w ticks). */
        void to(float target, float w) {
            o = x;
            float d = x - target, e = (float) Math.exp(-w), t = v + w * d;
            x = target + (d + t) * e;
            v = (v - w * t) * e;
        }

        void set(float value) {
            x = o = value;
            v = 0.0F;
        }

        float at(float pt) {
            return Mth.lerp(pt, o, x);
        }
    }

    /** Speed along the view and to its left, and upward, in blocks a tick. */
    final Ease fwd = new Ease(), side = new Ease(), vert = new Ease();
    /** The view's direction as the body follows it, in degrees that never wrap, and how fast it turns. */
    final Ease view = new Ease(), turn = new Ease();
    /** Degrees the body is swung away from the view to point along the way it travels (+ toward its left). */
    final Ease heading = new Ease();
    /** Degrees the nose is turned ahead into a fast turn (+ to the right). */
    final Ease lead = new Ease();
    /** Where the cape's hem hangs behind the shoulders, in blocks: lifted off the back, to the right, and up. */
    private final Ease capeOut = new Ease(), capeSide = new Ease(), capeUp = new Ease();
    private boolean started;
    /** Degrees the way of flying still trails behind a turning view, from sheer momentum. */
    private float carry;

    /** Once a tick; square: turn to where the flyer looks, whatever way it drifts. */
    void tick(Player p, boolean square) {
        if (!started) {
            started = true;
            view.set(p.yHeadRot);
        }
        float to = view.x + Mth.wrapDegrees(p.yHeadRot - view.x);
        view.to(to, 0.55F);
        view.x = Mth.clamp(view.x, to - 50.0F, to + 50.0F);
        turn.to(view.x - view.o, 0.45F);
        double dx = p.getX() - p.xo, dy = p.getY() - p.yo, dz = p.getZ() - p.zo;
        float a = view.x * Mth.DEG_TO_RAD, sin = Mth.sin(a), cos = Mth.cos(a);
        // looking along (-sin, cos), with (cos, sin) to the left
        float ahead = (float) (dz * cos - dx * sin), left = (float) (dx * cos + dz * sin);
        // turning at speed, momentum carries the flyer wide of the turn. That is no strafe: left in, it would swing the
        // nose out of the turn and cancel the bank into it
        carry = Mth.clamp(carry + (view.x - view.o) - carry / Mth.lerp(smooth((ahead - 0.8F) / 0.6F), 8.0F, 14.0F), -80.0F, 80.0F);
        float real = (float) Math.toDegrees(Math.atan2(left, Math.max(ahead, 0.0F)));
        float off = (carry > 0.0F ? Mth.clamp(real, 0.0F, carry) : Mth.clamp(real, carry, 0.0F)) * Mth.DEG_TO_RAD;
        fwd.to(ahead * Mth.cos(off) + left * Mth.sin(off), 0.38F);
        side.to(left * Mth.cos(off) - ahead * Mth.sin(off), 0.38F);
        vert.to((float) dy, 0.38F);
        heading.to(square ? 0.0F : bearing(fwd.x, side.x), square ? 0.5F : 0.3F);
        float h = Mth.sqrt(fwd.x * fwd.x + side.x * side.x);
        lead.to(soft(turn.x / 7.0F) * 14.0F * smooth((h - 0.8F) / 0.6F), 0.3F);
    }

    /**
     * The cape streams the way the air passes the body: a body lying level has the wind along its back, so the cape
     * lies along it too. The game only knows upright bodies, and would stand the cape up like a sail.
     */
    void cape(Player p, float lean, float boost) {
        float open = Mth.cos(Mth.clamp(lean, 0.0F, 90.0F) * Mth.DEG_TO_RAD);
        float flutter = Mth.sin(p.tickCount * 0.55F) * 0.045F * boost;
        capeOut.to(Mth.clamp(along(1.0F) * 0.85F * open, 0.0F, 0.6F) + 0.08F * boost + flutter, 0.4F);
        capeSide.to(Mth.clamp(across(1.0F) * 0.45F - soft(turn.x / 7.0F) * 0.22F, -0.4F, 0.4F), 0.35F);
        capeUp.to(Mth.clamp(-vert.x * 3.0F * open, -0.5F, 2.0F), 0.35F);
    }

    /** Hangs the cape there; to be called right after the game has moved it. */
    void hangCape(Player p) {
        if (!started) return;
        float a = p.yBodyRotO * Mth.DEG_TO_RAD, b = p.yBodyRot * Mth.DEG_TO_RAD;
        p.xCloakO = p.xo + capeOut.o * Mth.sin(a) - capeSide.o * Mth.cos(a);
        p.zCloakO = p.zo - capeOut.o * Mth.cos(a) - capeSide.o * Mth.sin(a);
        p.yCloakO = p.yo + capeUp.o;
        p.xCloak = p.getX() + capeOut.x * Mth.sin(b) - capeSide.x * Mth.cos(b);
        p.zCloak = p.getZ() - capeOut.x * Mth.cos(b) - capeSide.x * Mth.sin(b);
        p.yCloak = p.getY() + capeUp.x;
    }

    /** Where a point of the flying body is in the world, given from its middle: to its left, toward its head, and out of its chest. */
    net.minecraft.world.phys.Vec3 point(Player p, float lean, float bank, float left, float up, float out) {
        org.joml.Vector3f v = new org.joml.Vector3f(left, up, out);
        v.rotateX(lean * Mth.DEG_TO_RAD).rotateZ(bank * Mth.DEG_TO_RAD).rotateY(-bodyYaw(1.0F) * Mth.DEG_TO_RAD);
        return p.position().add(v.x, v.y + 0.9, v.z);
    }

    /**
     * The body points where it goes. Cruising sideways it turns a little into the drift and leans the rest; boosting it
     * swings right round and flies head first. Moving backward it does not turn round; it leans back.
     */
    private static float bearing(float fwd, float side) {
        float h = Mth.sqrt(fwd * fwd + side * side);
        if (h < 1.0E-3F) return 0.0F;
        float w = smooth(h / 0.35F) * Mth.lerp(smooth((h - 0.8F) / 0.6F), 0.35F, 1.0F);
        if (fwd < 0.0F) w *= Math.abs(side) / (Math.abs(side) - fwd); // mostly backward: hardly turns
        return (float) Math.toDegrees(Math.atan2(side, Math.max(fwd, 0.0F))) * w;
    }

    /** Which way the body points, in degrees. */
    float bodyYaw(float pt) {
        return view.at(pt) - heading.at(pt) + lead.at(pt);
    }

    /** Degrees (+ to the left) from the way the game has turned the body to the way it should point. */
    float swing(Player p, float pt) {
        return Mth.wrapDegrees(Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot) - bodyYaw(pt));
    }

    /** Speed along the way the body points, and across it (to its left). */
    float along(float pt) {
        float hd = heading.at(pt) * Mth.DEG_TO_RAD;
        return fwd.at(pt) * Mth.cos(hd) + side.at(pt) * Mth.sin(hd);
    }

    float across(float pt) {
        float hd = heading.at(pt) * Mth.DEG_TO_RAD;
        return side.at(pt) * Mth.cos(hd) - fwd.at(pt) * Mth.sin(hd);
    }

    /** 0..1 with a soft start and end. */
    static float smooth(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    /** Like clamping to -1..1, but it eases into the limit instead of stopping dead at it. */
    static float soft(float x) {
        float a = Math.abs(x);
        return x / (float) Math.cbrt(1.0F + a * a * a);
    }
}

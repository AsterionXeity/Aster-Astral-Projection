package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralRegistry;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Procedural flight animation for spirits: an upright, drifting hover when still; cruising, the body tips a little
 * forward, and boosting (sprinting) it lines up with the way it flies, lying level. The limbs are {@link FlightPose}. Banks into sideways motion,
 * draws the arms down when rising and lifts them when sinking.
 */
public final class FlightAnimator {
    private static final class Motion {
        final FlightMotion body = new FlightMotion();
        /** How far into the boost, and how fast the view itself turns, for the camera. */
        final FlightMotion.Ease boost = new FlightMotion.Ease(), look = new FlightMotion.Ease();
    }

    private static final Map<UUID, Motion> MOTION = new HashMap<>();

    static void tick(Minecraft mc) {
        if (mc.level == null) {
            MOTION.clear();
            return;
        }
        for (Player p : mc.level.players()) {
            if (!AstralRegistry.isAstral(p)) continue;
            Motion m = MOTION.computeIfAbsent(p.getUUID(), k -> new Motion());
            FlightPose.tick(p);
            m.body.tick(p, CombatCompat.attacking(p));
            m.look.to(Mth.wrapDegrees(p.getYRot() - p.yRotO), 0.35F);
            // sprinting in flight is the boost: the body lies level only then, and until its speed is spent
            m.boost.to((p.isSprinting() && m.body.fwd.x > 0.1F) || m.body.fwd.x > 1.0F ? 1.0F : 0.0F, 0.3F);
            float tip = lean(m.body.along(1.0F), m.body.vert.x, m.boost.x);
            m.body.cape(p, tip, m.boost.x);
            if (ClientAstral.canSee(ClientAstral.info(p.getUUID()), p == mc.player)) TkFlight.starTrail(mc, p, m.body, tip, bank(m, 1.0F), m.boost.x);
        }
        MOTION.keySet().removeIf(id -> !AstralRegistry.CLIENT.containsKey(id));
    }

    /** Degrees a spirit rolls into its drift and its turns. */
    private static float bank(Motion m, float pt) {
        float f = m.body.fwd.at(pt), s = m.body.side.at(pt), turn = m.body.turn.at(pt), b = m.boost.at(pt);
        float moving = FlightMotion.soft(Mth.sqrt(f * f + s * s) / 0.45F);
        return TkFlight.bank(m.body.across(pt) + b * s * 0.55F, 0.6F, Mth.lerp(b, 24.0F, 36.0F), turn, Math.max(0.14F, moving)) + b * FlightMotion.soft(turn / 6.0F) * 20.0F;
    }

    /** The cape of a spirit, right after the game has moved it. */
    static void hangCape(Player p) {
        Motion m = MOTION.get(p.getUUID());
        if (m != null) m.body.hangCape(p);
    }

    static void forget(UUID id) {
        MOTION.remove(id);
    }

    static void clear() {
        MOTION.clear();
    }

    /**
     * Degrees the body leans forward: it lines up with the way it flies, so at speed it lies level (90), less while
     * climbing, more while diving; a slow drift backward tips it back a little.
     */
    private static float lean(float fwd, float vert, float boost) {
        return FlightPose.lean(FlightMotion.soft(fwd / 0.4F), FlightMotion.soft(vert / 0.4F), boost, level(fwd, vert));
    }

    private static float level(float fwd, float vert) {
        if (fwd <= 0.0F) return Mth.clamp(fwd / 0.4F, -1.0F, 0.0F) * 18.0F;
        float dir = Mth.clamp((float) Math.toDegrees(Math.atan2(fwd, vert)), 0.0F, 120.0F);
        float w = Mth.clamp(fwd / 0.25F, 0.0F, 1.0F);
        float k = Mth.lerp(Mth.clamp((fwd - 0.3F) / 0.4F, 0.0F, 1.0F), 0.85F, 1.0F);
        return dir * w * k;
    }

    /** Tilts the whole spirit about its middle; called around the ghost render. */
    static void applyBodyTilt(PoseStack ps, Player p, float pt) {
        if (!AstralConfig.FLIGHT_ANIMATIONS.get()) return;
        Motion m = MOTION.get(p.getUUID());
        float fwd = m == null ? 0 : m.body.along(pt), side = m == null ? 0 : m.body.across(pt);
        float vert = m == null ? 0 : m.body.vert.at(pt), boost = m == null ? 0 : m.boost.at(pt);
        float moving = FlightMotion.soft(Mth.sqrt(fwd * fwd + side * side) / 0.45F);
        float time = p.tickCount + pt;
        float bob = Mth.sin(time * 0.07F) * 0.06F * (1.0F - moving);
        float bank = m == null ? 0 : bank(m, pt);
        float yb = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
        ps.translate(0.0F, 0.9F + bob, 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(-yb));
        if (m != null) ps.mulPose(Axis.YP.rotationDegrees(m.body.swing(p, pt)));
        ps.mulPose(Axis.ZP.rotationDegrees(bank));
        ps.mulPose(Axis.XP.rotationDegrees(lean(fwd, vert, boost)));
        ps.mulPose(Axis.YP.rotationDegrees(yb));
        ps.translate(0.0F, -0.9F, 0.0F);
    }

    private static final float[] SWAY = new float[3];

    /**
     * Camera offsets in degrees (yaw, pitch, roll) for a flying spirit: the view pans a touch toward sideways and
     * vertical motion and banks into strafes. Reuses one array.
     */
    static float[] cameraSway(Player p, float pt) {
        Motion m = MOTION.get(p.getUUID());
        if (m == null) {
            SWAY[0] = SWAY[1] = SWAY[2] = 0.0F;
            return SWAY;
        }
        float side = FlightMotion.soft(m.body.side.at(pt) / 0.7F); // + is toward the left
        float vert = FlightMotion.soft(m.body.vert.at(pt) / 0.4F);  // + is rising
        SWAY[0] = -side * 2.0F; // yaw grows to the right, so pan left when drifting left
        SWAY[1] = -vert * 2.5F; // look up a little when rising, down when sinking
        float f = m.body.fwd.at(pt), s = m.body.side.at(pt), moving = FlightMotion.soft(Mth.sqrt(f * f + s * s) / 0.45F);
        SWAY[2] = -side * 3.5F + TkFlight.cameraBank(m.look.at(pt), moving); // bank into strafes and turns
        return SWAY;
    }

    /** Limb poses, applied after the vanilla player pose (see {@link FlightPose}). */
    public static void pose(PlayerModel<?> model, Player p, float age) {
        if (ClientAstral.renderingHand || !AstralConfig.FLIGHT_ANIMATIONS.get()) return;
        Motion m = MOTION.get(p.getUUID());
        float pt = Mth.clamp(age - p.tickCount, 0.0F, 1.0F);
        float fwd = m == null ? 0 : m.body.along(pt), side = m == null ? 0 : m.body.across(pt);
        float vert = m == null ? 0 : m.body.vert.at(pt), boost = m == null ? 0 : m.boost.at(pt);
        float turn = m == null ? 0 : m.body.turn.at(pt);
        float carve = m == null ? 0 : FlightMotion.soft(bank(m, pt) / 38.0F);
        // a spirit faces the way its body does, not the way the camera looks round it
        model.head.xRot = 0.0F;
        model.head.yRot = 0.0F;
        FlightPose.apply(model, p, age, m == null ? Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot) : m.body.bodyYaw(pt), 1.0F,
                FlightMotion.soft(fwd / 0.4F), -FlightMotion.soft(side / 0.4F), boost, FlightMotion.soft(vert / 0.35F) * (1.0F - FlightMotion.smooth(Math.abs(fwd) / 0.6F)), lean(fwd, vert, boost), carve, FlightMotion.soft(turn / 9.0F));
    }

    private FlightAnimator() {}
}

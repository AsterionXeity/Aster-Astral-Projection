package dev.asterion.astral.client;

import dev.asterion.astral.AstralRegistry;
import dev.asterion.astral.Telekinesis;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Eases player models into the cross-legged meditation pose while they gather themselves to project or sit in
 * meditation to gather focus, and back out to standing after their spirit returns or they get up. Model only: the camera is never touched.
 */
public final class MeditationAnimator {
    private static final float FALL = 1.0F / 16.0F;
    private static final float REMOTE_RISE = 1.0F / 30.0F;
    private static final float SIT = 1.0F / 20.0F;

    private static final class State {
        float w, wO;
        boolean remoteOn;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    /** Another player started or stopped meditating (relayed by the server). */
    static void setRemote(UUID id, boolean on) {
        STATES.computeIfAbsent(id, k -> new State()).remoteOn = on;
    }

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            STATES.clear();
            return;
        }
        UUID me = mc.player.getUUID();
        Set<UUID> present = new HashSet<>();
        for (Player p : mc.level.players()) {
            UUID id = p.getUUID();
            present.add(id);
            boolean astral = AstralRegistry.isAstral(p);
            boolean local = id.equals(me);
            boolean sitting = (ClientTelekinesis.flags(id) & Telekinesis.F_MEDITATE) != 0;
            State s = STATES.get(id);
            if (s == null) {
                if (!astral && !sitting && !(local && ClientAstral.isCharging())) continue;
                s = new State();
                STATES.put(id, s);
            }
            s.wO = s.w;
            if (astral) {
                // while the spirit is out, keep the model seated so it unfolds from the body's pose on return
                s.w = s.wO = 1.0F;
                s.remoteOn = false;
                continue;
            }
            boolean charging = local ? ClientAstral.isCharging() : s.remoteOn;
            boolean on = charging || sitting;
            if (on) s.w = Math.min(1.0F, s.w + (charging && local ? 1.0F / ClientAstral.chargeTicks() : sitting ? SIT : REMOTE_RISE));
            else s.w = Math.max(0.0F, s.w - FALL);
            if (!on && s.w <= 0.0F && s.wO <= 0.0F) STATES.remove(id);
        }
        STATES.keySet().retainAll(present);
    }

    static void clear() {
        STATES.clear();
    }

    /** True while the player is anywhere in the seated pose, settling in or getting up. */
    public static boolean active(Player p) {
        State s = STATES.get(p.getUUID());
        return s != null && (s.w > 0.0F || s.wO > 0.0F);
    }

    /** Gathering focus, or gathering themselves to leave the body (not while the spirit is out, nor while getting up again). */
    static boolean meditating(Player p) {
        if (AstralRegistry.isAstral(p)) return false;
        if ((ClientTelekinesis.flags(p.getUUID()) & Telekinesis.F_MEDITATE) != 0) return true;
        if (p == Minecraft.getInstance().player) return ClientAstral.isCharging();
        State s = STATES.get(p.getUUID());
        return s != null && s.remoteOn;
    }

    static float weight(Player p, float pt) {
        State s = STATES.get(p.getUUID());
        if (s == null) return 0.0F;
        float w = Mth.clamp(Mth.lerp(pt, s.wO, s.w), 0.0F, 1.0F);
        return w * w * (3.0F - 2.0F * w);
    }

    /**
     * Your own view while seated: it rises and sinks with the floating figure's slow breathing, so meditating feels like
     * it from first person too.
     */
    public static double cameraOffset(net.minecraft.world.entity.Entity e, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (e != mc.player || !(e instanceof Player p) || AstralRegistry.isAstral(p)) return 0.0;
        float w = weight(p, pt);
        if (w <= 0.001F) return 0.0;
        // the seated head sits this far above the hips (0.87 blocks), the hips at the hover height
        double eye = MeditatingModel.hover(p.tickCount + pt) + 0.87;
        return w * (eye - p.getEyeHeight());
    }

    /** Arms folded in meditation: the first-person hand is put away. */
    public static boolean handsFolded(float pt) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && !AstralRegistry.isAstral(mc.player) && weight(mc.player, pt) > 0.5F;
    }

    /** Called after the vanilla pose for players that are not projecting. */
    public static void pose(PlayerModel<?> model, Player p, float age) {
        float w = weight(p, Mth.frac(age));
        if (w > 0.001F) MeditatingModel.applyPose(model, age, w, true);
    }

    private MeditationAnimator() {}
}

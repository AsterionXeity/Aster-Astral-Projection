package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.asterion.astral.BlackHoleEntity;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.neoforge.client.event.RenderHandEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A black hole while it is charged: both of its caster's hands held out before them with the hole between, in their own
 * eyes and in everybody else's, and the push that sends it off.
 */
public final class HoleHands {
    private static final class Hold {
        /** 0..1: how far the hands are up, and how hard they have just pushed; each now and a tick ago. */
        float up, upO, push, pushO, charge, chargeO;
        /** Ticks the hands stay out after the push. */
        int after;
        boolean held;
    }

    private static final Map<UUID, Hold> HOLDS = new HashMap<>();

    private HoleHands() {}

    static void reset() {
        HOLDS.clear();
    }

    static void tick(Minecraft mc, List<BlackHoleEntity> holes) {
        for (Hold h : HOLDS.values()) h.held = false;
        for (BlackHoleEntity e : holes) {
            if (e.phase() == BlackHoleEntity.OPEN || !(mc.level.getEntity(e.holder()) instanceof Player p)) continue;
            Hold h = e.phase() == BlackHoleEntity.HELD ? HOLDS.computeIfAbsent(p.getUUID(), k -> new Hold()) : HOLDS.get(p.getUUID());
            if (h == null) continue;
            if (e.phase() == BlackHoleEntity.HELD) {
                h.held = true;
                h.after = -1;
                h.charge = e.chargeNow;
            } else if (h.after < 0) h.after = 9; // it has just left them
        }
        HOLDS.values().removeIf(h -> {
            h.upO = h.up;
            h.pushO = h.push;
            h.chargeO = h.held ? h.chargeO + (h.charge - h.chargeO) * 0.9F : h.charge;
            boolean out = h.held || h.after > 0;
            if (h.after > 0) h.after--;
            h.up = Mth.clamp(h.up + (out ? 0.2F : -0.16F), 0.0F, 1.0F);
            h.push = Mth.clamp(h.push + (!h.held && h.after > 3 ? 0.5F : -0.14F), 0.0F, 1.0F);
            return !out && h.up <= 0.0F && h.upO <= 0.0F;
        });
    }

    private static float ease(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    /** True while this player's hands are taken. */
    public static boolean posing(Player p) {
        return !HOLDS.isEmpty() && HOLDS.containsKey(p.getUUID());
    }

    // ------------------------------------------------------------------ where it is

    /** The way a player looks, and up and left of that. */
    private static Vec3[] frame(Minecraft mc, Entity o, float pt) {
        if (own(mc, o)) {
            Camera cam = mc.gameRenderer.getMainCamera();
            return new Vec3[] {new Vec3(cam.getLookVector()), new Vec3(cam.getUpVector()), new Vec3(cam.getLeftVector())};
        }
        float x = o.getViewXRot(pt), y = o.getViewYRot(pt);
        Vec3 f = Vec3.directionFromRotation(x, y), u = Vec3.directionFromRotation(x - 90.0F, y);
        return new Vec3[] {f, u, u.cross(f)};
    }

    private static boolean own(Minecraft mc, Entity o) {
        return o == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    /** Between the hands: in your own eyes it keeps its place on the screen however wide you see. */
    private static Vec3 between(Minecraft mc, BlackHoleEntity h, Entity o, float pt) {
        float c = Mth.lerp(pt, h.chargeO, h.chargeNow);
        Vec3[] f = frame(mc, o, pt);
        if (own(mc, o)) {
            double far = (1.25 + 0.42 * c) * 0.7 / Lumen.wide();
            return mc.gameRenderer.getMainCamera().getPosition().add(f[0].scale(far)).add(f[1].scale(-(0.40 + 0.24 * c)));
        }
        return o.getPosition(pt).add(0, o.getEyeHeight() * 0.80, 0).add(f[0].scale(0.78 + 0.42 * c));
    }

    /** Where a hole is drawn: in the hands that hold it, a moment later on its way from them, and then where it is. */
    static Vec3 place(BlackHoleEntity h, float pt) {
        Vec3 at = h.getPosition(pt);
        if (h.phase() == BlackHoleEntity.OPEN) return at;
        Minecraft mc = Minecraft.getInstance();
        if (h.phase() == BlackHoleEntity.HELD) {
            Entity o = mc.level == null ? null : mc.level.getEntity(h.holder());
            if (o == null) return at;
            Vec3 in = between(mc, h, o, pt);
            h.fromHand = in.subtract(at);
            return in;
        }
        float k = Mth.clamp(1.0F - (h.sinceThrown + pt) / 6.0F, 0.0F, 1.0F);
        return at.add(h.fromHand.scale(k * k));
    }

    /** One of its caster's palms. */
    static Vec3 palm(BlackHoleEntity h, Vec3 at, int side, float pt) {
        Minecraft mc = Minecraft.getInstance();
        Entity o = mc.level == null ? null : mc.level.getEntity(h.holder());
        if (o == null) return at;
        float c = Mth.lerp(pt, h.chargeO, h.chargeNow);
        Vec3[] f = frame(mc, o, pt);
        double out = own(mc, o) ? (0.42 + 0.42 * c) * (1.25 + 0.42 * c) * 0.7 : 0.16 + 0.34 * c;
        return at.add(f[2].scale(out * side)).subtract(f[0].scale(0.05));
    }

    /** The way its jets go in the hands: up, toward its caster and to one side, so that they see its disc and can still see past it. */
    static Vec3 axis(BlackHoleEntity h, float pt) {
        if (h.phase() != BlackHoleEntity.HELD) return h.axis();
        Minecraft mc = Minecraft.getInstance();
        Entity o = mc.level == null ? null : mc.level.getEntity(h.holder());
        if (o == null) return h.axis();
        Vec3[] f = frame(mc, o, pt);
        return f[1].scale(0.78).add(f[0].scale(-0.46)).add(f[2].scale(0.42)).normalize();
    }

    // ------------------------------------------------------------------ the arms

    /** Everybody sees both arms held out, further apart the more there is between them. */
    public static void pose(PlayerModel<?> model, Player p, float age) {
        if (ClientAstral.renderingHand || HOLDS.isEmpty()) return;
        Hold h = HOLDS.get(p.getUUID());
        if (h == null) return;
        float pt = Mth.clamp(age - p.tickCount, 0.0F, 1.0F), k = ease(Mth.lerp(pt, h.upO, h.up)), c = Mth.lerp(pt, h.chargeO, h.charge), push = ease(Mth.lerp(pt, h.pushO, h.push));
        if (k <= 0.0F) return;
        float shake = h.held ? (0.006F + 0.03F * c * c) : 0.0F, yaw = Mth.clamp(model.head.yRot, -0.9F, 0.9F);
        // held back a little and bent over it, then thrown straight out
        float x = -1.42F + model.head.xRot * 0.85F + 0.14F * c * (1.0F - push) - 0.16F * push, in = Mth.lerp(c, 0.32F, -0.24F) * (1.0F - push) + 0.10F * push;
        arm(model.rightArm, k, x + Mth.sin(age * 2.9F) * shake, yaw - in + Mth.sin(age * 3.7F) * shake, 0.05F);
        arm(model.leftArm, k, x + Mth.sin(age * 3.1F + 1.0F) * shake, yaw + in + Mth.sin(age * 3.3F + 2.0F) * shake, -0.05F);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }

    private static void arm(net.minecraft.client.model.geom.ModelPart a, float k, float x, float y, float z) {
        a.xRot = Mth.lerp(k, a.xRot, x);
        a.yRot = Mth.lerp(k, a.yRot, y);
        a.zRot = Mth.lerp(k, a.zRot, z);
    }

    /** In your own eyes: a hand on either side of it. True if nothing else may be drawn in them. */
    static boolean renderHand(RenderHandEvent ev) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        Hold h = pl == null || HOLDS.isEmpty() ? null : HOLDS.get(pl.getUUID());
        if (h == null) return false;
        ev.setCanceled(true);
        if (ev.getHand() != InteractionHand.MAIN_HAND || BodyAura.seeThroughHands()) return true;
        if (!(mc.getEntityRenderDispatcher().getRenderer(pl) instanceof PlayerRenderer renderer)) return true;
        float pt = ev.getPartialTick(), k = ease(Mth.lerp(pt, h.upO, h.up)), c = Mth.lerp(pt, h.chargeO, h.charge), push = ease(Mth.lerp(pt, h.pushO, h.push)), age = pl.tickCount + pt;
        PoseStack ps = ev.getPoseStack();
        MultiBufferSource src = ev.getMultiBufferSource();
        // lit by what they hold, whatever hour it has made of the day
        int light = net.minecraft.client.renderer.LightTexture.pack(Math.max(net.minecraft.client.renderer.LightTexture.block(ev.getPackedLight()), (int) (k * (7.0F + 8.0F * c))), net.minecraft.client.renderer.LightTexture.sky(ev.getPackedLight()));
        ClientAstral.Info me = ClientAstral.localInfo();
        if (me != null && !me.physical) {
            src = GhostRenderer.solidHands(src, pl);
            light = net.minecraft.client.renderer.LightTexture.FULL_BRIGHT;
        }
        ClientAstral.renderingHand = true;
        try {
            for (int side = -1; side <= 1; side += 2) {
                float shake = h.held ? 0.0015F + 0.008F * c * c : 0.0F;
                // where the fingertips are, and the shoulder they reach from
                Vector3f tip = new Vector3f(side * (Mth.lerp(c, 0.34F, 0.62F) * (1.0F - push) + 0.26F * push) + Mth.sin(age * 3.3F + side) * shake,
                        Mth.lerp(c, -0.44F, -0.50F) + 0.16F * push + Mth.sin(age * 2.7F + side * 2) * shake - (1.0F - k) * 0.7F, -1.22F - 0.06F * c - 0.25F * push);
                Vector3f way = new Vector3f(tip).sub(side * 1.0F, -1.25F - (1.0F - k) * 0.5F, -0.30F).normalize();
                ps.pushPose();
                ps.translate(tip.x(), tip.y(), tip.z());
                ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), way));
                ps.mulPose(Axis.YP.rotationDegrees(side * 35.0F)); // palms toward each other
                ps.translate(side * 0.375F, -0.75F, 0.0F);
                if (side > 0) renderer.renderRightHand(ps, src, light, pl);
                else renderer.renderLeftHand(ps, src, light, pl);
                ps.popPose();
            }
        } finally {
            ClientAstral.renderingHand = false;
        }
        return true;
    }
}

package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The sound barrier: a telekinetic flyer boosting past {@link #BOOM} blocks a tick goes off with a sonic boom and a ring
 * of shock flung out around them, every time the boost is let go and taken up again. Every client works
 * this out for itself from how fast each flyer in sight is moving, so nothing travels over the network.
 * <p>
 * Each ring is drawn twice: a soft additive band of light, and its silhouette in the glowing-outline layer, so the same
 * crackling electric aura shader that wraps a flyer's body runs round the rings too.
 */
public final class SonicFx {
    /**
     * Blocks per tick: the speed that breaks the barrier, and one which, stayed under for {@link #REARM}
     * ticks, counts as having let go of the boost however it came about. Measured smoothed, since other players' positions arrive unevenly.
     */
    static final double BOOM = 1.6, CALM = 0.9;
    static final int REARM = 20;
    /** Ticks a boost has to be let go for the next one to boom again. */
    static final int LET_GO = 5;
    /** How often you broke the barrier since the game began (for the test driver). */
    static int booms;

    private SonicFx() {}

    private record Ring(Vec3 pos, Vec3 normal, long t0, int life, float r0, float r1, float width, float bright) {}

    private static final class Flyer {
        boolean spent; // the boom for this boost has gone off
        double speed, top, low; // top: the most since that boom; low: the least since the boost was let go
        int slow, off;
    }

    private static final List<Ring> RINGS = new ArrayList<>();
    private static final Map<UUID, Flyer> FLYERS = new HashMap<>();

    static void tick(Minecraft mc) {
        if (mc.level == null) {
            reset();
            return;
        }
        long now = mc.level.getGameTime();
        RINGS.removeIf(r -> now - r.t0 > r.life);
        RandomSource rnd = mc.level.random;
        for (Player p : mc.level.players()) {
            Flyer f = FLYERS.get(p.getUUID());
            if (!TkFlight.isFlying(p)) {
                if (f != null) {
                    f.spent = false;
                    f.top = f.low = 0.0;
                }
                continue;
            }
            if (f == null) FLYERS.put(p.getUUID(), f = new Flyer());
            Vec3 move = new Vec3(p.getX() - p.xo, p.getY() - p.yo, p.getZ() - p.zo);
            double raw = move.length();
            if (raw > 8.0) continue; // a teleport, not a flight
            f.speed += (raw - f.speed) * 0.35;
            double speed = f.speed;
            Vec3 dir = raw > 1.0E-4 ? move.scale(1.0 / raw) : p.getLookAngle();
            Vec3 at = p.position().add(0, p.getBbHeight() * 0.5, 0);
            // once per boost: let go of it for a moment and the next one goes off again. A dip in a turn, or a lagging
            // update, is not letting go. Of others only the speed is known, so there it has to fall well off its height.
            boolean mine = p == mc.player, on = !mine || TkFlight.boosting;
            f.top = Math.max(f.top, speed);
            f.off = (mine ? !on : speed < f.top * 0.6) ? f.off + 1 : 0;
            f.slow = speed < CALM ? f.slow + 1 : 0;
            if (f.off >= LET_GO || f.slow >= REARM) {
                f.spent = false;
                f.low = Math.min(f.low, speed);
            }
            if (!f.spent && on && speed >= BOOM && (mine || speed > f.low + 0.2)) {
                f.spent = true;
                f.top = speed;
                f.low = speed;
                f.off = 0;
                if (mine) booms++;
                boom(mc, p, at, dir, now, rnd);
            }
        }
        FLYERS.keySet().removeIf(id -> mc.level.getPlayerByUUID(id) == null);
    }

    private static void boom(Minecraft mc, Player p, Vec3 at, Vec3 dir, long now, RandomSource rnd) {
        mc.level.playLocalSound(at.x, at.y, at.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.6F, 0.75F + rnd.nextFloat() * 0.1F, false);
        mc.level.playLocalSound(at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR, SoundSource.PLAYERS, 2.0F, 0.5F, false);
        mc.level.playLocalSound(at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 1.2F, 0.6F, false);
        if (!TkFlight.effects()) return;
        Mantle.boom(p, at, dir);
        // the barrier itself, flung wide, with two fainter echoes close behind
        RINGS.add(new Ring(at, dir, now, 18, 0.6F, 5.5F, 0.22F, 0.45F));
        RINGS.add(new Ring(at.subtract(dir.scale(1.6)), dir, now + 3, 14, 0.5F, 3.2F, 0.16F, 0.25F));
        // the air itself torn: rings left hanging along the way, a shell of pressure, and the view jolted
        for (int i = 1; i <= 3; i++) {
            Vec3 q = at.subtract(dir.scale(1.4 * i));
            Vfx.ring(q.x, q.y, q.z, 0.5F, 6.5F - i, 0.5F, 16 + i * 3, i == 2 ? Vfx.WHITE : Vfx.CYAN, 0.6F).facing(dir.x, dir.y, dir.z).after(i * 2);
        }
        Vfx.dome(at.x, at.y, at.z, 0.5F, 6.0F, 14, Vfx.CYAN, 0.45F);
        Vfx.star(at.x, at.y, at.z, 5.0F, 8, Vfx.WHITE, 0.8F);
        Vfx.sparks(at.x, at.y, at.z, 90, 0.7, Vfx.CYAN, 0.0F);
        ScreenFx.blast(at.x, at.y, at.z, 0.7F, 56.0, Vfx.CYAN);
        // and a burst of glitter thrown out along the ring
        Vec3[] uv = basis(dir);
        for (int i = 0; i < 24; i++) {
            double a = i / 24.0 * Math.PI * 2.0;
            Vec3 out = uv[0].scale(Math.cos(a)).add(uv[1].scale(Math.sin(a)));
            double v = 0.35 + rnd.nextDouble() * 0.25;
            GlitterFx.spawn(at.x + out.x * 0.6, at.y + out.y * 0.6, at.z + out.z * 0.6, out.x * v, out.y * v, out.z * v,
                    0.05F + rnd.nextFloat() * 0.04F, 16 + rnd.nextInt(12), 0.62F, 0.88F, 1.0F, 0.4F);
        }
    }

    static void reset() {
        RINGS.clear();
        FLYERS.clear();
    }

    /** Two unit vectors at right angles to n and to each other. */
    private static Vec3[] basis(Vec3 n) {
        Vec3 ref = Math.abs(n.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = n.cross(ref).normalize();
        return new Vec3[] {u, n.cross(u).normalize()};
    }

    /** Drawn with the entities, before the aura layer is flushed, so its light wraps the rings too. */
    static void render(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (RINGS.isEmpty() || mc.level == null) return;
        double now = mc.level.getGameTime() + pt;
        Vec3 c = cam.getPosition();
        Matrix4f m = ps.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer light = buffers.getBuffer(AstralRenderTypes.CORD);
        int col = AstralRegistry.POWER_COLOR;
        VertexConsumer edge = BodyAura.shape(GlitterFx.texture(), col);
        for (Ring r : RINGS) {
            float t = (float) ((now - r.t0) / r.life);
            if (t <= 0.0F || t >= 1.0F) continue;
            float grow = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
            float rad = Mth.lerp(grow, r.r0, r.r1);
            float a = (1.0F - t) * (1.0F - t) * r.bright;
            float w = r.width * (1.0F - 0.5F * t) * rad;
            Vec3[] uv = basis(r.normal);
            band(light, m, r.pos, c, uv, rad - w, rad, 0.0F, a, true);
            band(light, m, r.pos, c, uv, rad, rad + w * 0.6F, a, 0.0F, true);
            // only the main ring, while young, feeds the outline: a thin hoop for the electric aura to wrap
            if (edge != null && t < 0.45F && r.bright > 0.4F) band(edge, m, r.pos, c, uv, rad - w * 0.1F, rad + w * 0.1F, 1.0F, 1.0F, false);
        }
        buffers.endBatch(AstralRenderTypes.CORD);
    }

    /** A flat annulus round pos, inner radius ri to outer ro, alpha ai at the inside fading to ao at the outside. */
    private static void band(VertexConsumer vc, Matrix4f m, Vec3 pos, Vec3 cam, Vec3[] uv, float ri, float ro, float ai, float ao, boolean colored) {
        if (ro <= 0.0F) return;
        ri = Math.max(0.0F, ri);
        int seg = 48;
        for (int i = 0; i < seg; i++) {
            double a0 = i / (double) seg * Math.PI * 2.0, a1 = (i + 1) / (double) seg * Math.PI * 2.0;
            Vec3 d0 = uv[0].scale(Math.cos(a0)).add(uv[1].scale(Math.sin(a0)));
            Vec3 d1 = uv[0].scale(Math.cos(a1)).add(uv[1].scale(Math.sin(a1)));
            Vec3 p0 = pos.add(d0.scale(ri)).subtract(cam), p1 = pos.add(d0.scale(ro)).subtract(cam);
            Vec3 p2 = pos.add(d1.scale(ro)).subtract(cam), p3 = pos.add(d1.scale(ri)).subtract(cam);
            if (colored) {
                lv(vc, m, p0, 0.62F, 0.88F, 1.0F, ai);
                lv(vc, m, p1, 0.62F, 0.88F, 1.0F, ao);
                lv(vc, m, p2, 0.62F, 0.88F, 1.0F, ao);
                lv(vc, m, p3, 0.62F, 0.88F, 1.0F, ai);
            } else {
                ov(vc, m, p0);
                ov(vc, m, p1);
                ov(vc, m, p2);
                ov(vc, m, p3);
            }
        }
    }

    private static void lv(VertexConsumer vc, Matrix4f m, Vec3 p, float r, float g, float b, float a) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).endVertex();
    }

    /** Marked vertices: the aura layer sets its own colour; the texture's solid middle keeps every pixel. */
    private static void ov(VertexConsumer vc, Matrix4f m, Vec3 p) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).uv(0.25F, 0.5F).color(255, 255, 255, 255).endVertex();
    }
}

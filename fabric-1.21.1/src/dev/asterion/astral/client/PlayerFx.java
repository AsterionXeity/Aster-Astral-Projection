package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.Telekinesis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * What a player's powers look like while they are in use, beyond the glow on the body: the circle a meditator sits
 * in, the wake and the rings of air behind a flyer, the burst of taking off and the ring of landing, lightning
 * crawling over a shield, power drawn in while a charge builds, and the sweep that goes out when the sixth sense
 * opens. Also the one place the mod's heavy effects ({@link Vfx}, {@link ClientStarfall}) are drawn from.
 */
public final class PlayerFx {
    private static final class State {
        int flags, meditated, still;
        boolean flying, meditating;
        float sit, sitO;
        long since;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private PlayerFx() {}

    static void reset() {
        STATES.clear();
    }

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) return;
        RandomSource r = mc.level.random;
        long now = mc.level.getGameTime();
        for (Player p : mc.level.players()) {
            State s = STATES.computeIfAbsent(p.getUUID(), id -> new State());
            int f = ClientTelekinesis.flags(p.getUUID());
            boolean first = p == mc.player && mc.options.getCameraType().isFirstPerson();
            boolean hidden = p.isInvisible() || ClientPocket.inside();
            double x = p.getX(), y = p.getY(), z = p.getZ();
            Vec3 move = new Vec3(x - p.xo, y - p.yo, z - p.zo);
            double speed = move.length();
            if (speed > 8.0) speed = 0.0; // a teleport, not a flight

            // meditation: the circle comes and goes (drawn below), and light gathers
            boolean med = MeditationAnimator.meditating(p) && !hidden;
            s.sitO = s.sit;
            s.sit = Mth.clamp(s.sit + (med ? 0.06F : -0.08F), 0.0F, 1.0F);
            if (med && !s.meditating) {
                s.since = now;
                Vfx.ring(x, y + 0.06, z, 0.2F, 2.4F, 0.4F, 16, Vfx.VIOLET, 0.6F);
            }
            s.meditating = med;
            if (med) {
                s.meditated++;
                for (int i = 0; i < 3; i++) {
                    // three motes circling the sitter, shedding light
                    double a = s.meditated * 0.09 + Math.PI * 2 * i / 3, rad = 1.15, h = 0.9 + 0.35 * Math.sin(s.meditated * 0.05 + i * 2.1);
                    GlitterFx.emit(x + Math.cos(a) * rad, y + h, z + Math.sin(a) * rad, 0, 0.004, 0, 0.05F, 16 + r.nextInt(10), 0.85F, 0.75F, 1.0F, 0.9F);
                }
                if (!first) Vfx.swirl(x, y, z, 2, 0.8 + r.nextDouble() * 0.9, 2.4, Vfx.VIOLET);
                Vfx.embers(x, y, z, 1, 1.5, 0.035, r.nextInt(3) == 0 ? Vfx.CYAN : Vfx.VIOLET);
                if (s.meditated % 50 == 0) {
                    // a slow breath of light
                    Vfx.ring(x, y + 0.06, z, 0.3F, 3.2F, 0.5F, 30, Vfx.VIOLET, 0.45F);
                    Vfx.dome(x, y + 0.9, z, 0.3F, 2.0F, 26, Vfx.DEEP, 0.3F);
                }
            } else {
                s.meditated = 0;
            }

            // flight: taking off, landing, the wake, and rings of torn air at speed
            boolean fly = TkFlight.effects() && TkFlight.isFlying(p) && !hidden;
            if (fly && !s.flying) {
                Vfx.pulse(x, y, z, 1.2F, Vfx.VIOLET);
                Vfx.spray(x, y + 0.1, z, 40, 0.35, Vfx.VIOLET);
                Vfx.pillar(x, y, z, 5.0F, 0.5F, 14, Vfx.VIOLET, 0.5F);
            } else if (!fly && s.flying && p.onGround()) {
                Vfx.ring(x, y + 0.06, z, 0.3F, 3.0F, 0.6F, 14, Vfx.VIOLET, 0.6F);
                Vfx.spray(x, y + 0.1, z, 30, 0.3, Vfx.WHITE);
            }
            s.flying = fly;
            if (fly && speed > 0.35) {
                Vec3 dir = move.scale(1.0 / speed);
                Vec3 c = p.position().add(0, p.getBbHeight() * 0.5, 0);
                float k = (float) Mth.clamp((speed - 0.35) / 1.2, 0.0, 1.0);
                if (!first) {
                    for (int i = Vfx.n(2 + (int) (k * 10)); i > 0; i--) {
                        Vec3 at = c.add(r.nextGaussian() * 0.3, r.nextGaussian() * 0.45, r.nextGaussian() * 0.3).subtract(move.scale(r.nextDouble()));
                        GlitterFx.emit(at.x, at.y, at.z, move.x * 0.35, move.y * 0.35, move.z * 0.35, 0.035F + 0.04F * k, 10 + r.nextInt(14), 1.0F, 1.0F, 1.0F, 0.3F)
                                .fly(0.9F, 0.0F).streak(1.4F).cool(0.55F, 0.6F, 1.0F);
                    }
                }
                if (speed > 1.0) {
                    // lines of light whipping past: thrown out ahead, all round the line of flight
                    Vec3[] uv = Vfx.basis(dir.x, dir.y, dir.z);
                    for (int i = first ? 0 : Vfx.n(5); i > 0; i--) {
                        double a = r.nextDouble() * Math.PI * 2, rad = 1.6 + r.nextDouble() * 3.5, ahead = speed * (2.5 + r.nextDouble() * 4.5);
                        Vec3 at = c.add(dir.scale(ahead)).add(uv[0].scale(Math.cos(a) * rad)).add(uv[1].scale(Math.sin(a) * rad));
                        GlitterFx.emit(at.x, at.y, at.z, -dir.x * 0.9, -dir.y * 0.9, -dir.z * 0.9, (0.03F + r.nextFloat() * 0.03F), 4 + r.nextInt(3), 0.75F, 0.85F, 1.0F, 0.0F)
                                .fly(1.0F, 0.0F).streak(4.0F).wander(0.0F);
                    }
                    if (!first && p.tickCount % 3 == 0) Vfx.ring(c.x, c.y, c.z, 0.5F, 2.6F, 0.28F, 6, Vfx.CYAN, 0.5F * k).facing(dir.x, dir.y, dir.z);
                    if (p == mc.player) ScreenFx.blur(0.22F * k);
                }
            }

            // a shield going up, and lightning crawling over it while it holds
            boolean shield = (f & Telekinesis.F_SHIELD) != 0 && !hidden, had = (s.flags & Telekinesis.F_SHIELD) != 0;
            double cy = y + p.getBbHeight() * 0.5;
            if (shield && !had) {
                if (!Lumen.works()) Vfx.dome(x, cy, z, 0.3F, 1.9F, 10, Vfx.CYAN, 0.8F);
                Vfx.ring(x, y + 0.06, z, 0.3F, 2.6F, 0.4F, 12, Vfx.CYAN, 0.6F);
                Vfx.sparks(x, cy, z, 30, 0.3, Vfx.CYAN, 0.0F);
            }
            if (shield && !first && !Lumen.works() && r.nextInt(3) == 0) {
                Vec3 a = onSphere(r, 1.45), b = onSphere(r, 1.45);
                Vfx.bolt(x + a.x, cy + a.y, z + a.z, x + b.x, cy + b.y, z + b.z, 0.025F, 4, Vfx.CYAN, 0.7F);
            }

            // a charge building: power drawn in, rings closing on the caster
            if ((f & Telekinesis.F_CHARGING) != 0 && !hidden) {
                if (!first) Vfx.implode(x, cy, z, 4, 3.0, Vfx.VIOLET);
                if (p.tickCount % 5 == 0) Vfx.ring(x, y + 0.06, z, 2.8F, 0.3F, 0.3F, 9, Vfx.VIOLET, 0.6F).hold();
            }

            // the sixth sense opening: a sweep goes out over the land
            if ((f & Telekinesis.F_ESP) != 0 && (s.flags & Telekinesis.F_ESP) == 0 && !hidden) {
                for (int i = 0; i < 3; i++) Vfx.ring(x, y + 0.08, z, 0.5F, 26.0F, 1.6F, 34, i == 1 ? Vfx.WHITE : Vfx.PINK, 0.5F).after(i * 5);
                Vfx.dome(x, cy, z, 0.5F, 18.0F, 30, Vfx.PINK, 0.3F);
                if (p == mc.player) {
                    ScreenFx.shock(x, cy, z, 0.5F, 18);
                    ScreenFx.chroma(0.3F);
                }
            }
            s.flags = f;
        }
        STATES.keySet().removeIf(id -> mc.level.getPlayerByUUID(id) == null);
    }

    private static Vec3 onSphere(RandomSource r, double rad) {
        double a = r.nextDouble() * Math.PI * 2, el = Math.asin(r.nextDouble() * 2.0 - 1.0);
        return new Vec3(Math.cos(a) * Math.cos(el) * rad, Math.sin(el) * rad, Math.sin(a) * Math.cos(el) * rad);
    }

    static void render(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ClientStarfall.render(ps, cam, pt);
        ClientHoles.render(ps, cam, pt);
        Vfx.render(ps, cam, pt);
        Vfx.Pen p = null;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float time = (mc.level.getGameTime() % 100000L) + pt;
        for (Player pl : mc.level.players()) {
            State s = STATES.get(pl.getUUID());
            if (s == null) continue;
            float sit = Mth.lerp(pt, s.sitO, s.sit);
            if (sit <= 0.003F) continue;
            if (p == null) p = new Vfx.Pen(buffers.getBuffer(AstralRenderTypes.CORD), ps.last().pose(), cam);
            Vec3 at = pl.getPosition(pt);
            float age = (float) (mc.level.getGameTime() - s.since) + pt;
            // the circle under the sitter, and a smaller one turning the other way inside it
            Vfx.circle(p, at.x, at.y + 0.05, at.z, 1.7F, 7, time * 0.02F, 0.75F, 0.58F, 1.0F, 0.85F, age, sit);
            Vfx.circle(p, at.x, at.y + 0.06, at.z, 0.75F, 5, -time * 0.05F, 0.45F, 0.9F, 1.0F, 0.6F, Math.max(0.0F, age - 8.0F), sit);
            // a ring of light over the head, and a faint column joining the two
            Vfx.hoop(p, at.x, at.y + 2.45 + 0.05 * Mth.sin(time * 0.08F), at.z, Vfx.FLAT, 0.42F, 0.05F, 0.85F, 0.8F, 1.0F, 0.7F * sit, 0.0F, Mth.TWO_PI);
            Vfx.line(p, at.x, at.y, at.z, at.x, at.y + 3.2, at.z, 0.9F, 0.75F, 0.58F, 1.0F, 0.09F * sit, 0.0F);
        }
        if (p != null) buffers.endBatch(AstralRenderTypes.CORD);
    }
}

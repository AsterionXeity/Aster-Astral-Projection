package dev.asterion.astral;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What the great things in the sky ({@link MarvelEntity}) do to the world: when, where and how hard. */
public final class Marvels {
    /** Quasar: how long it gathers, and how long it falls in on itself before it bursts. */
    public static final int Q_GATHER = 74, Q_COLLAPSE = 40, Q_SLAM = 12;
    /** The horizon of a quasar of size 1, in blocks, and how high above the land it hangs, in horizons. */
    public static final double Q_HORIZON = 7.0, Q_HEIGHT = 12.5;

    private static final Map<UUID, MarvelEntity> ACTIVE = new HashMap<>();

    private Marvels() {}

    static void forget(ServerPlayer p) {
        ACTIVE.remove(key(p, 0));
        ACTIVE.remove(key(p, 1));
        ACTIVE.remove(key(p, 2));
    }

    static void clear() {
        ACTIVE.clear();
        ASKED.clear();
    }

    private static UUID key(ServerPlayer p, int kind) {
        return new UUID(p.getUUID().getMostSignificantBits(), p.getUUID().getLeastSignificantBits() + kind);
    }

    static MarvelEntity active(ServerPlayer p, int kind) {
        MarvelEntity e = ACTIVE.get(key(p, kind));
        if (e == null || e.isRemoved()) {
            ACTIVE.remove(key(p, kind));
            return null;
        }
        return e;
    }

    /** How much a caster's level adds to the size of a great effect. */
    static double growth(ServerPlayer p) {
        return 1.0 + (Skill.growth(p) - 1.0) * Tune.GROWTH.get();
    }

    static void sound(ServerLevel level, Vec3 at, SoundEvent s, double volume, double pitch) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, (float) (volume * Tune.VOLUME.get()), (float) pitch);
    }

    /** Whether the land here, and right beside it, stands ready: asking for a block elsewhere would hold the server up until it is made. */
    static boolean there(ServerLevel level, net.minecraft.core.BlockPos p) {
        for (int k = 0; k < 4; k++) if (level.getChunkSource().getChunkNow(p.getX() + (k % 2 * 4 - 2) >> 4, p.getZ() + (k / 2 * 4 - 2) >> 4) == null) return false;
        return true;
    }

    /** How far along this look there is land in memory, at most {@code far}: looking must never make the server wait for new land. */
    static double known(ServerLevel level, Vec3 eye, Vec3 look, double far) {
        for (double d = 0.0; d < far; d += 4.0) {
            if (level.getChunkSource().getChunkNow(Mth.floor(eye.x + look.x * d) >> 4, Mth.floor(eye.z + look.z * d) >> 4) == null) return Math.max(0.0, d - 4.0);
        }
        return far;
    }

    /** Where a player looks, out to {@code far} blocks: the land, or that far along. */
    static Vec3 looked(ServerPlayer p, double far) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        far = known(p.serverLevel(), eye, look, far);
        BlockHitResult hit = p.serverLevel().clip(new ClipContext(eye, eye.add(look.scale(far)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
    }

    // ------------------------------------------------------------------ the quasar

    /** Hangs a quasar over where the caster looks; asked again while it burns, it goes out at once. */
    static void quasar(ServerPlayer p) {
        MarvelEntity old = active(p, MarvelEntity.QUASAR);
        if (old != null) {
            if (old.phase() == 1) old.phase(2);
            return;
        }
        ServerLevel level = p.serverLevel();
        Vec3 at = looked(p, 192.0);
        if (at == null) {
            Vec3 f = p.position().add(new Vec3(p.getLookAngle().x, 0, p.getLookAngle().z).normalize().scale(70.0));
            at = new Vec3(f.x, Ruin.top(level, f.x, f.z, p.getY()), f.z);
        }
        if (!Telekinesis.payFocus(p, Tune.QUASAR_COST.f())) return;
        double g = growth(p), size = Math.max(0.05, Tune.QUASAR_SIZE.get() * g);
        MarvelEntity e = MarvelEntity.of(level, MarvelEntity.QUASAR, at.add(0, Q_HORIZON * Q_HEIGHT * size, 0), p, (float) size);
        e.power = Skill.power(p);
        e.radius = (float) (Tune.QUASAR_RADIUS.get() * g);
        e.life = (int) Math.max(1, Math.min(Integer.MAX_VALUE / 4, Tune.QUASAR_SECONDS.get() * 20.0));
        e.charge(e.radius);
        e.mark = e.lastMark = at;
        e.aim(at);
        level.addFreshEntity(e);
        ACTIVE.put(key(p, MarvelEntity.QUASAR), e);
        sound(level, e.position(), AstralSounds.QUASAR_GATHER, 14.0, 1.0);
        AstralManager.feedback(p, net.minecraft.network.chat.Component.translatable("message.asterian_astral.quasar.call"), Powers.NORMAL);
    }

    static void tick(MarvelEntity e, ServerLevel level) {
        switch (e.kind()) {
            case MarvelEntity.QUASAR -> quasarTick(e, level);
            case MarvelEntity.STAR -> starTick(e, level);
            case MarvelEntity.END -> endTick(e, level);
            default -> e.discard();
        }
    }

    private static void quasarTick(MarvelEntity e, ServerLevel level) {
        ServerPlayer p = e.caster();
        int t = e.inPhase();
        double r = e.radius;
        if (e.phase() == 0) {
            draw(e, level, 0.05 + 0.10 * t / Q_GATHER, 60.0 * e.size());
            if (t >= Q_GATHER) {
                e.phase(1);
                sound(level, e.position(), AstralSounds.QUASAR_IGNITE, 24.0, 1.0);
                AstralNetwork.blast(level, Blast.IGNITE, e.position(), r, e.size(), e.aim());
                e.lastMark = e.mark.add(1.0E6, 0, 0);
            }
            return;
        }
        if (e.phase() == 1) {
            // the jet follows the caster's eye over the land, as a great weight would
            if (p != null && p.level() == level) {
                Vec3 to = looked(p, 384.0);
                if (to != null && p.getXRot() < 60.0F) {
                    Vec3 d = new Vec3(to.x - e.mark.x, 0, to.z - e.mark.z);
                    double l = d.length(), most = 1.1 * Math.max(1.0, r / 14.0);
                    if (l > 0.5) {
                        d = d.scale(Math.min(l * 0.12, most) / l);
                        double x = e.mark.x + d.x, z = e.mark.z + d.z;
                        e.mark = new Vec3(x, e.mark.y, z);
                    }
                }
            }
            e.aim(e.mark);
            Vec3 dir = e.mark.subtract(e.position()).normalize();
            if (new Vec3(e.mark.x - e.lastMark.x, 0, e.mark.z - e.lastMark.z).length() > r * 0.3) {
                e.lastMark = e.mark;
                // on through the land to the floor of the world
                double down = (e.mark.y + 24.0 - level.getMinBuildHeight()) / Math.max(0.25, -dir.y);
                Vec3 from = e.mark.subtract(dir.scale(24.0)), to = from.add(dir.scale(down + 40.0));
                AstralNetwork.blast(level, Blast.BORE, e.mark, r, e.size(), dir);
                Ruin.start(level, new Ruin.Beam(from.x, from.y, from.z, to.x, to.y, to.z, r), p, Math.max(4.0, r * 0.5));
            }
            if (t % 10 == 0) {
                float hurt = Tune.QUASAR_DAMAGE.f() * e.power;
                Vec3 a = e.position(), b = e.position().add(dir.scale(e.getY() - level.getMinBuildHeight() + 40.0));
                AABB box = new AABB(a, b).inflate(r * 1.4);
                for (Entity v : level.getEntities(e, box, x -> struck(x, p, e))) {
                    Vec3 c = v.getBoundingBox().getCenter(), on = a.add(dir.scale(c.subtract(a).dot(dir))), out = c.subtract(on);
                    double l = out.length();
                    if (l > r * 1.4) continue;
                    harm(v, e.harm(), hurt * (l < r * 0.7 ? 1.0F : 0.45F));
                    v.push(out.x / Math.max(l, 0.5) * 0.9, 0.7, out.z / Math.max(l, 0.5) * 0.9);
                    v.hurtMarked = true;
                }
            }
            draw(e, level, 0.10, 34.0 * e.size());
            if (t % 60 == 0) sound(level, e.mark, AstralSounds.QUASAR_BURN, 18.0, 0.96 + level.random.nextDouble() * 0.08);
            if (t >= e.life) e.phase(2);
            return;
        }
        double blast = Tune.QUASAR_BLAST.get() * growth(p);
        Vec3 at = new Vec3(e.mark.x, Math.min(e.mark.y + blast * 0.25, e.getY()), e.mark.z);
        float hurt = Tune.QUASAR_DAMAGE.f() * 6.0F * e.power;
        if (e.phase() == 3) {
            // the shockwave has come down
            if (t < Q_SLAM) return;
            AstralNetwork.blast(level, Blast.SLAM, at, blast, 1.0, e.position().subtract(at));
            Ruin.start(level, new Ruin.Ball(at.x, at.y, at.z, blast, 0.85), p, Math.max(2.5, blast / 22.0));
            wave(level, p, e, at, blast, hurt);
            sound(level, at, AstralSounds.STAR_GREAT, 40.0, 0.6);
            e.discard();
            return;
        }
        if (t == 1) sound(level, e.position(), AstralSounds.QUASAR_COLLAPSE, 24.0, 1.0);
        draw(e, level, 0.2 + 0.4 * t / Q_COLLAPSE, 90.0 * e.size());
        if (t >= Q_COLLAPSE) {
            // it bursts where it hangs; what it lets go of comes down on the land a moment later
            AstralNetwork.blast(level, Blast.SKY, e.position(), blast, 1.0, at.subtract(e.position()));
            wave(level, p, e, e.position(), blast * 0.8, hurt);
            sound(level, e.position(), AstralSounds.NOVA, 40.0, 1.0);
            e.phase(3);
        }
    }


    // ------------------------------------------------------------------ a star pulled down

    /** Star: ticks it takes to come down, ticks to charge it full, and how long it can be held. */
    public static final int S_FALL = 44, S_CHARGE = 170, S_HOLD = 900;
    /** Radius of a star of size 1 with no charge and with all of it, in blocks. */
    public static final double S_SMALL = 1.7, S_LARGE = 6.0;

    public static double starRadius(double size, double charge) {
        return (S_SMALL + (S_LARGE - S_SMALL) * charge) * size;
    }

    /** Where it hangs: over its caster's head, a little ahead. */
    private static Vec3 perch(ServerPlayer p, MarvelEntity e) {
        double r = starRadius(e.size(), e.charge());
        Vec3 f = new Vec3(p.getLookAngle().x, 0, p.getLookAngle().z);
        f = f.lengthSqr() < 1.0E-4 ? Vec3.ZERO : f.normalize();
        return p.position().add(f.scale(3.0 + r * 1.5)).add(0, 6.0 + r * 1.9, 0);
    }

    /** Pulls a star out of the sky; asked again, throws it; sneaking lets it go out. */
    static void star(ServerPlayer p, boolean sneak) {
        ServerLevel level = p.serverLevel();
        MarvelEntity old = active(p, MarvelEntity.STAR);
        if (old != null) {
            if (old.phase() >= 2) return;
            if (sneak) {
                old.phase(3);
                sound(level, old.position(), AstralSounds.QUASAR_COLLAPSE, 4.0, 1.5);
            } else if (old.phase() == 1) hurl(old, level, p);
            return;
        }
        if (!Telekinesis.payFocus(p, Tune.STAR_COST.f())) return;
        MarvelEntity e = MarvelEntity.of(level, MarvelEntity.STAR, p.position(), p, (float) Math.max(0.05, Tune.STAR_SIZE.get()));
        Vec3 to = perch(p, e);
        e.mark = to;
        e.lastMark = to.add(p.getLookAngle().x * 90.0, 210.0, p.getLookAngle().z * 90.0);
        e.setPos(e.lastMark.x, e.lastMark.y, e.lastMark.z);
        e.power = Skill.power(p);
        e.aim(to);
        level.addFreshEntity(e);
        ACTIVE.put(key(p, MarvelEntity.STAR), e);
        sound(level, p.position(), AstralSounds.STAR_CALL, 10.0, 0.8);
        AstralManager.feedback(p, net.minecraft.network.chat.Component.translatable("message.asterian_astral.star.call"), Powers.NORMAL);
    }

    private static void hurl(MarvelEntity e, ServerLevel level, ServerPlayer p) {
        Vec3 to = looked(p, 512.0);
        if (to == null) to = p.getEyePosition().add(p.getLookAngle().scale(512.0));
        e.mark = to.subtract(e.position()).normalize();
        e.phase(2);
        AstralNetwork.blast(level, Blast.STAR, e.position(), starRadius(e.size(), e.charge()), e.charge(), e.mark);
        sound(level, e.position(), AstralSounds.QUASAR_IGNITE, 10.0, 1.35);
        AstralManager.feedback(p, net.minecraft.network.chat.Component.translatable("message.asterian_astral.star.thrown"), Powers.NORMAL);
    }

    private static void starTick(MarvelEntity e, ServerLevel level) {
        ServerPlayer p = e.caster();
        int t = e.inPhase();
        double r = starRadius(e.size(), e.charge());
        if (e.phase() < 2 && (p == null || p.level() != level || !p.isAlive())) {
            e.phase(3);
            return;
        }
        switch (e.phase()) {
            case 0 -> {
                Vec3 to = perch(p, e);
                double k = Mth.clamp(t / (double) S_FALL, 0.0, 1.0), q = 1.0 - Math.pow(1.0 - k, 2.4);
                Vec3 at = e.lastMark.lerp(to, q);
                e.setPos(at.x, at.y, at.z);
                e.aim(at.add(to.subtract(e.lastMark).normalize().scale(10.0)));
                if (t >= S_FALL) {
                    e.phase(1);
                    AstralNetwork.blast(level, Blast.BURST, e.position(), 9.0 * e.size(), 0.0, new Vec3(0, 1, 0));
                    sound(level, e.position(), AstralSounds.STAR_GREAT, 6.0, 1.25);
                }
            }
            case 1 -> {
                e.charge(Math.min(1.0F, t / (float) S_CHARGE));
                Vec3 to = perch(p, e), at = e.position().lerp(to, 0.22);
                e.setPos(at.x, at.y, at.z);
                Vec3 look = looked(p, 512.0);
                e.aim(look == null ? at.add(p.getLookAngle().scale(200.0)) : look);
                draw(e, level, 0.03 + 0.09 * e.charge(), 14.0 + 30.0 * e.charge());
                if (t % 60 == 0) sound(level, at, AstralSounds.QUASAR_BURN, 4.0, 1.5 + 0.4 * e.charge());
                if (t >= S_HOLD) hurl(e, level, p);
            }
            case 2 -> {
                double speed = Math.min(9.0, 2.0 + t * 0.35);
                Vec3 from = e.position(), v = e.mark.scale(speed), to = from.add(v);
                BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, e));
                boolean struck = hit.getType() != HitResult.Type.MISS;
                if (struck) to = hit.getLocation();
                if (!struck) for (Entity v1 : level.getEntities(e, new AABB(from, to).inflate(r * 0.8), x -> struck(x, p, e) && x instanceof LivingEntity)) {
                    to = v1.position();
                    struck = true;
                    break;
                }
                e.setPos(to.x, to.y, to.z);
                e.aim(to.add(e.mark.scale(20.0)));
                if (struck || t > 200 || to.y < level.getMinBuildHeight() - 8) {
                    double blast = Tune.STAR_BLAST.get() * growth(p) * (0.3 + 0.7 * e.charge());
                    burst(level, p, e, to.add(e.mark.scale(blast * 0.2)), blast, Tune.STAR_DAMAGE.f() * (0.3F + 0.7F * e.charge()) * e.power, to);
                    sound(level, to, AstralSounds.NOVA, 16.0 + blast * 0.3, Mth.clamp(1.25 - blast / 300.0, 0.7, 1.25));
                    e.discard();
                }
            }
            default -> {
                e.charge(e.charge() * 0.85F);
                if (t > 24) e.discard();
            }
        }
    }

    // ------------------------------------------------------------------ the end of the world

    /** The end: ticks the stars fall, ticks the sky's heart falls in on itself and burns, and ticks of silence before it all goes. */
    public static final int E_OMEN = 200, E_HOLE = 170, E_HUSH = 64;
    /** Ticks a star is on its way down. */
    public static final int E_DROP = 26;
    public static final double E_STAR = 13.0, E_HORIZON = 17.0, E_HEIGHT = 150.0;
    private static final Map<UUID, Long> ASKED = new HashMap<>();

    /** They have said it in so many words already. */
    static void sure(ServerPlayer p) {
        ASKED.put(p.getUUID(), p.serverLevel().getGameTime());
    }

    static void end(ServerPlayer p, boolean sneak) {
        ServerLevel level = p.serverLevel();
        MarvelEntity old = active(p, MarvelEntity.END);
        if (old != null) {
            if (sneak && old.phase() < 3) {
                old.discard();
                AstralManager.feedback(p, net.minecraft.network.chat.Component.translatable("message.asterian_astral.end.spared"), Powers.NORMAL);
            }
            return;
        }
        long now = level.getGameTime();
        Long asked = ASKED.get(p.getUUID());
        if (asked == null || now - asked > 100 || now < asked) {
            ASKED.put(p.getUUID(), now);
            AstralManager.feedback(p, net.minecraft.network.chat.Component.translatable("message.asterian_astral.end.sure", Math.round(Tune.END_RADIUS.get())), Powers.WARN);
            return;
        }
        ASKED.remove(p.getUUID());
        if (!Telekinesis.payFocus(p, Tune.END_COST.f())) return;
        Vec3 f = new Vec3(p.getLookAngle().x, 0, p.getLookAngle().z);
        f = f.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : f.normalize();
        double s = Math.max(0.05, Tune.END_SIZE.get());
        Vec3 at = p.position().add(f.scale(120.0 * s));
        double ground = Ruin.top(level, at.x, at.z, p.getY());
        at = new Vec3(at.x, ground, at.z);
        MarvelEntity e = MarvelEntity.of(level, MarvelEntity.END, at.add(0, E_HEIGHT * s, 0), p, (float) s);
        e.power = Skill.power(p);
        e.mark = at;
        e.aim(at);
        level.addFreshEntity(e);
        ACTIVE.put(key(p, MarvelEntity.END), e);
        sound(level, p.position(), AstralSounds.END_OMEN, 60.0, 1.0);
        for (ServerPlayer o : level.players()) AstralManager.feedback(o, net.minecraft.network.chat.Component.translatable("message.asterian_astral.end.begins"), Powers.WARN);
    }

    private static void endTick(MarvelEntity e, ServerLevel level) {
        ServerPlayer p = e.caster();
        int t = e.inPhase();
        double s = e.size(), radius = Tune.END_RADIUS.get();
        for (java.util.Iterator<double[]> i = e.falling.iterator(); i.hasNext(); ) {
            double[] f = i.next();
            if (e.tickCount < f[0]) continue;
            i.remove();
            Vec3 hit = new Vec3(f[1], f[2], f[3]);
            AstralNetwork.blast(level, Blast.BURST, hit, f[4], 1.0, new Vec3(0, 1, 0));
            Ruin.start(level, new Ruin.Ball(hit.x, hit.y, hit.z, f[4], 0.9), p, 4.0);
            sound(level, hit, AstralSounds.STAR_GREAT, 7.0, 0.8 + level.random.nextDouble() * 0.5);
            wound(level, p, e, hit, f[4] * 1.6, 14.0F * e.power);
        }
        switch (e.phase()) {
            case 0 -> {
                // the stars come down, few at first, then everywhere
                double k = t / (double) E_OMEN;
                if (t > 20 && level.random.nextDouble() < 0.10 + 0.55 * k) {
                    double a = level.random.nextDouble() * Math.PI * 2.0, d = Math.sqrt(level.random.nextDouble()) * Math.min(radius * 0.8, 190.0);
                    double x = e.mark.x + Math.cos(a) * d, z = e.mark.z + Math.sin(a) * d;
                    Vec3 hit = new Vec3(x, Ruin.top(level, x, z, e.mark.y), z);
                    double r = 6.0 + level.random.nextDouble() * 9.0;
                    if (p == null || p.position().distanceTo(hit) > r * 2.2) {
                        AstralNetwork.blast(level, Blast.STAR, hit, r, -1.0, new Vec3(level.random.nextGaussian() * 40.0, 220.0, level.random.nextGaussian() * 40.0));
                        e.falling.add(new double[] {e.tickCount + E_DROP, hit.x, hit.y, hit.z, r});
                    }
                }
                if (t >= E_OMEN) {
                    e.phase(1);
                    sound(level, e.position(), AstralSounds.QUASAR_IGNITE, 60.0, 0.7);
                    AstralNetwork.blast(level, Blast.IGNITE, e.position(), 30.0 * s, 3.0 * s, e.aim());
                }
            }
            case 1 -> {
                if (t % 24 == 1) {
                    double r = 22.0 * s;
                    AstralNetwork.blast(level, Blast.BORE, e.mark, r, s, new Vec3(0, -1, 0));
                    if (t == 1) Ruin.start(level, new Ruin.Beam(e.mark.x, e.mark.y + 20.0, e.mark.z, e.mark.x, level.getMinBuildHeight() - 20.0, e.mark.z, r), p, r * 0.4);
                }
                if (t % 60 == 0) sound(level, e.mark, AstralSounds.QUASAR_BURN, 50.0, 0.7);
                draw(e, level, 0.05, 150.0 * s);
                if (t >= E_HOLE) {
                    e.phase(2);
                    sound(level, e.position(), AstralSounds.QUASAR_COLLAPSE, 60.0, 0.62);
                }
            }
            case 2 -> {
                if (t < E_HUSH) return;
                e.phase(3);
                sound(level, e.mark, AstralSounds.END_WAVE, 200.0, 1.0);
                AstralNetwork.blast(level, Blast.END, e.mark, radius, s, e.position().subtract(e.mark));
                e.job = Ruin.start(level, new Ruin.All(e.mark.x, e.mark.z, radius), p, 1.5 * Tune.END_SPEED.get());
                if (p != null) p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 20 * 90, 0, false, false));
            }
            default -> {
                // with nothing allowed to be destroyed the front still goes out, and hurts
                double front = e.job != null ? e.job.front() : Math.min(radius, t * 1.5 * Tune.END_SPEED.get());
                e.charge((float) front);
                if (t % 5 == 0) {
                    ServerPlayer o = p;
                    for (Entity v : level.getEntities(e, new AABB(e.mark, e.mark).inflate(front + 6.0, 400.0, front + 6.0), x -> struck(x, o, e))) {
                        double dx = v.getX() - e.mark.x, dz = v.getZ() - e.mark.z, d = Math.sqrt(dx * dx + dz * dz);
                        if (d > front + 4.0 || d < front - 14.0) continue;
                        harm(v, e.harm(), Tune.END_DAMAGE.f() * e.power);
                        v.push(dx / Math.max(d, 0.5) * 1.5, 1.1, dz / Math.max(d, 0.5) * 1.5);
                        v.hurtMarked = true;
                    }
                }
                if (front >= radius && (e.job == null || e.job.done()) && ++e.step > 40) e.discard();
            }
        }
    }

    // ------------------------------------------------------------------ smaller wounds: strikes, throws, a hole's hunger

    /** Hurts and throws whoever is near. */
    static void wound(ServerLevel level, ServerPlayer p, Entity from, Vec3 at, double r, float hurt) {
        DamageSource src = level.damageSources().indirectMagic(from, p != null ? p : from);
        for (Entity v : level.getEntities(from, new AABB(at, at).inflate(r), x -> struck(x, p, from) && x instanceof LivingEntity)) {
            Vec3 d = v.position().subtract(at);
            double l = d.length(), k = 1.0 - l / r;
            if (k <= 0.0) continue;
            harm(v, src, (float) (hurt * Math.min(1.0, k * 1.6)));
            v.push(d.x / Math.max(l, 0.5) * k * 1.3, 0.35 + k * 0.6, d.z / Math.max(l, 0.5) * k * 1.3);
            v.hurtMarked = true;
        }
    }

    /** A crater with everything that goes with it, if it is large enough to be one. */
    static void crater(ServerLevel level, ServerPlayer p, Vec3 at, double r) {
        if (r < 0.75 || !Ruin.allowed()) return;
        AstralNetwork.blast(level, Blast.BURST, at, r, 1.0, new Vec3(0, 1, 0));
        Ruin.start(level, new Ruin.Ball(at.x, at.y, at.z, r, 0.8), p, Math.max(3.0, r * 0.5));
    }

    /** A black hole's hunger: another bite of the land, out to {@code r}. */
    static Ruin.Job bite(ServerLevel level, ServerPlayer p, Vec3 at, double r) {
        AstralNetwork.blast(level, Blast.EAT, at, r, 1.0, Vec3.ZERO);
        return Ruin.start(level, new Ruin.Ball(at.x, at.y, at.z, r, 1.0), p, Math.max(3.0, r * 0.2));
    }

    // ------------------------------------------------------------------ shared

    /** A burst: everything within {@code r} is gone for good, and whoever stands near is thrown and hurt. {@code seen} is where its light comes from. */
    static void burst(ServerLevel level, ServerPlayer p, Entity from, Vec3 at, double r, float hurt, Vec3 seen) {
        AstralNetwork.blast(level, Blast.NOVA, at, r, 1.0, seen.subtract(at));
        Ruin.start(level, new Ruin.Ball(at.x, at.y, at.z, r, 0.85), p, Math.max(2.5, r / 22.0));
        wave(level, p, from, at, r, hurt);
    }

    /** Throws and hurts whoever stands near a burst. */
    private static void wave(ServerLevel level, ServerPlayer p, Entity from, Vec3 at, double r, float hurt) {
        DamageSource src = level.damageSources().indirectMagic(from, p != null ? p : from);
        double reach = r * 1.7;
        for (Entity v : level.getEntities(from, new AABB(at, at).inflate(reach), x -> struck(x, p, from))) {
            Vec3 d = v.getBoundingBox().getCenter().subtract(at);
            double l = d.length(), k = 1.0 - l / reach;
            if (k <= 0.0) continue;
            harm(v, src, (float) (hurt * Math.min(1.0, k * 1.8)));
            Vec3 n = d.scale(1.0 / Math.max(l, 0.5));
            v.setDeltaMovement(v.getDeltaMovement().add(n.x * k * 3.2, 0.5 + k * 1.6, n.z * k * 3.2));
            v.hurtMarked = true;
        }
    }

    private static void harm(Entity v, DamageSource src, float much) {
        if (v instanceof ItemEntity) {
            v.discard();
            return;
        }
        if (much <= 0.0F) return;
        v.invulnerableTime = 0;
        v.hurt(src, much);
    }

    /** Everything but the caster, their body and double, their pets, spirits and those in creative. */
    static boolean struck(Entity e, ServerPlayer p, Entity by) {
        if (e == p || e == by || e.isSpectator() || !e.isAlive() || e instanceof MarvelEntity || e instanceof BlackHoleEntity || e instanceof StarfallEntity) return false;
        if (AstralRegistry.intangible(e) || e instanceof AstralBodyEntity || e instanceof AstralDoubleEntity || e instanceof TelekineticBlockEntity) return false;
        if (p != null && e instanceof OwnableEntity pet && p.getUUID().equals(pet.getOwnerUUID())) return false;
        if (e instanceof Player o) {
            if (o.isCreative() || !AstralConfig.BH_AFFECTS_PLAYERS.get()) return false;
            return p == null || p.canHarmPlayer(o);
        }
        return true;
    }

    /** Pulls what is loose toward it. */
    static void draw(MarvelEntity e, ServerLevel level, double pull, double reach) {
        ServerPlayer p = e.caster();
        Vec3 c = e.position();
        List<Entity> near = level.getEntities(e, new AABB(c, c).inflate(reach, reach * 1.4, reach), x -> struck(x, p, e) && (x instanceof LivingEntity || x instanceof ItemEntity));
        for (Entity v : near) {
            Vec3 d = c.subtract(v.position());
            double l = d.length();
            if (l > reach * 1.4 || l < 0.5) continue;
            double a = pull * Mth.clamp(1.4 - l / reach, 0.0, 1.0);
            v.setDeltaMovement(v.getDeltaMovement().add(d.x / l * a, d.y / l * a + 0.04, d.z / l * a));
            v.hurtMarked = true;
        }
    }
}

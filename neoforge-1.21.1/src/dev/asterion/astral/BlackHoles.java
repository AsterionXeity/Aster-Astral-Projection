package dev.asterion.astral;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Casting holes: one per player at a time, charged between the hands, thrown to where they look, paid for from telekinetic focus. */
public final class BlackHoles {
    private static final Map<UUID, BlackHoleEntity> ACTIVE = new HashMap<>();

    private BlackHoles() {}

    /** How far one can be thrown, and how far it goes if there is nothing to throw it at. */
    private static final double FAR = 256.0, NOWHERE = 96.0;

    /** One that is out, or null. */
    private static BlackHoleEntity out(ServerPlayer p) {
        BlackHoleEntity e = ACTIVE.get(p.getUUID());
        if (e == null || !e.isRemoved()) return e;
        ACTIVE.remove(p.getUUID());
        return null;
    }

    /** Whether this player may open one now; one that is out already collapses instead. */
    private static boolean may(ServerPlayer p) {
        BlackHoleEntity old = out(p);
        if (old != null) {
            old.collapse();
            return false;
        }
        if (!AstralConfig.BH_ENABLED.get()) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.hole.disabled"), 0xFF9FB8);
            return false;
        }
        return !Pocket.inside(p) && !Dreams.inside(p) && Telekinesis.payFocus(p, (float) (double) AstralConfig.BH_COST.get());
    }

    private static BlackHoleEntity add(ServerPlayer p, Vec3 at, boolean blocks) {
        BlackHoleEntity e = BlackHoleEntity.of(p.serverLevel(), at, p, 240, 16.0F);
        e.takesBlocks = blocks;
        e.growth = Marvels.growth(p);
        ACTIVE.put(p.getUUID(), e);
        return e;
    }

    /** The hole key goes down: one begins between the caster's hands. (Sneaking, the key calls stars down: {@link Starfall}.) */
    static void begin(ServerPlayer p, boolean blocks) {
        if (!may(p)) return;
        BlackHoleEntity e = add(p, BlackHoleEntity.before(p), blocks);
        e.hold(p);
        p.serverLevel().addFreshEntity(e);
        p.serverLevel().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.PLAYERS, 1.0F, 0.5F);
    }

    /** The key comes up: it flies to where the caster looks. Or, if they would rather not, goes out. */
    static void loose(ServerPlayer p, boolean thrown) {
        BlackHoleEntity e = out(p);
        if (e == null || e.phase() != BlackHoleEntity.HELD) return;
        ServerLevel level = p.serverLevel();
        if (!thrown || e.level() != level) {
            e.fizzle((ServerLevel) e.level());
            return;
        }
        e.hurl(target(p, FAR, NOWHERE));
        Vec3 at = e.position();
        Marvels.sound(level, at, AstralSounds.QUASAR_IGNITE, 2.0 + 6.0 * e.charge(), 1.6 - 0.5 * e.charge());
        AstralManager.feedback(p, Component.translatable("message.asterian_astral.hole.black"), 0xC9B6FF);
    }

    /** Just short of what the caster looks at. */
    private static Vec3 target(ServerPlayer p, double range, double nowhere) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        // no further than things live and are seen: beyond that it would hang still, and out of everyone's sight
        range = Math.min(range, Math.max(24.0, p.server.getPlayerList().getViewDistance() * 16.0 - 20.0));
        for (double d = 16.0; d < range; d += 8.0) if (!p.serverLevel().isPositionEntityTicking(net.minecraft.core.BlockPos.containing(eye.add(look.scale(d))))) range = Math.max(8.0, d - 8.0);
        nowhere = Math.min(nowhere, range);
        BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        double d = hit.getType() == HitResult.Type.MISS ? nowhere : Mth.clamp(eye.distanceTo(hit.getLocation()) - 2.5, Math.min(4.0, eye.distanceTo(hit.getLocation())), range);
        return eye.add(look.scale(d));
    }

    /** By command: one charged like this (0..1) opens at once where the caster looks. */
    static void open(ServerPlayer p, float charge, boolean blocks) {
        if (!may(p)) return;
        ServerLevel level = p.serverLevel();
        Vec3 at = target(p, 64.0, 34.0);
        BlackHoleEntity e = add(p, at, blocks);
        e.charge(p, charge);
        level.addFreshEntity(e);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.0F, 0.5F);
        Fx.send(level, Fx.HOLE_OPEN, at.x, at.y, at.z, 0.0F);
    }

    /** What skill and charge make of one: it reaches further, lasts longer and crushes harder. */
    static void shape(BlackHoleEntity e, ServerPlayer p, float c) {
        double grow = Skill.growth(p);
        boolean feeds = e.takesBlocks && Ruin.allowed() && AstralConfig.BH_TEAR_BLOCKS.get() && Tune.HOLE_RADIUS.get() > 1.0;
        int life = (int) Math.round(Math.max(Tune.HOLE_SECONDS.get(), feeds ? 0.0 : AstralConfig.BH_SECONDS.get()) * 20.0 * (0.4 + 0.85 * c) * grow * SkillTree.times(p, SkillTree.Star.HOLD, 1.4));
        e.shape(life, (float) (AstralConfig.BH_RADIUS.get() * (0.6 + 1.6 * c) * grow * SkillTree.times(p, SkillTree.Star.CRUSH, 1.25)),
                Skill.power(p) * (0.5F + 1.5F * c) * (float) SkillTree.times(p, SkillTree.Star.CRUSH, 2.0));
    }

    /** The caster changed their mind about blocks while their hole is out. */
    static void takeBlocks(ServerPlayer p, boolean blocks) {
        BlackHoleEntity e = ACTIVE.get(p.getUUID());
        if (e != null) e.takesBlocks = blocks;
    }

    static void forget(ServerPlayer p) {
        ACTIVE.remove(p.getUUID());
    }
}

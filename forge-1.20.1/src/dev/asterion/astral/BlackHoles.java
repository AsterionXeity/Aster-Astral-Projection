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

/** Casting holes: one per player at a time, thrown out along the look, paid for from telekinetic focus. */
public final class BlackHoles {
    private static final Map<UUID, BlackHoleEntity> ACTIVE = new HashMap<>();

    private BlackHoles() {}

    /** The hole key: a black hole (a white one sneaking); pressed while one is out, that one collapses. */
    static void cast(ServerPlayer p, boolean white, boolean blocks) {
        BlackHoleEntity old = ACTIVE.get(p.getUUID());
        if (old != null && !old.isRemoved()) {
            old.collapse();
            return;
        }
        ACTIVE.remove(p.getUUID());
        if (!AstralConfig.BH_ENABLED.get()) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.hole.disabled"), 0xFF9FB8);
            return;
        }
        if (Pocket.inside(p) || Dreams.inside(p)) return;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(20.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        double d = hit.getType() == HitResult.Type.MISS ? 12.0 : Mth.clamp(eye.distanceTo(hit.getLocation()) - 2.5, 4.0, 17.5);
        Vec3 at = eye.add(look.scale(d));
        if (!Telekinesis.payFocus(p, (float) (double) AstralConfig.BH_COST.get())) return;
        ServerLevel level = p.serverLevel();
        // skill makes a hole reach further, last longer and crush harder
        double grow = Skill.growth(p);
        int life = (int) Math.round(AstralConfig.BH_SECONDS.get() * 20.0 * grow * SkillTree.times(p, SkillTree.Star.HOLD, 1.4));
        BlackHoleEntity e = BlackHoleEntity.of(level, at, p, white, life, (float) (AstralConfig.BH_RADIUS.get() * grow * SkillTree.times(p, SkillTree.Star.CRUSH, 1.25)));
        e.power = Skill.power(p) * (float) SkillTree.times(p, SkillTree.Star.CRUSH, 2.0);
        e.takesBlocks = blocks;
        level.addFreshEntity(e);
        ACTIVE.put(p.getUUID(), e);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.0F, white ? 1.5F : 0.5F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.PLAYERS, 1.0F, white ? 1.6F : 0.5F);
        AstralManager.feedback(p, Component.translatable(white ? "message.asterian_astral.hole.white" : "message.asterian_astral.hole.black"), 0xC9B6FF);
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

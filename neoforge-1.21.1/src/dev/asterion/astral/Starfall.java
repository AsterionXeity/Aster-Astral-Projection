package dev.asterion.astral;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Calling a constellation down: one per player at a time, on the ground where they look, paid for from telekinetic focus. */
public final class Starfall {
    private static final Map<UUID, StarfallEntity> ACTIVE = new HashMap<>();

    private Starfall() {}

    /** The hole key, sneaking. */
    static void cast(ServerPlayer p) {
        StarfallEntity old = ACTIVE.get(p.getUUID());
        if (old != null && !old.isRemoved()) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.star.busy"), 0xC9B6FF);
            return;
        }
        ACTIVE.remove(p.getUUID());
        if (!AstralConfig.STAR_ENABLED.get()) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.star.disabled"), 0xFF9FB8);
            return;
        }
        if (Pocket.inside(p) || Dreams.inside(p)) return;
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(48.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        // where the look meets the world, or a way out along it; then the ground under that
        Vec3 aim = hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(20.0)) : hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.4));
        BlockHitResult down = level.clip(new ClipContext(aim.add(0, 0.5, 0), aim.add(0, -40.0, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 at = down.getType() == HitResult.Type.MISS ? aim : down.getLocation();
        if (!Telekinesis.payFocus(p, (float) (double) AstralConfig.STAR_COST.get())) return;
        // skill sends more stars, over a wider circle, striking harder
        double grow = Skill.growth(p);
        int stars = Mth.clamp((int) Math.round(AstralConfig.STAR_COUNT.get() * Math.min(2.0, grow)), 3, 48);
        float radius = (float) (AstralConfig.STAR_RADIUS.get() * Math.min(1.6, Math.sqrt(grow)));
        // the sky opens well overhead; under a roof, as high as the roof
        BlockHitResult up = level.clip(new ClipContext(at.add(0, 1.0, 0), at.add(0, 34.0, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        float height = up.getType() == HitResult.Type.MISS ? 32.0F : (float) Mth.clamp(up.getLocation().y - at.y - 0.4, 7.0, 32.0);
        StarfallEntity e = StarfallEntity.of(level, at, p, radius, height, stars);
        e.power = Skill.power(p) * (float) SkillTree.times(p, SkillTree.Star.CRUSH, 1.5);
        level.addFreshEntity(e);
        ACTIVE.put(p.getUUID(), e);
        AstralManager.feedback(p, Component.translatable("message.asterian_astral.star.call"), 0xC9B6FF);
    }

    static void forget(ServerPlayer p) {
        ACTIVE.remove(p.getUUID());
    }
}

package dev.asterion.astral;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Casting gravity fields, one at a time: the first press sets one where you look, pulling up (down if sneaking); each
 * press after that turns its pull the way you are looking then; sneaking lets it go.
 */
public final class GravityShift {
    private static final double RANGE = 28.0;
    private static final Map<UUID, GravityFieldEntity> ACTIVE = new HashMap<>();

    static void cast(ServerPlayer p, boolean sneak) {
        ServerLevel level = p.serverLevel();
        GravityFieldEntity old = ACTIVE.get(p.getUUID());
        if (old != null && !old.isRemoved()) {
            if (sneak) {
                old.collapse();
                ACTIVE.remove(p.getUUID());
                return;
            }
            if (old.level() == level) {
                Vec3 l = p.getLookAngle();
                old.turn(Direction.getNearest(l.x, l.y, l.z));
                level.playSound(null, old.getX(), old.getY(), old.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2F, 0.7F);
                Powers.say(p, "gravity." + old.direction().getName(), Powers.NORMAL);
                return;
            }
            old.collapse();
        }
        ACTIVE.remove(p.getUUID());
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(RANGE));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 at = hit.getLocation().add(0, 1.0, 0);
        if (!Telekinesis.payFocus(p, 35.0F)) return;
        double grow = Skill.growth(p);
        float radius = (float) (7.0 * grow * SkillTree.times(p, SkillTree.Star.WELL, 1.3));
        int life = (int) Math.round(12 * 20 * grow * SkillTree.times(p, SkillTree.Star.HOLD, 1.4));
        GravityFieldEntity e = GravityFieldEntity.of(level, at, p, radius, life, sneak ? Direction.DOWN : Direction.UP);
        level.addFreshEntity(e);
        ACTIVE.put(p.getUUID(), e);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.4F, 0.7F);
        Powers.say(p, "gravity." + e.direction().getName(), Powers.NORMAL);
    }

    static void forget(ServerPlayer p) {
        GravityFieldEntity e = ACTIVE.remove(p.getUUID());
        if (e != null && !e.isRemoved()) e.discard();
    }

    static void clear() {
        ACTIVE.clear();
    }

    private GravityShift() {}
}

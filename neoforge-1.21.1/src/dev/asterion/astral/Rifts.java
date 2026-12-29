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
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Opening rift gates: one press opens the first, the next opens the second and joins them, a third (or sneaking) closes both. */
public final class Rifts {
    private static final double RANGE = 20.0;

    private static final class Pair {
        RiftEntity a, b;
    }

    private static final Map<UUID, Pair> PAIRS = new HashMap<>();

    static void cast(ServerPlayer p, boolean sneak) {
        Pair pair = PAIRS.get(p.getUUID());
        if (pair != null && (pair.a.isRemoved() || (pair.b != null && pair.b.isRemoved()))) {
            close(p, true);
            pair = null;
        }
        if (pair != null && (sneak || pair.b != null)) {
            close(p, false);
            Powers.say(p, "rift.closed", Powers.NORMAL);
            return;
        }
        if (sneak) return;
        ServerLevel level = p.serverLevel();
        if (!Telekinesis.payFocus(p, SkillTree.has(p, SkillTree.Star.ECHO) ? 10.0F : 20.0F)) return;
        double[] at = spot(p, level);
        RiftEntity gate = RiftEntity.of(level, at[0], at[1], at[2], (float) at[3]);
        level.addFreshEntity(gate);
        level.playSound(null, at[0], at[1], at[2], AstralSounds.RIFT_OPEN, SoundSource.PLAYERS, 1.0F, pair == null ? 1.0F : 1.12F);
        Fx.send(level, Fx.TK_SHATTER, at[0], at[1] + RiftEntity.HALF_H, at[2], 0.0F);
        if (pair == null) {
            pair = new Pair();
            pair.a = gate;
            PAIRS.put(p.getUUID(), pair);
            gate.expireIn(20 * 120);
            Powers.say(p, "rift.first", Powers.NORMAL);
            return;
        }
        pair.b = gate;
        int life = (int) Math.round(20 * 90 * Skill.growth(p) * SkillTree.times(p, SkillTree.Star.GATES, 2.0));
        pair.a.join(gate, life);
        gate.join(pair.a, life);
        Powers.say(p, "rift.joined", Powers.NORMAL);
    }

    /** Where a gate goes: against the wall you look at, standing on the floor you look at, or in the air ahead. x, y, z, yaw. */
    private static double[] spot(ServerPlayer p, ServerLevel level) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        float yaw = p.getYRot() + 180.0F; // it faces you
        Vec3 at;
        double y;
        if (hit.getType() == HitResult.Type.MISS || hit.isInside()) {
            at = eye.add(look.scale(5.0));
            y = at.y - RiftEntity.HALF_H;
        } else {
            at = hit.getLocation();
            Direction f = hit.getDirection();
            if (f.getAxis().isHorizontal()) {
                yaw = f.toYRot();
                at = at.add(f.getStepX() * 0.3, 0, f.getStepZ() * 0.3);
                y = at.y - RiftEntity.HALF_H;
            } else {
                y = f == Direction.UP ? at.y : at.y - RiftEntity.HALF_H * 2.0 - 0.05;
            }
        }
        // not sunk into the floor
        Vec3 mid = new Vec3(at.x, y + RiftEntity.HALF_H, at.z);
        BlockHitResult floor = level.clip(new ClipContext(mid, mid.add(0, -RiftEntity.HALF_H, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (floor.getType() != HitResult.Type.MISS && !floor.isInside()) y = floor.getLocation().y;
        return new double[] {at.x, y, at.z, yaw};
    }

    static void close(ServerPlayer p, boolean quiet) {
        Pair pair = PAIRS.remove(p.getUUID());
        if (pair == null) return;
        for (RiftEntity e : new RiftEntity[] {pair.a, pair.b}) {
            if (e == null || e.isRemoved()) continue;
            if (quiet) e.discard();
            else e.collapse();
        }
    }

    static void clear() {
        PAIRS.clear();
        RiftEntity.clear();
    }

    private Rifts() {}
}

package dev.asterion.astral;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** The astral double: a press leaves one where you stand, the next presses trade places with it, sneaking lets it go. */
public final class Doubles {
    private static final Map<UUID, AstralDoubleEntity> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> SWAPPED = new HashMap<>();

    static boolean is(ServerPlayer p, AstralDoubleEntity e) {
        return ACTIVE.get(p.getUUID()) == e;
    }

    static void cast(ServerPlayer p, boolean sneak) {
        AstralDoubleEntity old = ACTIVE.get(p.getUUID());
        if (old != null && old.isRemoved()) {
            ACTIVE.remove(p.getUUID());
            old = null;
        }
        if (old != null) {
            if (sneak) {
                end(p, false);
                Powers.say(p, "double.dismissed", Powers.NORMAL);
            } else {
                swap(p, old);
            }
            return;
        }
        if (sneak) return;
        if (AstralManager.isAstral(p)) {
            Powers.say(p, "double.spirit", Powers.WARN);
            return;
        }
        if (!Telekinesis.payFocus(p, 25.0F)) return;
        ServerLevel level = p.serverLevel();
        AstralDoubleEntity e = AstralEntities.DOUBLE.get().create(level);
        if (e == null) return;
        e.copyFrom(p);
        e.setItemSlot(EquipmentSlot.MAINHAND, p.getMainHandItem().copy());
        e.setItemSlot(EquipmentSlot.OFFHAND, p.getOffhandItem().copy());
        e.setCustomName(Component.translatable("entity.asterian_astral.astral_double.named", p.getDisplayName()));
        double more = SkillTree.times(p, SkillTree.Star.MIRROR, 1.5);
        e.prepare((int) Math.round(25 * 20 * Skill.growth(p) * more), (float) (20.0 * Skill.power(p) * more));
        ACTIVE.put(p.getUUID(), e);
        level.addFreshEntity(e);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.PLAYERS, 1.0F, 1.2F);
        Fx.send(level, Fx.PROJECT_OUT, p.getX(), p.getY(), p.getZ(), 0.0F);
        Powers.say(p, "double.made", Powers.NORMAL);
    }

    private static void swap(ServerPlayer p, AstralDoubleEntity e) {
        ServerLevel level = p.serverLevel();
        if (e.level() != level || AstralManager.isAstral(p)) {
            Powers.say(p, "double.far", Powers.WARN);
            return;
        }
        long now = level.getGameTime();
        Long last = SWAPPED.get(p.getUUID());
        if (last != null && now >= last && now - last < 15) return;
        if (!SkillTree.has(p, SkillTree.Star.ECHO) && !Telekinesis.payFocus(p, 8.0F)) return;
        SWAPPED.put(p.getUUID(), now);
        Vec3 a = p.position(), b = e.position();
        float yaw = p.getYRot();
        p.stopRiding();
        p.teleportTo(level, b.x, b.y, b.z, yaw, p.getXRot());
        p.resetFallDistance();
        e.moveTo(a.x, a.y, a.z, yaw, 0.0F);
        for (Vec3 at : new Vec3[] {a, b}) {
            Fx.send(level, Fx.TP_LINGER, at.x, at.y, at.z, 0.0F);
            Fx.send(level, Fx.TK_PULL, at.x, at.y + 1.0, at.z, 0.0F);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.9F, 1.3F);
        }
    }

    /** The double a creature should go for instead of this player, if one stands near enough. */
    static AstralDoubleEntity decoyFor(LivingEntity hunter, ServerPlayer p) {
        AstralDoubleEntity e = ACTIVE.get(p.getUUID());
        if (e == null || e.isRemoved() || e.level() != hunter.level()) return null;
        return e.distanceToSqr(hunter) < AstralDoubleEntity.DRAW * AstralDoubleEntity.DRAW ? e : null;
    }

    static void tick(ServerPlayer p) {
        AstralDoubleEntity e = ACTIVE.get(p.getUUID());
        if (e != null && e.isRemoved()) ACTIVE.remove(p.getUUID());
    }

    static void end(ServerPlayer p, boolean quiet) {
        SWAPPED.remove(p.getUUID());
        AstralDoubleEntity e = ACTIVE.remove(p.getUUID());
        if (e == null || e.isRemoved()) return;
        if (!quiet && e.level() instanceof ServerLevel sl) {
            Fx.send(sl, Fx.TK_SHATTER, e.getX(), e.getY() + 1.0, e.getZ(), 0.0F);
            sl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.0F, 1.1F);
        }
        e.discard();
    }

    static void clear() {
        ACTIVE.clear();
        SWAPPED.clear();
    }

    private Doubles() {}
}

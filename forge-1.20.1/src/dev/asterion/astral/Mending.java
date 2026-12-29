package dev.asterion.astral;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Star mending: a thread of light from you to the friend (or your pet) you look at, or wound about yourself, healing
 * half a heart at a time for focus, until they are whole, out of reach, your focus is gone, or you let it go.
 */
public final class Mending {
    private static final double REACH = 14.0;
    private static final Map<UUID, UUID> ACTIVE = new HashMap<>();

    static void toggle(ServerPlayer p, boolean self) {
        if (ACTIVE.containsKey(p.getUUID())) {
            stop(p);
            return;
        }
        LivingEntity t = self ? p : target(p);
        if (t.getHealth() >= t.getMaxHealth()) {
            if (t == p) Powers.say(p, "mend.whole", Powers.NORMAL);
            else Powers.say(p, "mend.whole_other", Powers.NORMAL, t.getDisplayName());
            return;
        }
        if (!Telekinesis.payFocus(p, 3.0F)) return;
        ACTIVE.put(p.getUUID(), t.getUUID());
        show(p, t.getId());
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.4F);
        if (t == p) Powers.say(p, "mend.self", Powers.NORMAL);
        else Powers.say(p, "mend.other", Powers.NORMAL, t.getDisplayName());
        if (t instanceof ServerPlayer o && o != p) Powers.say(o, "mend.by", Powers.NORMAL, p.getDisplayName());
    }

    /** The friend nearest your line of sight, or yourself. */
    private static LivingEntity target(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity best = p;
        double bestMiss = 1.0;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(REACH), e -> friend(p, e))) {
            Vec3 d = e.getBoundingBox().getCenter().subtract(eye);
            double t = d.dot(look);
            if (t <= 0.0 || t > REACH) continue;
            double miss = d.subtract(look.scale(t)).length() / (0.8 + e.getBbWidth() * 0.5 + t * 0.04);
            if (miss < bestMiss && p.hasLineOfSight(e)) {
                bestMiss = miss;
                best = e;
            }
        }
        return best;
    }

    private static boolean friend(ServerPlayer p, LivingEntity e) {
        if (e == p || !e.isAlive() || e.isSpectator() || AstralRegistry.intangible(e)) return false;
        return e instanceof Player || (e instanceof OwnableEntity pet && p.getUUID().equals(pet.getOwnerUUID()));
    }

    static void tick(ServerPlayer p) {
        UUID id = ACTIVE.get(p.getUUID());
        if (id == null) return;
        ServerLevel level = p.serverLevel();
        if (!(level.getEntity(id) instanceof LivingEntity t) || !t.isAlive() || !p.isAlive() || t.distanceTo(p) > REACH + 6.0) {
            stop(p);
            return;
        }
        if (p.tickCount % 10 != 0) return;
        if (!Telekinesis.payFocus(p, 3.0F)) {
            stop(p);
            return;
        }
        t.heal((float) (Skill.power(p) * SkillTree.times(p, SkillTree.Star.MENDER, 1.5)));
        show(p, t.getId()); // again now and then, for whoever has just come into view
        if (p.tickCount % 20 == 0) {
            level.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5F, 1.2F + t.getHealth() / t.getMaxHealth() * 0.6F);
        }
        if (t.getHealth() >= t.getMaxHealth()) {
            Fx.send(level, Fx.TK_FLIGHT, t.getX(), t.getY(), t.getZ(), 0.0F);
            stop(p);
        }
    }

    private static void show(ServerPlayer p, int target) {
        AstralNetwork.sendTrackingAndSelf(p, new AstralNetwork.MendPayload(p.getId(), target));
    }

    static void stop(ServerPlayer p) {
        if (ACTIVE.remove(p.getUUID()) != null) show(p, -1);
    }

    static void clear() {
        ACTIVE.clear();
    }

    private Mending() {}
}

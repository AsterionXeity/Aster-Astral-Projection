package dev.asterion.astral;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;

/** A glowing likeness of its maker, standing where they left it. Creatures go for it instead of them until it breaks. */
public class AstralDoubleEntity extends AstralBodyEntity {
    static final double DRAW = 24.0;
    private int life = 500;

    public AstralDoubleEntity(EntityType<? extends AstralDoubleEntity> type, Level level) {
        super(type, level);
    }

    void prepare(int life, float health) {
        this.life = life;
        if (getAttribute(Attributes.MAX_HEALTH) != null) getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        setHealth(health);
    }

    @Override
    protected void ambientParticles() {
        if (random.nextInt(3) == 0) Fx.local(Fx.TK_HOLD, getX(), getY() + 0.9, getZ(), 1.4F);
    }

    private ServerPlayer maker() {
        return getOwnerId().map(id -> getServer().getPlayerList().getPlayer(id)).orElse(null);
    }

    /** Every half second on the server: draws in whatever is near, and turns to face the closest of them. */
    @Override
    protected void check() {
        ServerPlayer owner = maker();
        if (owner == null || !Doubles.is(owner, this)) {
            discard();
            return;
        }
        if (tickCount >= life) {
            Doubles.end(owner, false);
            Powers.say(owner, "double.faded", Powers.NORMAL);
            return;
        }
        Mob nearest = null;
        for (Mob m : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(DRAW), Mob::isAlive)) {
            LivingEntity t = m.getTarget();
            if (t == owner || (t == null && m instanceof Enemy && m.hasLineOfSight(this))) m.setTarget(this);
            if (m.getTarget() == this && (nearest == null || m.distanceToSqr(this) < nearest.distanceToSqr(this))) nearest = m;
        }
        if (nearest != null) {
            float yaw = (float) Math.toDegrees(Mth.atan2(nearest.getZ() - getZ(), nearest.getX() - getX())) - 90.0F;
            setYRot(yaw);
            yBodyRot = yHeadRot = yaw;
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || amount <= 0.0F || invulnerableTime > 10) return false;
        ServerPlayer owner = maker();
        if (source.getEntity() != null && source.getEntity() == owner) return false;
        invulnerableTime = 20;
        level().broadcastDamageEvent(this, source);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 1.0F, 1.2F);
        Fx.send((ServerLevel) level(), Fx.TK_SETTLE, getX(), getY() + 1.0, getZ(), 0.0F);
        // never all the way to nothing: that would start the ordinary death, and it breaks instead
        setHealth(Math.max(0.1F, getHealth() - amount));
        if (getHealth() <= 0.1F) {
            if (owner != null && Doubles.is(owner, this)) {
                Doubles.end(owner, false);
                Powers.say(owner, "double.broken", Powers.WARN);
            } else {
                discard();
            }
        }
        return true;
    }
}

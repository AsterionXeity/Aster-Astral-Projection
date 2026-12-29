package dev.asterion.astral;

import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A ball of space where down is another way. Its caster and their pets keep their feet; not saved with the world. */
public class GravityFieldEntity extends Entity {
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(GravityFieldEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> WAY = SynchedEntityData.defineId(GravityFieldEntity.class, EntityDataSerializers.INT);
    private static final int GROW = 15, FADE = 15;

    private UUID owner;
    private float radius = 7.0F;
    private int life = 240;
    /** Client: the radius last tick and this one. */
    public float sizeO, sizeNow;

    public GravityFieldEntity(EntityType<? extends GravityFieldEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static GravityFieldEntity of(ServerLevel level, Vec3 at, ServerPlayer owner, float radius, int life, Direction way) {
        GravityFieldEntity e = new GravityFieldEntity(AstralEntities.GRAVITY_FIELD.get(), level);
        e.setPos(at.x, at.y, at.z);
        e.owner = owner.getUUID();
        e.radius = radius;
        e.life = life;
        e.turn(way);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SIZE, 0.0F);
        builder.define(WAY, Direction.UP.get3DDataValue());
    }

    public float size() {
        return entityData.get(SIZE);
    }

    public Direction direction() {
        return Direction.from3DDataValue(entityData.get(WAY));
    }

    void turn(Direction way) {
        entityData.set(WAY, way.get3DDataValue());
    }

    void collapse() {
        life = Math.min(life, tickCount + FADE);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            sizeO = sizeNow;
            sizeNow = size();
            return;
        }
        ServerLevel sl = (ServerLevel) level();
        if (tickCount >= life) {
            discard();
            return;
        }
        float k = Math.min(1.0F, tickCount / (float) GROW) * Math.min(1.0F, (life - tickCount) / (float) FADE);
        entityData.set(SIZE, radius * k);
        pull(sl, radius * k);
        if (tickCount % 40 == 1) sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.2F, 0.8F);
        if (tickCount == life - FADE) sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.2F, 1.0F);
    }

    private boolean affects(Entity e, ServerPlayer o) {
        if (e == o || e.isSpectator() || !e.isAlive() || AstralRegistry.intangible(e) || e instanceof AstralBodyEntity) return false;
        if (owner != null && e instanceof OwnableEntity pet && owner.equals(pet.getOwnerUUID())) return false;
        if (e instanceof Player p) {
            if (p.isCreative() || !AstralConfig.BH_AFFECTS_PLAYERS.get()) return false;
            if (o != null && !o.canHarmPlayer(p)) return false;
        }
        return e instanceof LivingEntity || e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof Projectile
                || e instanceof FallingBlockEntity || e instanceof PrimedTnt || e instanceof HoleDebrisEntity;
    }

    private void pull(ServerLevel sl, float r) {
        if (r < 0.5F) return;
        ServerPlayer o = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        Direction way = direction();
        Vec3 dir = new Vec3(way.getStepX(), way.getStepY(), way.getStepZ());
        for (Entity e : sl.getEntities(this, getBoundingBox().inflate(r), e -> affects(e, o))) {
            if (e.getBoundingBox().getCenter().distanceToSqr(position()) > r * r) continue;
            double own = e instanceof LivingEntity ? 0.08 : 0.04; // the weight it already has
            Vec3 v = e.getDeltaMovement().scale(0.92);
            // sideways things float a little as they go, or the ground would hold them; down, they are pinned
            v = way == Direction.DOWN ? v.add(0, -0.25, 0) : v.add(dir.scale(0.09)).add(0, way == Direction.UP ? own : own * 1.05, 0);
            e.setDeltaMovement(v);
            e.hasImpulse = true;
            e.hurtMarked = true;
        }
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 128.0 * 128.0;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

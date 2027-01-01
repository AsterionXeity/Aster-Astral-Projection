package dev.asterion.astral;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A block held by the mind. It circles its owner, flies when thrown (shattering on whatever it hits), or drifts to
 * a spot and settles there as a real block. Left without an owner it falls back to the ground as a falling block.
 */
public class TelekineticBlockEntity extends Entity {
    public static final byte ORBIT = 0, THROWN = 1, PLACING = 2, HELD = 3;

    private static final EntityDataAccessor<BlockState> BLOCK = SynchedEntityData.defineId(TelekineticBlockEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(TelekineticBlockEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(TelekineticBlockEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> SLOT = SynchedEntityData.defineId(TelekineticBlockEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> TARGET = SynchedEntityData.defineId(TelekineticBlockEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Float> DIST = SynchedEntityData.defineId(TelekineticBlockEntity.class, EntityDataSerializers.FLOAT);

    private UUID ownerUuid;
    private Direction face = Direction.UP;
    private int life;
    // client: the orbit position eases toward its slot, relative to the owner, so blocks glide in from where they were torn loose
    private Vec3 shownOff;
    private float shownAt;

    public TelekineticBlockEntity(EntityType<? extends TelekineticBlockEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BLOCK, Blocks.STONE.defaultBlockState());
        builder.define(OWNER, -1);
        builder.define(MODE, ORBIT);
        builder.define(SLOT, 0);
        builder.define(TARGET, BlockPos.ZERO);
        builder.define(DIST, 4.0F);
    }

    void setup(ServerPlayer owner, BlockState state, Vec3 at) {
        ownerUuid = owner.getUUID();
        entityData.set(OWNER, owner.getId());
        entityData.set(BLOCK, state);
        moveTo(at.x, at.y, at.z);
    }

    public BlockState getBlockState() {
        return entityData.get(BLOCK);
    }

    public byte getMode() {
        return entityData.get(MODE);
    }

    public int slot() {
        return entityData.get(SLOT) & 0xFF;
    }

    public int count() {
        return entityData.get(SLOT) >> 8;
    }

    void setSlot(int slot, int count) {
        entityData.set(SLOT, slot | count << 8);
    }

    public UUID ownerUuid() {
        return ownerUuid;
    }

    BlockPos target() {
        return entityData.get(TARGET);
    }

    Direction face() {
        return face;
    }

    /** The owning player as this side knows it (by entity id, which both sides share). */
    public Entity owner() {
        int id = entityData.get(OWNER);
        return id < 0 ? null : level().getEntity(id);
    }

    private ServerPlayer ownerPlayer() {
        if (ownerUuid == null || !(level() instanceof ServerLevel sl)) return null;
        Player p = sl.getPlayerByUUID(ownerUuid);
        if (!(p instanceof ServerPlayer sp)) return null;
        if (entityData.get(OWNER) != sp.getId()) entityData.set(OWNER, sp.getId());
        return sp;
    }

    /** Held in the owner's grip, this far in front of their eyes. */
    void hold(float distance) {
        entityData.set(DIST, distance);
        entityData.set(MODE, HELD);
        life = 0;
    }

    void setHoldDistance(float distance) {
        entityData.set(DIST, distance);
    }

    void toOrbit() {
        entityData.set(MODE, ORBIT);
        life = 0;
    }

    void launch(Vec3 v) {
        entityData.set(MODE, THROWN);
        setDeltaMovement(v);
        hasImpulse = true;
        life = 0;
    }

    void sendTo(BlockPos pos, Direction face) {
        this.face = face;
        entityData.set(TARGET, pos);
        entityData.set(MODE, PLACING);
        life = 0;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        // no super.tick(): a block held by the mind ignores fire, water, portals and gravity
        life++;
        if (getY() < level().getMinBuildHeight() - 64) {
            discard();
            return;
        }
        byte mode = getMode();
        if (level().isClientSide) {
            if (mode == THROWN) ballistic();
            else if (mode == PLACING) glide();
            return;
        }
        switch (mode) {
            case ORBIT -> {
                ServerPlayer p = ownerPlayer();
                if (p == null || !p.isAlive() || p.level() != level() || !Telekinesis.holds(p, this)) {
                    if (life > 20 || p == null) dropAsFalling();
                    return;
                }
                Vec3 at = p.position().add(Telekinesis.orbitOffset(slot(), count(), level().getGameTime()));
                setPos(at.x, at.y, at.z);
            }
            case HELD -> {
                ServerPlayer p = ownerPlayer();
                if (p == null || !p.isAlive() || p.level() != level() || !Telekinesis.isHolding(p, this)) {
                    dropAsFalling();
                    return;
                }
                Vec3 at = Telekinesis.holdPoint(p, 1.0F, entityData.get(DIST)).subtract(0, 0.5, 0);
                setPos(at.x, at.y, at.z);
            }
            case PLACING -> {
                if (Vec3.atBottomCenterOf(target()).distanceTo(position()) < 0.3 || life > 30) Telekinesis.finishPlace(this, ownerPlayer());
                else glide();
            }
            case THROWN -> thrownTick();
            default -> discard();
        }
    }

    private void glide() {
        Vec3 d = Vec3.atBottomCenterOf(target()).subtract(position());
        double len = d.length();
        if (len < 1.0E-3) return;
        Vec3 step = d.scale(Math.min(1.0, Math.max(0.35, len * 0.35) / len));
        setPos(getX() + step.x, getY() + step.y, getZ() + step.z);
    }

    private void ballistic() {
        Vec3 v = getDeltaMovement();
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        setDeltaMovement(v.scale(0.99).add(0, -0.03, 0));
    }

    private void thrownTick() {
        Vec3 v = getDeltaMovement();
        Vec3 from = position().add(0, 0.5, 0);
        Vec3 to = from.add(v);
        HitResult wall = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level(), this, from, to, getBoundingBox().expandTowards(v).inflate(1.0), this::canHit);
        if (hit != null) {
            impact(hit.getEntity().getBoundingBox().getCenter(), hit.getEntity());
            return;
        }
        if (wall.getType() != HitResult.Type.MISS) {
            impact(wall.getLocation(), null);
            return;
        }
        ballistic();
        if (life > 100) shatter();
    }

    private boolean canHit(Entity e) {
        if (!e.isPickable() || e.isSpectator() || e instanceof TelekineticBlockEntity || AstralRegistry.intangible(e)) return false;
        if (ownerUuid == null) return true;
        if (e.getUUID().equals(ownerUuid)) return false;
        return !(e instanceof AstralBodyEntity b && b.getOwnerId().map(ownerUuid::equals).orElse(false));
    }

    private void impact(Vec3 at, Entity direct) {
        ServerLevel level = (ServerLevel) level();
        BlockState state = getBlockState();
        Entity owner = ownerPlayer();
        float hardness = Math.max(0.0F, state.getDestroySpeed(level, BlockPos.containing(at)));
        float dmg = (float) (AstralConfig.TK_THROW_DAMAGE.get() + Math.min(hardness, 10.0F) * 0.4F);
        if (owner instanceof ServerPlayer sp) dmg *= Skill.power(sp) * (float) (SkillTree.times(sp, SkillTree.Star.FORCE, 1.2) * SkillTree.times(sp, SkillTree.Star.MIGHT, 1.3)); // a trained mind throws harder
        DamageSource src = level.damageSources().thrown(this, owner == null ? this : owner);
        Vec3 dir = getDeltaMovement().normalize();
        if (direct != null) {
            direct.hurt(src, dmg);
            if (direct instanceof LivingEntity le) le.knockback(0.6, -dir.x, -dir.z);
        }
        for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(1.6), e -> e != direct && e != owner && canHit(e))) {
            le.hurt(src, dmg * 0.5F);
            Vec3 away = le.position().subtract(at).multiply(1, 0, 1);
            if (away.lengthSqr() > 1.0E-4) {
                away = away.normalize();
                le.knockback(0.4, -away.x, -away.z);
            }
        }
        level.levelEvent(2001, BlockPos.containing(at), Block.getId(state));
        Fx.send(level, Fx.TK_SHATTER, at.x, at.y, at.z, 0.0F);
        Marvels.crater(level, owner instanceof ServerPlayer sp ? sp : null, at, Tune.THROW_BLAST.get());
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.35F, 1.7F);
        discard();
    }

    /** Breaks apart in mid-air. */
    public void shatter() {
        if (!level().isClientSide) level().levelEvent(2001, blockPosition(), Block.getId(getBlockState()));
        discard();
    }

    /** Let go: falls back to the ground as an ordinary falling block (or drops as an item if there is no room). */
    public void dropAsFalling() {
        if (level().isClientSide || isRemoved()) return;
        ServerLevel level = (ServerLevel) level();
        BlockState state = getBlockState();
        BlockPos at = BlockPos.containing(getX(), getY() + 0.5, getZ());
        for (int i = 0; i < 4; i++, at = at.above()) {
            if (level.isInWorldBounds(at) && level.getBlockState(at).isAir()) {
                FallingBlockEntity.fall(level, at, state);
                discard();
                return;
            }
        }
        spawnAtLocation(state.getBlock());
        discard();
    }

    // ------------------------------------------------------------------ client: where it is drawn

    /**
     * Orbiting and held blocks are drawn from their owner's smoothed position and view, so they keep up with a flying
     * player and trail just behind the crosshair; they glide in from wherever they were.
     */
    public Vec3 visualPosition(float pt) {
        Vec3 own = getPosition(pt);
        byte mode = getMode();
        if ((mode != ORBIT && mode != HELD) || !(owner() instanceof Player p)) {
            shownOff = null;
            return own;
        }
        Vec3 base = p.getPosition(pt);
        Vec3 goal = mode == ORBIT
                ? Telekinesis.orbitOffset(slot(), count(), level().getGameTime() + pt)
                : Telekinesis.holdPoint(p, pt, entityData.get(DIST)).subtract(0, 0.5, 0).subtract(base);
        float now = tickCount + pt;
        if (shownOff == null) {
            shownOff = own.subtract(base);
            shownAt = now;
        }
        float dt = Mth.clamp(now - shownAt, 0.0F, 4.0F);
        shownAt = now;
        shownOff = shownOff.lerp(goal, 1.0 - Math.exp(-dt * (mode == HELD ? 0.6 : 0.35)));
        return base.add(shownOff);
    }

    // ------------------------------------------------------------------ misc

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distSq) {
        return distSq < 96 * 96;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("BlockState", Tag.TAG_COMPOUND)) entityData.set(BLOCK, NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK), tag.getCompound("BlockState")));
        if (tag.hasUUID("Owner")) ownerUuid = tag.getUUID("Owner");
        entityData.set(MODE, tag.getByte("Mode"));
        if (tag.contains("Target")) entityData.set(TARGET, BlockPos.of(tag.getLong("Target")));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("BlockState", NbtUtils.writeBlockState(getBlockState()));
        if (ownerUuid != null) tag.putUUID("Owner", ownerUuid);
        tag.putByte("Mode", getMode());
        tag.putLong("Target", target().asLong());
    }
}

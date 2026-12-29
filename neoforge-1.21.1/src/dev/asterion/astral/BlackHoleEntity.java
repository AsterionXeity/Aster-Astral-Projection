package dev.asterion.astral;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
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
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A black hole (or, cast sneaking, a white hole) hanging where it was thrown. The black one draws in creatures, loose
 * items, orbs, missiles and (if the world allows) the ground itself, swirling them round as they fall, and whatever
 * reaches its heart is gone: things vanish, creatures are crushed. It grows in, holds for its time and collapses,
 * swallowing what it still has. The white one does the opposite: it pushes everything away and takes its weight, so
 * it floats. Its caster, their body and their pets are never touched. Not saved: a world reloads without it.
 */
public class BlackHoleEntity extends Entity {
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> REACH = SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> WHITE = SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.BOOLEAN);

    public static final float BLACK_SIZE = 1.4F, WHITE_SIZE = 1.1F;
    public static final int GROW = 30, COLLAPSE = 30;

    private UUID owner;
    private int life = 240;
    private int tornAlive;
    /** The caster's skill: scales the crushing. */
    float power = 1.0F;
    /** The caster's choice: off, a black hole leaves blocks (falling ones too) alone. What it already tore loose still goes in. */
    boolean takesBlocks = true;
    /** Client: the horizon's size last tick and this tick, for smooth drawing. */
    public float sizeO, sizeNow;

    public BlackHoleEntity(EntityType<? extends BlackHoleEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static BlackHoleEntity of(ServerLevel level, Vec3 at, ServerPlayer owner, boolean white, int life, float reach) {
        BlackHoleEntity e = new BlackHoleEntity(AstralEntities.BLACK_HOLE.get(), level);
        e.setPos(at.x, at.y, at.z);
        e.owner = owner.getUUID();
        e.life = Math.max(GROW + COLLAPSE + 10, life);
        e.entityData.set(WHITE, white);
        e.entityData.set(REACH, reach);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SIZE, 0.0F);
        builder.define(REACH, 16.0F);
        builder.define(WHITE, false);
    }

    public float size() {
        return entityData.get(SIZE);
    }

    public float reach() {
        return entityData.get(REACH);
    }

    public boolean white() {
        return entityData.get(WHITE);
    }

    public float fullSize() {
        return white() ? WHITE_SIZE : BLACK_SIZE;
    }

    /** Cast again: it starts collapsing now. */
    void collapse() {
        life = Math.min(life, tickCount + COLLAPSE);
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
        int age = tickCount;
        if (age >= life) {
            finish(sl);
            discard();
            return;
        }
        float grow = Math.min(1.0F, age / (float) GROW);
        float ease = grow * grow * (3.0F - 2.0F * grow);
        float col = Math.max(0.0F, (age - (life - COLLAPSE)) / (float) COLLAPSE);
        entityData.set(SIZE, fullSize() * ease * (1.0F - col * col * 0.9F));
        double reach = reach() * (0.35 + 0.65 * ease);
        ServerPlayer o = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        pull(sl, o, reach, col);
        if (!white() && takesBlocks && o != null && o.level() == sl && AstralConfig.BH_TEAR_BLOCKS.get() && col < 0.5F) tear(sl, o, reach * 0.7 * ease);
        if (age % 40 == 1) {
            if (white()) sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.2F, 1.6F);
            else {
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.6F, 0.5F);
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.PORTAL_AMBIENT, SoundSource.PLAYERS, 0.8F, 0.5F);
            }
        }
        if (age == life - COLLAPSE) sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 2.0F, white() ? 1.4F : 0.6F);
    }

    /** Who and what it moves: never its caster, their body or their pets, nor spirits, nor creative players. */
    private boolean affects(Entity e, ServerPlayer o) {
        if (e == o || e instanceof BlackHoleEntity || e.isSpectator() || !e.isAlive()) return false;
        if (AstralRegistry.intangible(e) || e instanceof AstralBodyEntity || e instanceof TelekineticBlockEntity) return false;
        if (!takesBlocks && !white() && e instanceof FallingBlockEntity) return false;
        if (owner != null && e instanceof OwnableEntity pet && owner.equals(pet.getOwnerUUID())) return false;
        if (e instanceof Player p) {
            if (p.isCreative() || !AstralConfig.BH_AFFECTS_PLAYERS.get()) return false;
            if (o != null && !o.canHarmPlayer(p)) return false;
        }
        return e instanceof LivingEntity || e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof Projectile
                || e instanceof FallingBlockEntity || e instanceof PrimedTnt || e instanceof HoleDebrisEntity;
    }

    /** How much weight to take off it each tick to make it float (its own gravity). */
    private static double lift(Entity e) {
        if (e instanceof LivingEntity) return 0.08;
        if (e instanceof ItemEntity || e instanceof FallingBlockEntity || e instanceof PrimedTnt) return 0.04;
        if (e instanceof AbstractArrow) return 0.05;
        if (e instanceof Projectile || e instanceof ExperienceOrb) return 0.03;
        return 0.0;
    }

    private void pull(ServerLevel sl, ServerPlayer o, double reach, float col) {
        boolean white = white();
        Vec3 c = position();
        double core = size() * 1.25;
        for (Entity e : sl.getEntities(this, getBoundingBox().inflate(reach), e -> affects(e, o))) {
            Vec3 d = c.subtract(e.getBoundingBox().getCenter());
            double dist = d.length();
            if (dist > reach) continue;
            Vec3 n = dist < 1.0E-4 ? Vec3.ZERO : d.scale(1.0 / dist);
            double t = 1.0 - dist / reach;
            double light = e instanceof LivingEntity ? 1.0 : 1.6;
            Vec3 v = e.getDeltaMovement();
            if (!white) {
                if (dist < core + e.getBbWidth() * 0.5) {
                    swallow(sl, e, o, n, dist);
                    continue;
                }
                double a = (0.03 + 0.26 * t * t) * light * (1.0 + 2.5 * col);
                // round it goes as it falls in, the way the disc turns
                Vec3 swirl = new Vec3(-n.z, 0.0, n.x).scale(a * 0.45 * (1.0 - col));
                v = v.scale(0.92).add(n.scale(a)).add(swirl).add(0.0, lift(e) * Math.min(1.0, t * 1.5), 0.0);
            } else {
                double a = (0.05 + 0.22 * t * t) * light;
                v = v.scale(0.94).subtract(n.scale(a)).add(0.0, lift(e), 0.0);
                e.resetFallDistance();
            }
            e.setDeltaMovement(v);
            e.hasImpulse = true;
            e.hurtMarked = true;
            if (e instanceof HoleDebrisEntity hd) hd.held();
        }
    }

    /** At the heart: things are gone, creatures are held there and crushed. */
    private void swallow(ServerLevel sl, Entity e, ServerPlayer o, Vec3 n, double dist) {
        if (e instanceof LivingEntity le) {
            le.setDeltaMovement(n.scale(Math.min(dist, 0.25)));
            le.hurtMarked = true;
            float dmg = (float) (double) AstralConfig.BH_DAMAGE.get() * power;
            if (dmg > 0.0F) le.hurt(crush(sl, o), dmg);
            return;
        }
        if (sl.random.nextInt(4) == 0) sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.4F, 0.5F + sl.random.nextFloat() * 0.3F);
        e.discard();
    }

    private DamageSource crush(ServerLevel sl, ServerPlayer o) {
        return sl.damageSources().indirectMagic(this, o != null ? o : this);
    }

    /** Tears loose what the caster could break, nearer the heart more readily, harder blocks less; they fly in as debris. */
    private void tear(ServerLevel sl, ServerPlayer o, double r) {
        if (r < 1.5) return;
        if (tickCount % 20 == 0) tornAlive = sl.getEntitiesOfClass(HoleDebrisEntity.class, getBoundingBox().inflate(reach())).size();
        if (tornAlive > 120) return;
        double maxHard = AstralConfig.BH_MAX_HARDNESS.get();
        int budget = 3;
        for (int i = 0; i < 16 && budget > 0; i++) {
            Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
            if (dir.lengthSqr() < 1.0E-6) continue;
            Vec3 off = dir.normalize().scale(r * Math.pow(random.nextDouble(), 0.6));
            BlockPos pos = BlockPos.containing(position().add(off));
            BlockState st = sl.getBlockState(pos);
            if (st.isAir() || st.getBlock() instanceof LiquidBlock || st.hasBlockEntity()) continue;
            if (st.is(BlockTags.WITHER_IMMUNE) || st.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || st.hasProperty(BlockStateProperties.BED_PART)) continue;
            float hard = st.getDestroySpeed(sl, pos);
            if (hard < 0.0F || hard > maxHard) continue;
            double near = 1.0 - off.length() / r;
            if (random.nextDouble() > near * 2.5 / (1.0 + hard)) continue;
            if (!Telekinesis.mayDisturb(o, sl, pos, st)) continue;
            budget--;
            boolean flimsy = Telekinesis.flimsy(sl, pos, st);
            sl.setBlock(pos, st.getFluidState().createLegacyBlock(), 3);
            if (!flimsy) {
                sl.addFreshEntity(HoleDebrisEntity.of(sl, st, Vec3.atCenterOf(pos)));
                tornAlive++;
            }
            if (random.nextInt(3) == 0) sl.levelEvent(2001, pos, Block.getId(st));
        }
    }

    /** The last gulp: what is still close in goes with it. */
    private void finish(ServerLevel sl) {
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 2.0F, white() ? 1.2F : 0.5F);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.PLAYERS, 1.2F, white() ? 1.5F : 0.6F);
        Fx.send(sl, Fx.PROJECT_IN, getX(), getY() - 0.5, getZ(), 0.0F);
        if (white()) return;
        ServerPlayer o = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        double r = fullSize() * 2.5;
        for (Entity e : sl.getEntities(this, getBoundingBox().inflate(r), e -> affects(e, o))) {
            if (e.distanceToSqr(this) > r * r) continue;
            if (e instanceof LivingEntity le) {
                float dmg = (float) (double) AstralConfig.BH_DAMAGE.get() * power;
                if (dmg > 0.0F) le.hurt(crush(sl, o), dmg * 4.0F);
            } else {
                e.discard();
            }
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
        return d < 192.0 * 192.0;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

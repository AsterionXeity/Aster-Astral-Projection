package dev.asterion.astral;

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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A constellation called down on a place. A circle of power is drawn on the ground and the sky above it opens onto
 * the stars; a constellation forms there, and one after another its stars fall on the caster's enemies below. When
 * the last has fallen the constellation draws together into one great star, which comes down on the middle of the
 * circle and strikes everything hostile under it.
 * <p>
 * Stars are light: they pass through roofs and harm no block, no friend, no pet and no passer-by. Only what is an
 * enemy to the caster is struck: monsters, creatures that are after them or that they are fighting, and other players
 * where the server lets players fight. This entity sits at the middle of the circle and keeps the time; every client
 * draws the rest. Not saved: a world reloads without it.
 */
public class StarfallEntity extends Entity {
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(StarfallEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(StarfallEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> STARS = SynchedEntityData.defineId(StarfallEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SHAPE = SynchedEntityData.defineId(StarfallEntity.class, EntityDataSerializers.INT);

    /** Ticks: the calling before the first star, between stars, a star's fall, the gathering of the last, its fall, and the fading. */
    public static final int CALL = 36, GAP = 5, FALL = 11, GATHER = 22, GREAT_FALL = 7, LINGER = 120;
    /** How many constellations there are to choose from. */
    public static final int SHAPES = 5;
    /** How far from where a star lands it strikes. */
    private static final double BLAST = 3.2;

    private UUID owner;
    float power = 1.0F;
    private final List<double[]> landing = new ArrayList<>();
    private final Map<Integer, Integer> struck = new HashMap<>();

    public StarfallEntity(EntityType<? extends StarfallEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static StarfallEntity of(ServerLevel level, Vec3 at, ServerPlayer owner, float radius, float height, int stars) {
        StarfallEntity e = new StarfallEntity(AstralEntities.STARFALL.get(), level);
        e.setPos(at.x, at.y, at.z);
        e.owner = owner.getUUID();
        e.entityData.set(RADIUS, radius);
        e.entityData.set(HEIGHT, height);
        e.entityData.set(STARS, stars);
        e.entityData.set(SHAPE, level.random.nextInt(SHAPES));
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(RADIUS, 12.0F);
        builder.define(HEIGHT, 30.0F);
        builder.define(STARS, 9);
        builder.define(SHAPE, 0);
    }

    /** Client: the entity id of whoever called it, or 0 if that is not known. */
    public int callerId;

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getAddEntityPacket(net.minecraft.server.level.ServerEntity se) {
        ServerPlayer o = owner == null || level().getServer() == null ? null : level().getServer().getPlayerList().getPlayer(owner);
        return new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(this, se, o == null ? 0 : o.getId());
    }

    @Override
    public void recreateFromPacket(net.minecraft.network.protocol.game.ClientboundAddEntityPacket p) {
        super.recreateFromPacket(p);
        callerId = p.getData();
    }

    public float radius() {
        return entityData.get(RADIUS);
    }

    /** How high over the circle the sky opens. */
    public float height() {
        return entityData.get(HEIGHT);
    }

    public int stars() {
        return entityData.get(STARS);
    }

    public int shape() {
        return entityData.get(SHAPE);
    }

    /** The tick the constellation starts to draw together. */
    public int gatherAt() {
        return CALL + stars() * GAP + FALL;
    }

    /** The tick the great star starts to fall. */
    public int greatAt() {
        return gatherAt() + GATHER;
    }

    /** The tick it is all over. */
    public int endAt() {
        return greatAt() + GREAT_FALL + LINGER;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        ServerLevel sl = (ServerLevel) level();
        int age = tickCount;
        if (age >= endAt()) {
            discard();
            return;
        }
        ServerPlayer o = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        int n = stars();
        if (age <= greatAt() + GREAT_FALL) {
            // starbound: what is marked cannot simply walk out from under it
            for (LivingEntity e : foes(sl, o, position(), radius())) {
                Vec3 v = e.getDeltaMovement();
                e.setDeltaMovement(v.x * 0.55, v.y, v.z * 0.55);
                e.hurtMarked = true;
            }
        }
        if (age == 1) sl.playSound(null, getX(), getY(), getZ(), AstralSounds.STAR_CALL, SoundSource.PLAYERS, 4.0F, 1.0F);
        if (age >= CALL && age < CALL + n * GAP && (age - CALL) % GAP == 0) launch(sl, o, (age - CALL) / GAP);
        for (int i = landing.size() - 1; i >= 0; i--) {
            double[] l = landing.get(i);
            if (age < (int) l[0]) continue;
            landing.remove(i);
            strike(sl, o, new Vec3(l[1], l[2], l[3]), false);
        }
        if (age == gatherAt()) {
            Fx.send(sl, Fx.STAR_GATHER, getX(), getY(), getZ(), 0.0F);
            sl.playSound(null, getX(), getY(), getZ(), AstralSounds.STAR_GATHER, SoundSource.PLAYERS, 5.0F, 1.0F);
        }
        if (age == greatAt()) Fx.send(sl, Fx.STAR_GREAT, getX(), getY(), getZ(), 0.0F);
        if (age == greatAt() + GREAT_FALL) strike(sl, o, position(), true);
    }

    /** What the stars are for: never the caster, their body, double or pets, nor spirits, bystanders or the peaceful. */
    private boolean foe(Entity e, ServerPlayer o) {
        if (!(e instanceof LivingEntity le) || !le.isAlive() || e == o || e.isSpectator()) return false;
        if (AstralRegistry.intangible(e) || e instanceof AstralBodyEntity || e instanceof AstralDoubleEntity) return false;
        if (owner != null && e instanceof OwnableEntity pet && owner.equals(pet.getOwnerUUID())) return false;
        if (e instanceof Player p) {
            if (p.isCreative() || !AstralConfig.BH_AFFECTS_PLAYERS.get()) return false;
            return o != null && o.canHarmPlayer(p);
        }
        if (e instanceof Enemy) return true;
        if (o == null) return false;
        if (e instanceof Mob m && m.getTarget() == o) return true;
        return le.getLastHurtByMob() == o || o.getLastHurtMob() == le;
    }

    private List<LivingEntity> foes(ServerLevel sl, ServerPlayer o, Vec3 at, double r) {
        AABB box = new AABB(at.x - r, at.y - 8.0, at.z - r, at.x + r, at.y + 24.0, at.z + r);
        return sl.getEntitiesOfClass(LivingEntity.class, box, e -> {
            if (!foe(e, o)) return false;
            double dx = e.getX() - at.x, dz = e.getZ() - at.z;
            return dx * dx + dz * dz <= r * r;
        });
    }

    /** A star leaves the sky: for the enemy struck least so far, or, with none in reach, for somewhere in the circle. */
    private void launch(ServerLevel sl, ServerPlayer o, int index) {
        List<LivingEntity> foes = foes(sl, o, position(), radius());
        Vec3 at;
        if (!foes.isEmpty()) {
            LivingEntity pick = null;
            int least = Integer.MAX_VALUE;
            int skip = random.nextInt(foes.size());
            for (int i = 0; i < foes.size(); i++) {
                LivingEntity e = foes.get((i + skip) % foes.size());
                int hits = struck.getOrDefault(e.getId(), 0);
                if (hits < least) {
                    least = hits;
                    pick = e;
                }
            }
            struck.merge(pick.getId(), 1, Integer::sum);
            // where it will be when the star arrives, near enough
            Vec3 v = pick.getDeltaMovement();
            at = new Vec3(pick.getX() + Math.max(-1.5, Math.min(1.5, v.x * FALL * 0.4)), pick.getY(), pick.getZ() + Math.max(-1.5, Math.min(1.5, v.z * FALL * 0.4)));
        } else {
            double a = random.nextDouble() * Math.PI * 2, d = radius() * 0.85 * Math.sqrt(random.nextDouble());
            double x = getX() + Math.cos(a) * d, z = getZ() + Math.sin(a) * d;
            at = new Vec3(x, ground(sl, x, getY(), z), z);
        }
        landing.add(new double[] {tickCount + FALL, at.x, at.y, at.z});
        Fx.send(sl, Fx.STAR_FALL, at.x, at.y, at.z, index);
        sl.playSound(null, at.x, at.y + 6.0, at.z, AstralSounds.STAR_FALL, SoundSource.PLAYERS, 3.0F, 0.85F + random.nextFloat() * 0.4F);
    }

    /** The ground under a point of the circle (as near its own height as there is any). */
    private double ground(ServerLevel sl, double x, double y, double z) {
        BlockHitResult hit = sl.clip(new ClipContext(new Vec3(x, y + 6.0, z), new Vec3(x, y - 16.0, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS ? y : hit.getLocation().y;
    }

    /** A star lands: its enemies there are struck and thrown; the great one strikes the whole circle. */
    private void strike(ServerLevel sl, ServerPlayer o, Vec3 at, boolean great) {
        double r = great ? radius() * 0.9 : BLAST;
        float dmg = (float) (double) (great ? AstralConfig.STAR_FINAL_DAMAGE.get() : AstralConfig.STAR_DAMAGE.get()) * power;
        DamageSource src = sl.damageSources().indirectMagic(this, o != null ? o : this);
        for (LivingEntity e : foes(sl, o, at, r)) {
            if (Math.abs(e.getY() - at.y) > (great ? 16.0 : 5.0)) continue;
            double dx = e.getX() - at.x, dz = e.getZ() - at.z, d = Math.sqrt(dx * dx + dz * dz);
            float near = (float) (1.0 - 0.5 * Math.min(1.0, d / r));
            if (dmg > 0.0F) {
                e.invulnerableTime = 0; // every star counts, however fast they follow one another
                e.hurt(src, dmg * near);
            }
            double out = great ? 0.9 * near : 0.25;
            Vec3 n = d < 1.0E-3 ? Vec3.ZERO : new Vec3(dx / d, 0.0, dz / d);
            e.setDeltaMovement(e.getDeltaMovement().add(n.x * out, great ? 0.55 * near : 0.3, n.z * out));
            e.hurtMarked = true;
        }
        Marvels.crater(sl, o, great ? at : at.add(0, 0.5, 0), Tune.STRIKE_BLAST.get() * (great ? 3.0 : 1.0));
        if (great) {
            sl.playSound(null, at.x, at.y, at.z, AstralSounds.STAR_GREAT, SoundSource.PLAYERS, 8.0F, 1.0F);
            sl.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 4.0F, 0.55F);
        } else {
            sl.playSound(null, at.x, at.y, at.z, AstralSounds.STAR_IMPACT, SoundSource.PLAYERS, 4.0F, 0.9F + random.nextFloat() * 0.25F);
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
        return d < 256.0 * 256.0;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

package dev.asterion.astral;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One gate of a pair: an upright oval, {@link #HALF_W} by {@link #HALF_H} blocks each way from its middle, facing its
 * yaw. What crosses it, from either side, comes out of the front of the other, turned and moving as it went in. It
 * keeps its own chunk awake so the far gate is always there; not saved with the world.
 */
public class RiftEntity extends Entity {
    public static final double HALF_W = 1.05, HALF_H = 1.5;
    private static final EntityDataAccessor<Float> OPEN = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FACING = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> JOINED = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.BOOLEAN);
    /** Where the other gate stands and faces, while it is in the same world: what a client needs to look through this one. */
    private static final EntityDataAccessor<CompoundTag> FAR = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final TicketType<ChunkPos> TICKET = TicketType.create("asterian_astral_rift", Comparator.comparingLong(ChunkPos::toLong));
    private static final int CLOSING = 12;
    /** Just came through a gate: may not go straight back in (the time until which, on the overworld's clock). */
    private static final Map<UUID, Long> PASSED = new HashMap<>();

    private RiftEntity other;
    private int end = 20 * 120;
    private ChunkPos held;
    /** Where the things near the gate were last tick, to catch what crosses between ticks. */
    private Map<UUID, Vec3> last = new HashMap<>();
    /** Client: how far open, last tick and this one. */
    public float openO, openNow;

    public RiftEntity(EntityType<? extends RiftEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static RiftEntity of(ServerLevel level, double x, double y, double z, float yaw) {
        RiftEntity e = new RiftEntity(AstralEntities.RIFT.get(), level);
        e.setPos(x, y, z);
        e.entityData.set(FACING, Mth.wrapDegrees(yaw));
        return e;
    }

    static void clear() {
        PASSED.clear();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OPEN, 0.0F);
        builder.define(FACING, 0.0F);
        builder.define(JOINED, false);
        builder.define(FAR, new CompoundTag());
    }

    public float facing() {
        return entityData.get(FACING);
    }

    public boolean joined() {
        return entityData.get(JOINED);
    }

    void expireIn(int ticks) {
        end = tickCount + ticks;
    }

    void join(RiftEntity to, int life) {
        other = to;
        entityData.set(JOINED, true);
        CompoundTag far = new CompoundTag();
        if (to.level() == level()) {
            far.putDouble("x", to.getX());
            far.putDouble("y", to.getY() + HALF_H);
            far.putDouble("z", to.getZ());
            far.putFloat("yaw", to.facing());
            far.putInt("land", AstralConfig.RIFT_LAND.get());
        }
        entityData.set(FAR, far);
        expireIn(life);
    }

    void collapse() {
        end = Math.min(end, tickCount + CLOSING);
    }

    private Vec3 normal() {
        return normal(facing());
    }

    /** The way a gate of this yaw faces. */
    public static Vec3 normal(float yaw) {
        double y = Math.toRadians(yaw);
        return new Vec3(-Math.sin(y), 0, Math.cos(y));
    }

    public Vec3 middle() {
        return position().add(0, HALF_H, 0);
    }

    /** The middle of the other gate, or null while there is none in this world. */
    public Vec3 farMiddle() {
        CompoundTag far = entityData.get(FAR);
        return far.contains("x") ? new Vec3(far.getDouble("x"), far.getDouble("y"), far.getDouble("z")) : null;
    }

    public float farFacing() {
        return entityData.get(FAR).getFloat("yaw");
    }

    /** How many chunks around the other gate the server will show to whoever looks through this one; 0 if none. */
    public int farLand() {
        return entityData.get(FAR).getInt("land");
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            openO = openNow;
            openNow = entityData.get(OPEN);
            return;
        }
        ServerLevel sl = (ServerLevel) level();
        if (held == null) {
            held = new ChunkPos(blockPosition());
            sl.getChunkSource().addRegionTicket(TICKET, held, 3, held);
        }
        if (other != null && other.isRemoved()) collapse();
        if (tickCount >= end) {
            discard();
            return;
        }
        if (tickCount == end - CLOSING) sl.playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.0F, 0.6F);
        entityData.set(OPEN, Math.min(1.0F, tickCount / 14.0F) * Mth.clamp((end - tickCount) / (float) CLOSING, 0.0F, 1.0F));
        if (other != null && tickCount > 10 && !other.isRemoved() && tickCount < end - CLOSING) carry(sl);
        if (tickCount % 100 == 0) {
            long now = sl.getServer().overworld().getGameTime();
            PASSED.values().removeIf(t -> t < now);
        }
    }

    private boolean carries(Entity e, boolean sameWorld) {
        if (!e.isAlive() || e.isSpectator() || e.isPassenger() || e instanceof AstralBodyEntity) return false;
        if (!sameWorld && (e.isVehicle() || AstralRegistry.SERVER.containsKey(e.getUUID()))) return false; // a cord does not reach between worlds
        if (e instanceof TelekineticBlockEntity tb) return tb.getMode() == TelekineticBlockEntity.THROWN;
        return e instanceof LivingEntity || e instanceof ItemEntity || e instanceof Projectile || e instanceof ExperienceOrb
                || e instanceof FallingBlockEntity || e instanceof PrimedTnt || e instanceof AbstractMinecart || e instanceof Boat || e instanceof HoleDebrisEntity;
    }

    private void carry(ServerLevel sl) {
        Vec3 g = position().add(0, HALF_H, 0), n = normal(), side = new Vec3(n.z, 0, -n.x);
        boolean same = other.level() == sl;
        long now = sl.getServer().overworld().getGameTime();
        Map<UUID, Vec3> seen = new HashMap<>();
        for (Entity e : sl.getEntities(this, new AABB(g, g).inflate(7.0), e -> carries(e, same))) {
            Vec3 c = e.getBoundingBox().getCenter();
            Vec3 from = last.getOrDefault(e.getUUID(), c);
            seen.put(e.getUUID(), c);
            // things in flight are caught a tick early, before the wall behind the gate stops them
            Vec3 to = e instanceof LivingEntity ? c : c.add(e.getDeltaMovement());
            double d0 = from.subtract(g).dot(n), d1 = to.subtract(g).dot(n);
            boolean within = Math.abs(d1) < 0.25 && fits(to, g, side);
            boolean crossed = (d0 > 0) != (d1 > 0) && fits(from.lerp(to, d0 / (d0 - d1)), g, side);
            if (!within && !crossed) continue;
            Long until = PASSED.get(e.getUUID());
            if (until != null && until > now) {
                if (within) PASSED.put(e.getUUID(), now + 8); // still standing in the gate it came out of
                continue;
            }
            double into = Math.abs(d0) > 0.02 ? d0 : -e.getDeltaMovement().dot(n);
            if (send(sl, e, into >= 0.0, g, side, n)) {
                PASSED.put(e.getUUID(), now + 12);
                seen.remove(e.getUUID());
            }
        }
        last = seen;
    }

    /** Within the oval, with a little to spare at the rim. */
    private static boolean fits(Vec3 at, Vec3 g, Vec3 side) {
        Vec3 d = at.subtract(g);
        double x = d.dot(side) / (HALF_W + 0.1), y = d.y / (HALF_H + 0.25);
        return x * x + y * y <= 1.0;
    }

    /** Out of the other gate's front, keeping its height in the gate, its speed, and the way it faced against the gate. */
    private boolean send(ServerLevel sl, Entity e, boolean front, Vec3 g, Vec3 side, Vec3 n) {
        ServerLevel tl = (ServerLevel) other.level();
        Vec3 on = other.normal(), os = new Vec3(on.z, 0, -on.x), og = other.position().add(0, HALF_H, 0);
        Vec3 c = e.getBoundingBox().getCenter().subtract(g);
        Vec3 v = e.getDeltaMovement();
        // in by the front is out by the front: left and right change places, as when turning round
        double sgn = front ? -1.0 : 1.0;
        double lat = Mth.clamp(c.dot(side) * sgn, -0.5, 0.5);
        double out = 0.35 + e.getBbWidth() * 0.5;
        double feet = Mth.clamp(e.getY() - getY(), 0.0, HALF_H);
        Vec3 to = new Vec3(og.x, other.getY() + feet, og.z).add(on.scale(out)).add(os.scale(lat));
        if (e instanceof LivingEntity && !AstralRegistry.phases(e)) {
            Vec3 free = null;
            for (int i = 0; i <= 6 && free == null; i++) {
                Vec3 t = to.add(0, i * 0.25, 0);
                if (tl.noCollision(e, e.getBoundingBox().move(t.subtract(e.position())).deflate(1.0E-3))) free = t;
            }
            if (free == null) return false; // no room on the other side
            to = free;
        }
        double speed = Math.max(Math.abs(v.dot(n)), e instanceof LivingEntity ? 0.12 : 0.05);
        Vec3 nv = on.scale(speed).add(os.scale(v.dot(side) * sgn)).add(0, v.y, 0);
        float turn = other.facing() - facing() + (front ? 180.0F : 0.0F);
        Fx.send(sl, Fx.TK_PULL, g.x, g.y, g.z, 0.0F);
        sl.playSound(null, g.x, g.y, g.z, AstralSounds.RIFT_PASS, SoundSource.PLAYERS, 0.8F, 1.0F);
        e.setDeltaMovement(nv);
        e.resetFallDistance();
        float yaw = Mth.wrapDegrees(e.getYRot() + turn);
        if (e instanceof ServerPlayer p) {
            p.teleportTo(tl, to.x, to.y, to.z, yaw, p.getXRot());
            p.setDeltaMovement(nv);
        } else {
            // between worlds this makes a new copy there, which takes its movement along from the old one
            e.teleportTo(tl, to.x, to.y, to.z, Set.of(), yaw, e.getXRot());
        }
        e.hasImpulse = true;
        e.hurtMarked = true;
        Fx.send(tl, Fx.TK_PULL, og.x, og.y, og.z, 0.0F);
        tl.playSound(null, og.x, og.y, og.z, AstralSounds.RIFT_PASS, SoundSource.PLAYERS, 0.8F, 1.12F);
        return true;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (held != null && level() instanceof ServerLevel sl) {
            sl.getChunkSource().removeRegionTicket(TICKET, held, 3, held);
            held = null;
        }
        super.remove(reason);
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

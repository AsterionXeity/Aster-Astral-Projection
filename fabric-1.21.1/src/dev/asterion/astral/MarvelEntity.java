package dev.asterion.astral;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * One of the great things hung in the sky: a quasar, a star pulled down, the end of the world. It keeps the time and says
 * where it points; {@link Marvels} does what it does to the world, and every client draws it (client/Spectacle). Seen from
 * as far as entities are sent at all. Not saved: a world reloads without it.
 */
public class MarvelEntity extends Entity {
    public static final int QUASAR = 0, STAR = 1, END = 2;

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(MarvelEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(MarvelEntity.class, EntityDataSerializers.INT);
    /** The age (in ticks) at which the phase it is in began, and the age it is now, so that all who come later agree. */
    private static final EntityDataAccessor<Integer> SINCE = SynchedEntityData.defineId(MarvelEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> AGE = SynchedEntityData.defineId(MarvelEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(MarvelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> CHARGE = SynchedEntityData.defineId(MarvelEntity.class, EntityDataSerializers.FLOAT);
    /** Where it points, from where it is. */
    private static final EntityDataAccessor<Vector3f> AIM = SynchedEntityData.defineId(MarvelEntity.class, EntityDataSerializers.VECTOR3);

    UUID owner;
    float power = 1.0F, radius = 14.0F;
    int life = 480;
    Ruin.Job job;
    Vec3 mark = Vec3.ZERO, lastMark = Vec3.ZERO;
    int step;
    /** Stars on their way down: the tick each lands, where, and how large. */
    final java.util.List<double[]> falling = new java.util.ArrayList<>();

    /** Client: last tick's and this tick's place and aim, and the ages the phases began here. */
    public Vec3 aimO = new Vec3(0, -60, 0), aimNow = new Vec3(0, -60, 0);
    public float chargeO, chargeNow, sizeO, sizeNow;
    private int ageSent = -1, ageHere;

    public MarvelEntity(EntityType<? extends MarvelEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        noCulling = true;
    }

    static MarvelEntity of(ServerLevel level, int kind, Vec3 at, ServerPlayer owner, float size) {
        MarvelEntity e = new MarvelEntity(AstralEntities.MARVEL.get(), level);
        e.setPos(at.x, at.y, at.z);
        e.owner = owner == null ? null : owner.getUUID();
        e.entityData.set(KIND, kind);
        e.entityData.set(SIZE, size);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, 0);
        builder.define(PHASE, 0);
        builder.define(SINCE, 0);
        builder.define(AGE, 0);
        builder.define(SIZE, 1.0F);
        builder.define(CHARGE, 0.0F);
        builder.define(AIM, new Vector3f(0.0F, -60.0F, 0.0F));
    }

    public int kind() {
        return entityData.get(KIND);
    }

    public int phase() {
        return entityData.get(PHASE);
    }

    void phase(int p) {
        entityData.set(PHASE, p);
        entityData.set(SINCE, tickCount);
        step = 0;
    }

    /** Client: the entity id of whoever called it up, or 0 if that is not known. */
    public int callerId;

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getAddEntityPacket(net.minecraft.server.level.ServerEntity se) {
        ServerPlayer o = caster();
        return new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(this, se, o == null ? 0 : o.getId());
    }

    @Override
    public void recreateFromPacket(net.minecraft.network.protocol.game.ClientboundAddEntityPacket p) {
        super.recreateFromPacket(p);
        callerId = p.getData();
    }

    /** 0..1 while it gathers itself up, -1 once it has. */
    public float buildUp(float pt) {
        float t = inPhase() + pt;
        return switch (kind()) {
            case QUASAR -> phase() == 0 ? Math.min(1.0F, t / Marvels.Q_GATHER) : -1.0F;
            case STAR -> phase() == 0 ? 0.0F : phase() == 1 ? Math.min(1.0F, t / Marvels.S_CHARGE) : -1.0F;
            default -> phase() > 2 ? -1.0F : Math.min(1.0F, (age() + pt) / (Marvels.E_OMEN + Marvels.E_HOLE + Marvels.E_HUSH));
        };
    }

    /** Ticks this phase has gone on. */
    public int inPhase() {
        return (level().isClientSide ? ageHere : tickCount) - entityData.get(SINCE);
    }

    public int age() {
        return level().isClientSide ? ageHere : tickCount;
    }

    public float size() {
        return entityData.get(SIZE);
    }

    void size(float s) {
        entityData.set(SIZE, s);
    }

    public float charge() {
        return entityData.get(CHARGE);
    }

    void charge(float c) {
        entityData.set(CHARGE, c);
    }

    void aim(Vec3 at) {
        entityData.set(AIM, new Vector3f((float) (at.x - getX()), (float) (at.y - getY()), (float) (at.z - getZ())));
    }

    public Vec3 aim() {
        Vector3f a = entityData.get(AIM);
        return new Vec3(a.x(), a.y(), a.z());
    }

    ServerPlayer caster() {
        return owner == null || !(level() instanceof ServerLevel sl) ? null : sl.getServer().getPlayerList().getPlayer(owner);
    }

    DamageSource harm() {
        ServerPlayer o = caster();
        return level().damageSources().indirectMagic(this, o != null ? o : this);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            ageHere++;
            int sent = entityData.get(AGE);
            if (sent != ageSent) {
                if (ageSent < 0 || Math.abs(sent - ageHere) > 6) ageHere = sent;
                ageSent = sent;
            }
            aimO = aimNow;
            Vec3 to = aim();
            aimNow = tickCount <= 1 ? to : aimNow.add(to.subtract(aimNow).scale(0.45));
            if (tickCount <= 1) aimO = to;
            chargeO = chargeNow;
            chargeNow += (charge() - chargeNow) * 0.4F;
            sizeO = sizeNow;
            sizeNow = tickCount <= 1 ? size() : sizeNow + (size() - sizeNow) * 0.4F;
            if (tickCount <= 1) sizeO = sizeNow;
            return;
        }
        if (tickCount % 20 == 1) entityData.set(AGE, tickCount);
        Marvels.tick(this, (ServerLevel) level());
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
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

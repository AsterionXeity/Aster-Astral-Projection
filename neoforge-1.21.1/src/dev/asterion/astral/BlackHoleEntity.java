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
import net.minecraft.util.Mth;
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
 * A black hole hanging where it was thrown. It draws in creatures, loose items, orbs, missiles and (if the world
 * allows) the ground itself, swirling them round as they fall, and whatever reaches its heart is gone: things vanish,
 * creatures are crushed. It grows in, holds for its time and collapses, swallowing what it still has, and bursts.
 * Before that it is held: gathered between its caster's hands for as long as they hold its key, then thrown to where they
 * look, and the longer it was held the more of the land it eats.
 * Its caster, their body and their pets are never touched. Not saved: a world reloads without it.
 */
public class BlackHoleEntity extends Entity {
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> REACH = SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.FLOAT);

    /** How large it is when nothing pulls it in: it grows as it feeds. */
    private static final EntityDataAccessor<Float> FULL = SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.FLOAT);

    /** Open where it landed, held between its caster's hands, or on its way. */
    public static final int OPEN = 0, HELD = 1, THROWN = 2;
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.INT);
    /** 0..1: how long it was held. */
    private static final EntityDataAccessor<Float> CHARGE = SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.FLOAT);
    /** The entity that holds it. */
    private static final EntityDataAccessor<Integer> HOLDER = SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.INT);
    /** How far it will eat the land, in blocks. */
    private static final EntityDataAccessor<Float> BLAST = SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.FLOAT);

    public static final float BLACK_SIZE = 1.4F;
    public static final int GROW = 30, COLLAPSE = 30;
    /** Blocks it may climb at most to get clear of the land. */
    private static final double LIFT = 4.0;
    /** How wide its shadow is seen, in horizons. */
    private static final double SHADOW = 3.9;

    private UUID owner;
    private int life = 240;
    private int tornAlive;
    /** The caster's skill: scales the crushing. */
    float power = 1.0F;
    /** The caster's choice: off, a black hole leaves blocks (falling ones too) alone. What it already tore loose still goes in. */
    boolean takesBlocks = true;
    /** Client: the horizon's size last tick and this tick, for smooth drawing. */
    public float sizeO, sizeNow;
    /** The widest it has been. As it falls in on itself its edge draws together, but what was inside does not get out. */
    public float widest;
    public float chargeO, chargeNow;
    /** Client: the phase it was last seen in, ticks since it left the hands, and how far from its true place it is drawn then. */
    public int seenPhase = -1, sinceThrown = 99;
    public Vec3 fromHand = Vec3.ZERO;
    /** The age at which it opened. */
    private int since;
    private Vec3 goal = Vec3.ZERO;
    private int flown;
    private float thrownSize;

    public BlackHoleEntity(EntityType<? extends BlackHoleEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static BlackHoleEntity of(ServerLevel level, Vec3 at, ServerPlayer owner, int life, float reach) {
        BlackHoleEntity e = new BlackHoleEntity(AstralEntities.BLACK_HOLE.get(), level);
        e.setPos(at.x, at.y, at.z);
        e.owner = owner.getUUID();
        e.settle(level, at, owner);
        e.life = e.life0 = Math.max(GROW + COLLAPSE + 10, life);
        e.entityData.set(REACH, reach);
        return e;
    }

    /** From here on it stays at this place. */
    private void settle(ServerLevel level, Vec3 at, ServerPlayer owner) {
        root = at;
        wanted = at.y;
        if (owner != null) setYRot((float) Math.toDegrees(Math.atan2(-(owner.getX() - at.x), owner.getZ() - at.z)));
        yRotO = getYRot();
        open = level.canSeeSky(BlockPos.containing(at));
        since = tickCount;
    }

    /** How it will be for a charge of 0..1. */
    void charge(ServerPlayer p, float c) {
        entityData.set(CHARGE, c);
        scale = Mth.lerp(c, 0.2, Math.max(0.2, Tune.HOLE_CHARGED.get()));
        BlackHoles.shape(this, p, c);
        entityData.set(BLAST, (float) hunger());
    }

    void shape(int life, float reach, float power) {
        this.life = life0 = Math.max(GROW + COLLAPSE + 10, life);
        this.power = power;
        entityData.set(REACH, reach);
    }

    /** Begins it between the hands of {@code p}. */
    void hold(ServerPlayer p) {
        entityData.set(PHASE, HELD);
        entityData.set(HOLDER, p.getId());
        charge(p, 0.0F);
        entityData.set(SIZE, held(0.0F));
    }

    /** Lets it fly, to open at {@code to}. */
    void hurl(Vec3 to) {
        goal = to;
        thrownSize = 0.22F + 0.9F * charge();
        entityData.set(PHASE, THROWN);
    }

    public int phase() {
        return entityData.get(PHASE);
    }

    public float charge() {
        return entityData.get(CHARGE);
    }

    public int holder() {
        return entityData.get(HOLDER);
    }

    public float blast() {
        return entityData.get(BLAST);
    }

    /** Before someone's chest, out of the way of what they look at. */
    static Vec3 before(ServerPlayer p) {
        return p.getEyePosition().add(p.getLookAngle().scale(1.2)).add(0.0, -0.75, 0.0);
    }

    /** The size of its horizon between two hands. */
    public static float held(float charge) {
        return 0.016F + 0.066F * charge;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SIZE, 0.0F);
        builder.define(REACH, 16.0F);
        builder.define(FULL, BLACK_SIZE);
        builder.define(PHASE, OPEN);
        builder.define(CHARGE, 0.0F);
        builder.define(HOLDER, -1);
        builder.define(BLAST, 0.0F);
    }

    /** The way its jets go: up, leaning toward whoever called it and a little aside, so that they see its disc open before them. */
    public Vec3 axis() {
        double a = Math.toRadians(getYRot()), x = -Math.sin(a), z = Math.cos(a);
        return new Vec3(x * 0.40 + z * 0.24, 1.0, z * 0.40 - x * 0.24).normalize();
    }

    public float size() {
        return entityData.get(SIZE);
    }

    public float reach() {
        return entityData.get(REACH);
    }

    public float fullSize() {
        return entityData.get(FULL);
    }

    /** How far it eats the land in the end; 0 if it is to leave it alone. */
    private double hunger() {
        if (!takesBlocks || owner == null || !Ruin.allowed() || !AstralConfig.BH_TEAR_BLOCKS.get()) return 0.0;
        return Tune.HOLE_RADIUS.get() * growth * scale;
    }

    /** What its caster's level adds. */
    double growth = 1.0;
    /** What its charge makes of that. */
    private double scale = 1.0;
    private double eaten;
    /** How far it would have eaten by now if the land went as fast as it can swallow. */
    private double hungry;
    private Ruin.Job biting;
    private int life0 = 240;

    /** Where it was thrown: that is the land it eats, however high it has climbed since. */
    private Vec3 root = Vec3.ZERO;
    /** Under the open sky it climbs; in a cave it stays where it is. */
    private boolean open;
    private double wanted, climb;

    /** It keeps just clear of the land right under it: a few blocks up at most, and no higher once it has eaten that land. */
    private void rise(ServerLevel sl) {
        if (!open) return;
        double s = fullSize();
        if (tickCount % 5 == 1) {
            double top = Ruin.top(sl, getX(), getZ(), root.y);
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * i / 4.0;
                top = Math.max(top, Ruin.top(sl, getX() + Math.cos(a) * SHADOW * s, getZ() + Math.sin(a) * SHADOW * s, -4096.0));
            }
            wanted = Math.max(wanted, Math.min(top + SHADOW * s + 0.5, root.y + LIFT));
        }
        climb += (Mth.clamp((wanted - getY()) * 0.1, 0.0, 0.3) - climb) * 0.25;
        if (climb > 0.002) setPos(getX(), getY() + climb, getZ());
    }

    /** Cast again: it starts collapsing now. */
    void collapse() {
        if (phase() == OPEN) life = Math.min(life, tickCount - since + COLLAPSE);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            sizeO = sizeNow;
            sizeNow = size();
            widest = phase() == OPEN ? Math.max(widest, sizeNow) : sizeNow;
            chargeO = chargeNow;
            chargeNow += (charge() - chargeNow) * 0.5F;
            return;
        }
        ServerLevel sl = (ServerLevel) level();
        if (phase() != OPEN) {
            ServerPlayer o = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
            if (phase() == HELD) heldTick(sl, o);
            else thrownTick(sl, o);
            return;
        }
        int age = tickCount - since;
        if (age >= life) {
            finish(sl);
            discard();
            return;
        }
        float grow = Math.min(1.0F, age / (float) GROW);
        float ease = grow * grow * (3.0F - 2.0F * grow);
        float col = Math.max(0.0F, (age - (life - COLLAPSE)) / (float) COLLAPSE);
        // fed on the land it grows, and the more it grows the further it reaches
        double most = hunger();
        // it has had its fill before half its time is up, and hangs there at its largest for the rest
        double k = Mth.clamp((age - GROW) / (0.45 * Math.max(1, life0 - GROW - COLLAPSE)), 0.0, 1.0);
        double eats = most * (0.12 + 0.88 * Math.pow(k, 0.8));
        if (most > 1.0 && age > GROW && col <= 0.0F) {
            // as large as what it has eaten, but never so large that whoever threw it is inside; and it swells, it does not jump
            ServerPlayer by = sl.getServer().getPlayerList().getPlayer(owner);
            double room = by == null || by.level() != sl ? fullSize() : Math.max(BLACK_SIZE, by.getEyePosition().distanceTo(position()) * 0.5 / SHADOW);
            double want = Math.min(Math.max(BLACK_SIZE, Math.min(eats, most) / 9.0) * Tune.HOLE_SIZE.get(), Math.max(room, fullSize()));
            entityData.set(FULL, (float) (fullSize() + Mth.clamp(want - fullSize(), -0.2, 0.06 + fullSize() * 0.02)));
            hungry = eats;
            // each bite goes over all of it again, so one is finished before the next
            if (eats > eaten + Math.max(1.5, eaten * 0.06) && (biting == null || biting.done())) {
                eaten = eats;
                biting = Marvels.bite(sl, sl.getServer().getPlayerList().getPlayer(owner), root, eats);
            }
        }
        if (col <= 0.0F) rise(sl);
        entityData.set(SIZE, Math.max(thrownSize * (1.0F - ease), fullSize() * ease) * (1.0F - col * col * 0.9F));
        widest = Math.max(widest, size());
        double reach = Math.max(reach() * (0.35 + 0.65 * ease), eaten * 1.5);
        ServerPlayer o = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        pull(sl, o, reach, col);
        if (takesBlocks && o != null && o.level() == sl && AstralConfig.BH_TEAR_BLOCKS.get() && col < 0.5F) tear(sl, o, reach * 0.7 * ease);
        if (age % 40 == 1) {
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.6F, 0.5F);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.PORTAL_AMBIENT, SoundSource.PLAYERS, 0.8F, 0.5F);
        }
        if (age == life - COLLAPSE) sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 2.0F, 0.6F);
    }

    /** Between the hands: it gathers, goes wherever they go, and is gone if they are. */
    private void heldTick(ServerLevel sl, ServerPlayer o) {
        if (o == null || o.level() != sl || !o.isAlive() || o.isSpectator() || Pocket.inside(o) || Dreams.inside(o)) {
            fizzle(sl);
            return;
        }
        Vec3 at = before(o);
        setPos(at.x, at.y, at.z);
        float was = charge(), c = (float) Math.min(1.0, was + 1.0 / Math.max(1.0, Tune.HOLE_CHARGE.get() * 20.0));
        if (c != was) charge(o, c);
        entityData.set(SIZE, held(c));
        Telekinesis.busy(o);
        // a third, two thirds, all of it: each is heard
        for (int i = 1; i <= 3; i++) if (was < i / 3.0F - 1.0E-4F && c >= i / 3.0F - 1.0E-4F) {
            Marvels.sound(sl, at, i == 3 ? AstralSounds.QUASAR_IGNITE : AstralSounds.STAR_GREAT, 1.0 + i * 0.8, i == 3 ? 1.5 : 0.7 + 0.2 * i);
        }
    }

    /** Its caster let it go out. */
    void fizzle(ServerLevel sl) {
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0F, 1.4F);
        discard();
    }

    /** On its way, faster and faster, until it is there or something stops it. */
    private void thrownTick(ServerLevel sl, ServerPlayer o) {
        double speed = Math.min(7.0, 1.4 + 0.45 * flown++);
        Vec3 from = position(), d = goal.subtract(from);
        double left = d.length();
        boolean there = left <= speed;
        Vec3 to = there ? goal : from.add(d.scale(speed / left));
        net.minecraft.world.phys.BlockHitResult hit = sl.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
            to = hit.getLocation();
            there = true;
        }
        if (!there) for (Entity e : sl.getEntities(this, new net.minecraft.world.phys.AABB(from, to).inflate(1.0 + thrownSize), e -> e instanceof LivingEntity && affects(e, o))) {
            to = e.getBoundingBox().getCenter();
            there = true;
            break;
        }
        setPos(to.x, to.y, to.z);
        entityData.set(SIZE, Mth.lerp(Math.min(1.0F, flown / 8.0F), held(charge()), thrownSize));
        if (!there && flown < 200) return;
        settle(sl, to, o);
        entityData.set(PHASE, OPEN);
        sl.playSound(null, to.x, to.y, to.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.0F + 4.0F * charge(), 0.5F);
        Marvels.sound(sl, to, AstralSounds.QUASAR_COLLAPSE, 3.0 + 9.0 * charge(), 1.1 - 0.3 * charge());
        Fx.send(sl, Fx.HOLE_OPEN, to.x, to.y, to.z, 0.0F);
    }

    /** Who and what it moves: never its caster, their body or their pets, nor spirits, nor creative players. */
    private boolean affects(Entity e, ServerPlayer o) {
        if (e == o || e instanceof BlackHoleEntity || e.isSpectator() || !e.isAlive()) return false;
        if (AstralRegistry.intangible(e) || e instanceof AstralBodyEntity || e instanceof TelekineticBlockEntity) return false;
        if (!takesBlocks && e instanceof FallingBlockEntity) return false;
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
            // things are gone as soon as they pass into the blackness, creatures are held at its heart
            if (dist < (e instanceof LivingEntity ? core : Math.max(core, widest * (SHADOW - 0.3))) + e.getBbWidth() * 0.5) {
                swallow(sl, e, o, n, dist);
                continue;
            }
            double a = (0.03 + 0.26 * t * t) * light * (1.0 + 2.5 * col);
            // round it goes as it falls in, the way the disc turns
            Vec3 swirl = new Vec3(-n.z, 0.0, n.x).scale(a * 0.45 * (1.0 - col));
            v = v.scale(0.92).add(n.scale(a)).add(swirl).add(0.0, lift(e) * Math.min(1.0, t * 1.5), 0.0);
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
        // no further out than anyone is sent
        r = Math.min(r, sl.getServer().getPlayerList().getViewDistance() * 16.0);
        int budget = 3;
        for (int i = 0; i < 16 && budget > 0; i++) {
            Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
            if (dir.lengthSqr() < 1.0E-6) continue;
            Vec3 off = dir.normalize().scale(r * Math.pow(random.nextDouble(), 0.6));
            BlockPos pos = BlockPos.containing(position().add(off));
            if (!Marvels.there(sl, pos)) continue;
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
        sl.playSound(null, getX(), getY(), getZ(), AstralSounds.HOLE_BURST, SoundSource.PLAYERS, 6.0F, 1.0F);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 2.0F, 0.5F);
        Fx.send(sl, Fx.HOLE_COLLAPSE, getX(), getY(), getZ(), reach());
        ServerPlayer o = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        // the burst takes all that it had not got round to
        if (biting != null && !biting.done()) biting.stop();
        if (hungry > 4.0) Marvels.burst(sl, o, this, root, hungry * 1.2, (float) (double) AstralConfig.BH_DAMAGE.get() * power * 6.0F, position());
        double r = fullSize() * SHADOW, out = Math.max(r * 4.0, reach());
        for (Entity e : sl.getEntities(this, getBoundingBox().inflate(out), e -> affects(e, o))) {
            double far = Math.sqrt(e.distanceToSqr(this));
            if (far > out) continue;
            if (far > r) {
                // what was still going round it in the outer rings is flung away
                if (e instanceof HoleDebrisEntity hd) {
                    hd.setDeltaMovement(hd.position().subtract(position()).scale((1.6 + random.nextDouble()) / far).add(0.0, 0.35, 0.0));
                    hd.hurtMarked = true;
                    hd.held();
                }
                continue;
            }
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
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

package dev.asterion.astral;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.neoforge.network.PacketDistributor;

/** Server side of projection: sessions, the tether, returning, and keeping saved player data clean. */
public final class AstralManager {
    public enum Reason { MANUAL, TOUCH, TIMEOUT, TETHER, BODY_HURT, BODY_LOST, VOID, DIMENSION, GAMEMODE, COMMAND, KILL, LOGOUT, SHUTDOWN, DEATH }

    private static final String TAG = "asterian_astral";
    private static final int NORMAL = 0xC9B6FF;
    private static final int WARN = 0xFF9FB8;
    private static final TicketType<ChunkPos> BODY_TICKET = TicketType.create("asterian_astral_body", Comparator.comparingLong(ChunkPos::toLong));
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private static final class Session {
        final ResourceKey<Level> dim;
        /** Where the body is. It moves only while another spirit walks about in it. */
        Vec3 pos;
        float yRot;
        long start;
        final int duration;
        final boolean mayfly, flying, invulnerable;
        final float flySpeed;
        final UUID bodyId;
        ChunkPos chunk;
        /** Whose body this spirit is in, and which spirit is in this one's body. */
        UUID host, guest;
        /** Where the body stood before anyone slipped into it. */
        Vec3 home;
        /** This spirit's own looks, while it has those of the body it is in. */
        Looks.Own looks;
        boolean warned;
        boolean physical;
        /** On the etheric plane, between astral and physical. */
        boolean etheric;
        /** Set once the spirit has drifted clear of its body, so hovering inside it at the start does not count as touching. */
        boolean leftBody;
        /** 0..1: how close the nearest hostile creature is to the body. */
        float threat;
        /** Creative: no time limit and no tether range. */
        boolean unlimited;

        Session(ResourceKey<Level> dim, Vec3 pos, float yRot, long start, int duration, Abilities a, UUID bodyId) {
            this.dim = dim;
            this.pos = pos;
            this.yRot = yRot;
            this.start = start;
            this.duration = duration;
            this.mayfly = a.mayfly;
            this.flying = a.flying;
            this.invulnerable = a.invulnerable;
            this.flySpeed = a.getFlyingSpeed();
            this.bodyId = bodyId;
            this.chunk = new ChunkPos(net.minecraft.core.BlockPos.containing(pos));
        }

        int flags() {
            int f = 0;
            if (AstralConfig.PHASE.get() && !physical) f |= AstralRegistry.PHASE;
            if (physical) f |= AstralRegistry.PHYSICAL;
            if (etheric) f |= AstralRegistry.ETHERIC;
            if (host != null) f |= AstralRegistry.POSSESS;
            return f;
        }
    }

    public static boolean isAstral(ServerPlayer p) {
        return SESSIONS.containsKey(p.getUUID());
    }

    /** Projecting, and walking about in another's body. */
    public static boolean riding(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s != null && s.host != null;
    }

    /** Projecting and still on the astral plane: no touching the world, nothing touches you. */
    public static boolean isIntangible(Entity e) {
        if (!(e instanceof ServerPlayer p)) return false;
        Session s = SESSIONS.get(p.getUUID());
        return s != null && !s.physical;
    }

    /** Ticks a spirit must have been out before it may choose to return. */
    static int returnDelayTicks() {
        return (int) Math.round(AstralConfig.RETURN_DELAY.get() * 20.0);
    }

    /** Out long enough to choose to go back (forced returns ignore this). */
    public static boolean settled(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s != null && p.serverLevel().getGameTime() - s.start >= returnDelayTicks();
    }

    public static float bodyThreat(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null ? 0.0F : s.threat;
    }

    public static double distanceFromBody(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null ? 0 : p.position().distanceTo(s.pos);
    }

    // ------------------------------------------------------------------ leaving the body

    public static boolean tryProject(ServerPlayer p, boolean force) {
        if (isAstral(p)) return false;
        // just came back: slipping straight out again needs no meditation and no cooldown
        boolean quick = !force && data(p).getLong("reentryUntil") >= p.serverLevel().getGameTime();
        String why = null;
        if (p.isSpectator()) why = "spectator";
        else if (!p.isAlive()) why = "dead";
        else if (p.isPassenger()) why = "riding";
        else if (p.isSleeping()) why = "sleeping";
        else if (p.isFallFlying()) why = "gliding";
        else if (!force && (Telekinesis.isFlying(p) || Telekinesis.isGliding(p)) && !p.onGround()) why = "airborne";
        else if (!force && !quick && AstralConfig.REQUIRE_GROUND.get() && !p.onGround() && !p.getAbilities().flying && !p.isInWater()) why = "airborne";
        if (why != null) {
            feedback(p, Component.translatable("message.asterian_astral.cannot." + why), WARN);
            return false;
        }
        if (!force && !quick) {
            int cd = cooldownTicks(p);
            if (cd > 0) {
                feedback(p, Component.translatable("message.asterian_astral.cooldown", (cd + 19) / 20), WARN);
                return false;
            }
        }
        project(p);
        return true;
    }

    private static void project(ServerPlayer p) {
        Telekinesis.onProject(p);
        data(p).remove("reentryUntil");
        ServerLevel level = p.serverLevel();
        AstralBodyEntity body = AstralEntities.BODY.get().create(level);
        if (body == null) return;
        body.copyFrom(p);
        if (!level.addFreshEntity(body)) return;

        Session s = new Session(level.dimension(), p.position(), p.getYRot(), level.getGameTime(), (int) Math.round(AstralConfig.MAX_DURATION.get() * 20 * Skill.growth(p)
                * SkillTree.times(p, SkillTree.Star.LINGER, 1.3) * SkillTree.times(p, SkillTree.Star.UNBOUND, 1.5)), p.getAbilities(), body.getUUID());
        s.unlimited = unlimited(p);
        SESSIONS.put(p.getUUID(), s);
        AstralRegistry.SERVER.put(p.getUUID(), s.flags());
        save(p, s);
        level.getChunkSource().addRegionTicket(BODY_TICKET, s.chunk, 2, s.chunk);

        p.stopUsingItem();
        applyAbilities(p, s);
        p.setDeltaMovement(0, 0.32, 0);
        p.hurtMarked = true;
        p.resetFallDistance();

        burst(level, s.pos, true);
        sync(p);
        feedback(p, Component.translatable("message.asterian_astral.projected"), NORMAL);
    }

    private static void applyAbilities(ServerPlayer p, Session s) {
        Abilities a = p.getAbilities();
        a.mayfly = true;
        a.flying = true;
        a.invulnerable = true; // the spirit cannot be hurt on either plane; only the body it left can
        a.setFlyingSpeed((float) (double) AstralConfig.FLY_SPEED.get());
        p.onUpdateAbilities();
    }

    /** A player began or stopped gathering themselves to project: let everyone watching ease their model into or out of the pose. */
    public static void meditate(ServerPlayer p, boolean on) {
        if (isAstral(p) || p.isSpectator()) return;
        PacketDistributor.sendToPlayersTrackingEntity(p, new AstralNetwork.MeditatePayload(p.getUUID(), on));
    }

    // ------------------------------------------------------------------ while projecting

    public static void tick(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        if (s.host != null) {
            if (!ride(p, s)) stepOut(p, s, false);
        } else {
            Abilities a = p.getAbilities();
            if (!a.mayfly || !a.flying || !a.invulnerable) applyAbilities(p, s);
            // fire, water and frost cannot touch a spirit, on the physical plane too
            p.clearFire();
            p.setAirSupply(p.getMaxAirSupply());
            p.setTicksFrozen(0);
            p.resetFallDistance();
        }

        ServerLevel level = p.serverLevel();
        if (!level.dimension().equals(s.dim)) { returnToBody(p, Reason.DIMENSION); return; }
        if (p.getY() < level.getMinBuildHeight() - 32) { returnToBody(p, Reason.VOID); return; }

        boolean free = unlimited(p);
        if (free != s.unlimited) {
            // the game mode changed mid-projection: creative lifts the limits, leaving it starts them afresh
            s.unlimited = free;
            if (!free) {
                s.start = level.getGameTime();
                s.warned = false;
            }
            sync(p);
        }
        long elapsed = level.getGameTime() - s.start;
        if (s.duration > 0 && !s.unlimited) {
            long left = s.duration - elapsed;
            if (left <= 0) { returnToBody(p, Reason.TIMEOUT); return; }
            if (left <= 200 && !s.warned) {
                s.warned = true;
                feedback(p, Component.translatable("message.asterian_astral.thinning"), WARN);
            }
        }

        Entity body = level.getEntity(s.bodyId);
        if ((body == null || !body.isAlive()) && elapsed > 20) { returnToBody(p, Reason.BODY_LOST); return; }

        double dist = p.position().distanceTo(s.pos);
        if (!s.unlimited && dist > tether(p)) { returnToBody(p, Reason.TETHER); return; }
        if (dist > 2.5) s.leftBody = true;

        if (elapsed % 10 == 0) {
            float threat = 0.0F;
            if (body != null) {
                double r = Telekinesis.DANGER_RADIUS;
                for (Mob m : level.getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(r), m -> m instanceof Enemy && m.isAlive())) {
                    threat = Math.max(threat, (float) (1.0 - m.distanceTo(body) / r));
                }
            }
            s.threat = threat;
        }

        if (AstralConfig.TOUCH_RETURN.get() && s.host == null && s.leftBody && elapsed >= returnDelayTicks() && body != null && p.getBoundingBox().intersects(body.getBoundingBox().inflate(0.1))) {
            returnToBody(p, Reason.TOUCH);
        }
    }

    public static void togglePlane(ServerPlayer p) {
        togglePlane(p, p.isShiftKeyDown() ? -1 : 1);
    }

    /** Steps one plane along: +1 astral -> etheric -> physical -> astral, -1 the other way. */
    public static void togglePlane(ServerPlayer p, int step) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        if (s.host != null) {
            stepOut(p, s, false); // in another's body: rising out of it is the only shift there is
            return;
        }
        if (!AstralConfig.ALLOW_PLANE_SHIFT.get()) {
            feedback(p, Component.translatable("message.asterian_astral.plane.disabled"), WARN);
            return;
        }
        // astral -> etheric -> physical -> astral; the plane key with sneak steps the other way
        int plane = s.physical ? 2 : s.etheric ? 1 : 0;
        int next = Math.floorMod(plane + step, 3);
        if (next == 2 && !p.level().noCollision(p, p.getBoundingBox().deflate(1.0E-3))) {
            feedback(p, Component.translatable("message.asterian_astral.plane.blocked"), WARN);
            return;
        }
        s.physical = next == 2;
        s.etheric = next == 1;
        AstralRegistry.SERVER.put(p.getUUID(), s.flags());
        applyAbilities(p, s);
        ServerLevel level = p.serverLevel();
        Vec3 at = p.position();
        Fx.send(level, Fx.PLANE, at.x, at.y, at.z, next);
        level.playSound(null, at.x, at.y, at.z, next == 2 ? SoundEvents.BEACON_POWER_SELECT : SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, next == 2 ? 1.6F : next == 1 ? 1.2F : 0.8F);
        sync(p);
        String key = next == 2 ? "physical" : next == 1 ? "etheric" : "astral";
        feedback(p, Component.translatable("message.asterian_astral.plane." + key), next == 2 ? WARN : NORMAL);
    }

    /** On the etheric plane: may use blocks and pick things up, but not break, place or fight. */
    public static boolean isEtheric(Entity e) {
        if (!(e instanceof ServerPlayer p)) return false;
        Session s = SESSIONS.get(p.getUUID());
        return s != null && s.etheric;
    }

    // ------------------------------------------------------------------ returning

    public static void returnToBody(ServerPlayer p, Reason reason) {
        Session s = SESSIONS.get(p.getUUID());
        if (s != null && s.host != null) stepOut(p, s, true);
        if (s != null && s.guest != null) {
            // your body is yours: whoever was in it is out the moment you come back
            ServerPlayer g = p.server.getPlayerList().getPlayer(s.guest);
            Session gs = SESSIONS.get(s.guest);
            if (g != null && gs != null) {
                stepOut(g, gs, false);
                Powers.say(g, "possess.expelled", WARN);
            }
        }
        SESSIONS.remove(p.getUUID());
        AstralRegistry.SERVER.remove(p.getUUID());
        Pocket.leave(p, true);
        Dreams.leave(p, true);
        if (s == null) return;

        MinecraftServer server = p.server;
        ServerLevel bodyLevel = server.getLevel(s.dim);
        if (bodyLevel == null) bodyLevel = server.overworld();
        Entity body = bodyLevel.getEntity(s.bodyId);
        if (body != null) body.discard();
        bodyLevel.getChunkSource().removeRegionTicket(BODY_TICKET, s.chunk, 2, s.chunk);

        Abilities a = p.getAbilities();
        a.mayfly = s.mayfly;
        a.flying = s.flying;
        a.invulnerable = s.invulnerable;
        a.setFlyingSpeed(s.flySpeed);
        p.noPhysics = false;
        p.onUpdateAbilities();
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);

        boolean quiet = reason == Reason.LOGOUT || reason == Reason.SHUTDOWN || reason == Reason.DEATH;
        boolean moved = true;
        if (reason != Reason.DEATH) {
            if (quiet) {
                if (p.serverLevel() == bodyLevel) p.moveTo(s.pos.x, s.pos.y, s.pos.z, s.yRot, p.getXRot());
                else moved = false; // left for onLogin to finish
            } else {
                p.teleportTo(bodyLevel, s.pos.x, s.pos.y, s.pos.z, s.yRot, p.getXRot());
            }
        }

        CompoundTag tag = data(p);
        tag.putBoolean("active", !moved);
        tag.putLong("cooldownUntil", SkillTree.has(p, SkillTree.Star.UNBOUND) ? 0L : bodyLevel.getGameTime() + AstralConfig.COOLDOWN.get() * 20L);
        boolean mayReenter = reason != Reason.DEATH && reason != Reason.KILL && reason != Reason.LOGOUT && reason != Reason.SHUTDOWN
                && reason != Reason.GAMEMODE && reason != Reason.COMMAND && AstralConfig.REENTRY_WINDOW.get() > 0;
        if (mayReenter) tag.putLong("reentryUntil", bodyLevel.getGameTime() + Math.round(AstralConfig.REENTRY_WINDOW.get() * 20.0));
        else tag.remove("reentryUntil");

        if (reason == Reason.LOGOUT || reason == Reason.SHUTDOWN) return;
        sync(p);
        if (reason == Reason.DEATH) return;
        burst(bodyLevel, s.pos, false);
        if (reason == Reason.TETHER) {
            bodyLevel.playSound(null, s.pos.x, s.pos.y, s.pos.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.2F, 0.7F);
        }
        boolean warn = reason == Reason.TETHER || reason == Reason.BODY_HURT || reason == Reason.BODY_LOST || reason == Reason.VOID || reason == Reason.TIMEOUT;
        feedback(p, Component.translatable("message.asterian_astral.return." + reason.name().toLowerCase(java.util.Locale.ROOT)), warn ? WARN : NORMAL);
    }

    public static void onBodyHurt(AstralBodyEntity body, DamageSource source, float amount) {
        ServerPlayer owner = body.getOwnerId().map(id -> body.getServer().getPlayerList().getPlayer(id)).orElse(null);
        if (owner == null || !isAstral(owner)) {
            body.discard();
            return;
        }
        boolean bypass = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        returnToBody(owner, Reason.BODY_HURT);
        if (!bypass && amount > 0 && AstralConfig.DAMAGE_TRANSFERS.get()) owner.hurt(source, amount);
    }

    // ------------------------------------------------------------------ in another's body

    /** Slips a spirit into the empty body another spirit has left near it; already in one, back out of it. */
    static void possess(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) {
            Powers.say(p, "possess.body", WARN);
            return;
        }
        if (s.host != null) {
            stepOut(p, s, false);
            return;
        }
        ServerLevel level = p.serverLevel();
        double reach = 6.0 * SkillTree.times(p, SkillTree.Star.GUEST, 2.0);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        AstralBodyEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (AstralBodyEntity b : level.getEntitiesOfClass(AstralBodyEntity.class, p.getBoundingBox().inflate(reach))) {
            UUID id = b.getOwnerId().orElse(null);
            if (id == null || id.equals(p.getUUID()) || b instanceof AstralDoubleEntity || b.isWorn()) continue;
            Session o = SESSIONS.get(id);
            if (o == null || o.guest != null || !b.getUUID().equals(o.bodyId)) continue;
            Vec3 d = b.getBoundingBox().getCenter().subtract(eye);
            double dist = d.length();
            if (dist > reach) continue;
            double score = dist * (2.0 - d.normalize().dot(look)); // the one you look at, else the nearest
            if (score < bestScore) {
                bestScore = score;
                best = b;
            }
        }
        if (best == null) {
            Powers.say(p, "possess.nobody", WARN);
            return;
        }
        if (!Telekinesis.payFocus(p, 20.0F)) return;
        UUID hostId = best.getOwnerId().get();
        Session o = SESSIONS.get(hostId);
        s.host = hostId;
        o.guest = p.getUUID();
        o.home = o.pos;
        s.physical = true;
        s.etheric = false;
        AstralRegistry.SERVER.put(p.getUUID(), s.flags());
        best.setWorn(true);
        // flesh again: it walks, falls and can be hurt (the harm is the owner's)
        Abilities a = p.getAbilities();
        a.mayfly = s.mayfly;
        a.flying = false;
        a.invulnerable = s.invulnerable;
        a.setFlyingSpeed(s.flySpeed);
        p.noPhysics = false;
        p.onUpdateAbilities();
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        p.teleportTo(level, o.pos.x, o.pos.y, o.pos.z, o.yRot, 0.0F);
        Fx.send(level, Fx.POSSESS, o.pos.x, o.pos.y, o.pos.z, 0.0F);
        level.playSound(null, o.pos.x, o.pos.y, o.pos.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0F, 0.8F);
        level.playSound(null, o.pos.x, o.pos.y, o.pos.z, SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.2F, 0.5F);
        ServerPlayer owner = p.server.getPlayerList().getPlayer(hostId);
        if (owner != null) {
            Exchange.begin(p, owner);
            s.looks = Looks.lend(owner, p);
        }
        sync(p);
        if (owner != null) {
            sync(owner);
            Powers.say(owner, "possess.taken", WARN, p.getDisplayName());
            Powers.say(p, "possess.in", NORMAL, owner.getDisplayName());
        }
    }

    /** One tick in another's body: it goes where its guest goes. False when it is no longer there to be in. */
    private static boolean ride(ServerPlayer p, Session s) {
        ServerLevel level = p.serverLevel();
        Session o = SESSIONS.get(s.host);
        ServerPlayer owner = p.server.getPlayerList().getPlayer(s.host);
        if (o == null || owner == null || !p.getUUID().equals(o.guest) || !level.dimension().equals(o.dim) || !p.isAlive()) return false;
        if (!(level.getEntity(o.bodyId) instanceof AstralBodyEntity body)) return p.tickCount % 20 != 0; // its chunk may still be waking
        o.yRot = p.getYRot();
        place(level, o, body, p.position());
        if (p.tickCount % 2 == 0 && SkillTree.has(p, SkillTree.Star.GUEST)) s.start++; // a good guest's time runs at half pace
        if (p.tickCount % 20 == 0) {
            save(owner, o);
            sync(owner);
            sync(p);
        }
        return true;
    }

    private static void place(ServerLevel level, Session o, Entity body, Vec3 at) {
        o.pos = at;
        ChunkPos c = new ChunkPos(net.minecraft.core.BlockPos.containing(at));
        if (!c.equals(o.chunk)) {
            level.getChunkSource().addRegionTicket(BODY_TICKET, c, 2, c);
            level.getChunkSource().removeRegionTicket(BODY_TICKET, o.chunk, 2, o.chunk);
            o.chunk = c;
        }
        if (body == null) return;
        body.moveTo(at.x, at.y, at.z, o.yRot, 0.0F);
        body.setYBodyRot(o.yRot);
        body.setYHeadRot(o.yRot);
    }

    /** Out of the borrowed body, which is left standing on the ground there; a spirit again (or on the way home, if {@code leaving}). */
    private static void stepOut(ServerPlayer p, Session s, boolean leaving) {
        UUID hostId = s.host;
        Exchange.end(p);
        if (s.looks != null) Looks.wear(p, s.looks);
        s.looks = null;
        s.host = null;
        s.physical = false;
        s.etheric = false;
        Session o = SESSIONS.get(hostId);
        if (o != null && p.getUUID().equals(o.guest)) {
            o.guest = null;
            ServerLevel level = p.server.getLevel(o.dim);
            if (level != null) {
                Entity body = level.getEntity(o.bodyId);
                ServerPlayer mine = p.server.getPlayerList().getPlayer(hostId);
                if (body instanceof AstralBodyEntity b && mine != null) b.dress(mine); // their armour may have been changed
                Vec3 from = o.pos.add(0, 0.1, 0);
                var hit = level.clip(new net.minecraft.world.level.ClipContext(from, from.add(0, -48, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.ANY, p));
                boolean ground = hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS;
                place(level, o, body, ground ? hit.getLocation() : o.home != null ? o.home : o.pos); // never left hanging over the void
                if (body instanceof AstralBodyEntity b) b.setWorn(false);
            }
            ServerPlayer owner = p.server.getPlayerList().getPlayer(hostId);
            if (owner != null) {
                save(owner, o);
                sync(owner);
                Powers.say(owner, "possess.left", NORMAL);
            }
        }
        if (leaving) return;
        s.leftBody = true;
        AstralRegistry.SERVER.put(p.getUUID(), s.flags());
        applyAbilities(p, s);
        p.setDeltaMovement(0, 0.32, 0);
        p.hurtMarked = true;
        Fx.send(p.serverLevel(), Fx.PROJECT_OUT, p.getX(), p.getY(), p.getZ(), 0.0F);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.2F, 0.9F);
        sync(p);
        Powers.say(p, "possess.out", NORMAL);
    }

    /** A blow to a borrowed body lands on its owner, who is pulled back into it; the guest is thrown out unhurt. */
    static void hostHurt(ServerPlayer guest, DamageSource source, float amount) {
        Session s = SESSIONS.get(guest.getUUID());
        if (s == null || s.host == null || amount <= 0.0F) return;
        ServerPlayer owner = guest.server.getPlayerList().getPlayer(s.host);
        if (owner == null || !isAstral(owner)) {
            stepOut(guest, s, false);
            return;
        }
        returnToBody(owner, Reason.BODY_HURT);
        if (AstralConfig.DAMAGE_TRANSFERS.get()) owner.hurt(source, amount);
    }

    static void validateBody(AstralBodyEntity body) {
        UUID owner = body.getOwnerId().orElse(null);
        Session s = owner == null ? null : SESSIONS.get(owner);
        if (s == null || !body.getUUID().equals(s.bodyId)) body.discard();
    }

    // ------------------------------------------------------------------ lifecycle

    static void onLogin(ServerPlayer p) {
        CompoundTag t = data(p);
        if (!t.getBoolean("active")) return;
        t.putBoolean("active", false);
        Abilities a = p.getAbilities();
        a.mayfly = t.getBoolean("mayfly");
        a.flying = t.getBoolean("flying");
        a.invulnerable = t.getBoolean("invulnerable");
        if (t.contains("flySpeed")) a.setFlyingSpeed(t.getFloat("flySpeed"));
        p.onUpdateAbilities();
        ServerLevel level = null;
        ResourceLocation dim = ResourceLocation.tryParse(t.getString("dim"));
        if (dim != null) level = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (level == null) level = p.serverLevel();
        p.teleportTo(level, t.getDouble("x"), t.getDouble("y"), t.getDouble("z"), t.getFloat("yRot"), p.getXRot());
        feedback(p, Component.translatable("message.asterian_astral.woke"), NORMAL);
    }

    static void onLogout(ServerPlayer p) {
        if (!isAstral(p)) return;
        returnToBody(p, Reason.LOGOUT);
        Telekinesis.soften(p);
    }

    static void onDeath(ServerPlayer p) {
        if (isAstral(p)) returnToBody(p, Reason.DEATH);
    }

    static void shutdown(MinecraftServer server) {
        for (UUID id : new ArrayList<>(SESSIONS.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            returnToBody(p, Reason.SHUTDOWN);
            Telekinesis.soften(p);
        }
        SESSIONS.clear();
        Exchange.clear();
        AstralRegistry.SERVER.clear();
    }

    // ------------------------------------------------------------------ helpers

    /** Creative players project with no time limit and no tether range (config: creativeUnlimited). */
    private static boolean unlimited(ServerPlayer p) {
        return p.isCreative() && AstralConfig.CREATIVE_UNLIMITED.get();
    }

    public static int cooldownTicks(ServerPlayer p) {
        long until = data(p).getLong("cooldownUntil");
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, until - p.serverLevel().getGameTime()));
    }

    private static CompoundTag data(ServerPlayer p) {
        CompoundTag root = dev.asterion.astral.fabric.Kept.of(p);
        if (!root.contains(TAG, Tag.TAG_COMPOUND)) root.put(TAG, new CompoundTag());
        return root.getCompound(TAG);
    }

    private static void save(ServerPlayer p, Session s) {
        CompoundTag t = data(p);
        t.putBoolean("active", true);
        t.putString("dim", s.dim.location().toString());
        t.putDouble("x", s.pos.x);
        t.putDouble("y", s.pos.y);
        t.putDouble("z", s.pos.z);
        t.putFloat("yRot", s.yRot);
        t.putBoolean("mayfly", s.mayfly);
        t.putBoolean("flying", s.flying);
        t.putBoolean("invulnerable", s.invulnerable);
        t.putFloat("flySpeed", s.flySpeed);
    }

    /** How far the cord stretches: further as the astral skill grows. */
    static double tether(ServerPlayer p) {
        return AstralConfig.MAX_RANGE.get() * Skill.growth(p) * SkillTree.times(p, SkillTree.Star.CORD, 1.3) * SkillTree.times(p, SkillTree.Star.UNBOUND, 1.5);
    }

    static AstralNetwork.StatePayload stateOf(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return AstralNetwork.StatePayload.inactive(p.getUUID());
        Entity body = p.serverLevel().getEntity(s.bodyId);
        return new AstralNetwork.StatePayload(p.getUUID(), true, body == null ? -1 : body.getId(), s.pos.x, s.pos.y, s.pos.z,
                s.start, s.unlimited ? 0 : s.duration, returnDelayTicks(), s.unlimited ? 0.0F : (float) tether(p), (s.flags() & AstralRegistry.PHASE) != 0, s.physical, s.etheric,
                AstralConfig.VISIBLE_TO_MORTALS.get(), s.host, Exchange.on(p) ? -1 : vesselOf(s, p.serverLevel()));
    }

    /** The body this spirit is in, for the clients to dress it by (when it does not really wear that body's things). */
    private static int vesselOf(Session s, ServerLevel level) {
        Session o = s.host == null ? null : SESSIONS.get(s.host);
        Entity e = o == null ? null : level.getEntity(o.bodyId);
        return e == null ? -1 : e.getId();
    }

    static void sync(ServerPlayer p) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, stateOf(p));
    }

    /**
     * Brings a viewer up to date on a player coming into view, projecting or not: a viewer who was out of range when
     * the player went back into their body never heard it, and would otherwise keep drawing them as a hidden spirit.
     */
    static void sendTo(ServerPlayer viewer, ServerPlayer target) {
        PacketDistributor.sendToPlayer(viewer, stateOf(target));
    }

    private static void burst(ServerLevel level, Vec3 pos, boolean leaving) {
        double x = pos.x, y = pos.y, z = pos.z;
        Fx.send(level, leaving ? Fx.PROJECT_OUT : Fx.PROJECT_IN, x, y, z, 0.0F);
        if (leaving) {
            level.playSound(null, x, y, z, SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.4F, 0.7F);
            level.playSound(null, x, y, z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 0.6F);
        } else {
            level.playSound(null, x, y, z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0F, 1.3F);
            level.playSound(null, x, y, z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 1.1F);
        }
    }

    static void feedback(ServerPlayer p, MutableComponent msg, int color) {
        p.displayClientMessage(msg.withStyle(st -> st.withColor(TextColor.fromRgb(color))), true);
    }

    private AstralManager() {}
}

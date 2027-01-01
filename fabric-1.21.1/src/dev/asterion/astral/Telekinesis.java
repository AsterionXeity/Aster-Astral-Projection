package dev.asterion.astral;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import dev.asterion.astral.fabric.neoforge.common.Tags;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import dev.asterion.astral.fabric.neoforge.event.level.BlockEvent;

/**
 * Server side of telekinesis. Telekinesis mode is a toggle; while it is on the player grabs a block or creature with a
 * right click (and lets go with another), pushes and pulls it with the scroll wheel, throws with a left click and
 * places blocks with a sneaking right click. A sneaking press of the key charges a burst that tears up the blocks
 * around you into an orbit. The shield and telekinetic flight are toggles of their own. Everything but flight is paid for from a focus pool that refills
 * slowly on its own and quickly while you meditate (in the body). Spending focus trains your astral skill, which widens
 * the pool and strengthens the powers. Works in the body and on either plane while projecting.
 */
public final class Telekinesis {
    // actions from the client: every key is a toggle
    public static final int MODE = 0, GRAB = 1, THROW = 2, PLACE = 3, DISTANCE = 4, CHARGE = 5, SHIELD = 7, FLIGHT = 9, ESP = 11, HOLE = 13, MEDITATE = 15, TAKE = 17, HOLE_BLOCKS = 19, BOOK = 21, HOLE_THROW = 23;
    // state flags sent to clients
    public static final int F_SHIELD = 1, F_FLIGHT = 2, F_GRAB = 4, F_CHARGING = 8, F_HOLD_BLOCK = 16, F_CAST = 32, F_ACTIVE = 64, F_ESP = 128, F_MEDITATE = 256;
    /** Telekinetic flight was let go in the air: sinking gently, still in the flight pose, safe until the ground. */
    public static final int F_GLIDE = 512;
    /** Reading in the grimoire: it hangs open before them for everyone to see. */
    public static final int F_BOOK = 1024;
    /** What is still on when you come back to the world after leaving it. */
    private static final int KEPT = F_SHIELD | F_FLIGHT | F_ACTIVE | F_ESP | F_MEDITATE | F_GLIDE;

    public static final float MAX_FOCUS = 100.0F;
    public static final int CHARGE_TICKS = 30;
    public static final double DANGER_RADIUS = 10.0;

    /** True while telekinesis itself moves blocks, so the spirit's own "cannot touch the world" rules let it through. */
    public static boolean acting;

    private static final String TAG = "asterian_astral";
    private static final Map<UUID, State> STATES = new HashMap<>();

    private static final class State {
        float focus = MAX_FOCUS;
        int rest;
        final List<TelekineticBlockEntity> orbit = new ArrayList<>();
        /** Telekinesis mode is on: the mouse buttons grab, throw and place instead of their usual use. */
        boolean active;
        /** What is held in front of you: a creature or item, or one of your own blocks (then {@link #grabbedBlock}). */
        UUID grabbed;
        boolean grabbedBlock;
        double distance = 6.0;
        long chargeStart = -1;
        boolean shield;
        /** Harm the shield has taken in since it went up. */
        float stored;
        boolean flight;
        /** Coming down after flight: a slow descent (steered by the client) and no fall damage until you touch the ground. */
        boolean glide;
        int wet;
        /** Sitting in meditation: focus gathers quickly; moving, being hurt or using a power ends it. */
        boolean meditating;
        /** Where they were a tick ago, and for how many ticks they have hardly moved from there. */
        Vec3 wasAt = Vec3.ZERO;
        int still;
        Vec3 medAt = Vec3.ZERO;
        int medTicks;
        /** Just back in the world: the ground may not be under you yet, so the sitting is not broken off for a moment. */
        int medGrace;
        /** How many sit here together, yourself included. */
        int circle = 1;
        /** Extra-sensory perception is on (a client power; the server only shows it to others). */
        boolean esp;
        /** The grimoire is open in their hands (a client matter; the server only shows it to others). */
        boolean book;
        int cast;
        long lowWarned = -100;
        int sentFlags, sentFocus = -1, sentBlocks = -1, sentThreat = -1, sentCap = -1, sentLevel = -1, sentXp = -1;

        int flags() {
            int f = 0;
            if (shield) f |= F_SHIELD;
            if (flight) f |= F_FLIGHT;
            if (grabbed != null) f |= F_GRAB;
            if (grabbed != null && grabbedBlock) f |= F_HOLD_BLOCK;
            if (chargeStart >= 0) f |= F_CHARGING;
            if (cast > 0) f |= F_CAST;
            if (active) f |= F_ACTIVE;
            if (esp) f |= F_ESP;
            if (meditating) f |= F_MEDITATE;
            if (glide) f |= F_GLIDE;
            if (book) f |= F_BOOK;
            return f;
        }
    }

    private static State state(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null) {
            s = new State();
            s.focus = Skill.cap(p);
            STATES.put(p.getUUID(), s);
        }
        return s;
    }

    // ------------------------------------------------------------------ config shortcuts

    static double reach(ServerPlayer p) {
        return AstralConfig.TK_REACH.get() * Skill.growth(p) * SkillTree.times(p, SkillTree.Star.GRIP, 1.25);
    }

    /** One more orbiting block for every five levels of skill. */
    static int capacity(ServerPlayer p) {
        return Math.min(32, AstralConfig.TK_CAPACITY.get() + (Skill.level(p) - 1) / 5 + (SkillTree.has(p, SkillTree.Star.ORBIT) ? 4 : 0));
    }

    /** Where a held block or creature floats: ahead along the look, nudged left and a little down so it does not block the view. */
    public static Vec3 holdPoint(net.minecraft.world.entity.player.Player p, float pt, double dist) {
        float yaw = net.minecraft.util.Mth.lerp(pt, p.yRotO, p.getYRot()) * net.minecraft.util.Mth.DEG_TO_RAD;
        double side = Math.min(1.1, 0.25 + dist * 0.18);
        return p.getEyePosition(pt).add(p.getViewVector(pt).scale(dist)).add(net.minecraft.util.Mth.cos(yaw) * side, -0.3, net.minecraft.util.Mth.sin(yaw) * side);
    }

    private static float cost(float amount) {
        return amount * (float) (double) AstralConfig.TK_COST.get();
    }

    /** The power's name: Astrakinesis for a spirit off the physical plane, Telekinesis otherwise. */
    public static Component powerName(boolean astral) {
        return Component.translatable(astral ? "power.asterian_astral.astrakinesis" : "power.asterian_astral.telekinesis");
    }

    /** For other powers (teleporting): pays from the same focus, with the same cost multiplier. */
    /** Something of theirs is being cast right now: their body shows it. */
    static void busy(ServerPlayer p) {
        state(p).cast = 10;
    }

    static boolean payFocus(ServerPlayer p, float amount) {
        return spend(p, state(p), amount);
    }

    /** Pays for a one-off use; false (and nothing spent) if there is not enough focus. */
    private static boolean spend(ServerPlayer p, State s, float amount) {
        float c = cost(amount) * (float) SkillTree.times(p, SkillTree.Star.THRIFT, 0.85);
        if (s.focus < c) {
            lowFocus(p, s);
            return false;
        }
        s.focus -= c;
        s.rest = 0;
        s.cast = 10;
        if (s.meditating) endMeditation(p, s, true);
        if (c > 0.0F) Skill.gain(p, amount);
        return true;
    }

    /** Pays for something held up over time; may run focus down to nothing. */
    private static void drain(ServerPlayer p, State s, float amount) {
        float c = Math.min(s.focus, cost(amount) * (float) SkillTree.times(p, SkillTree.Star.THRIFT, 0.85));
        s.focus -= c;
        s.rest = 0;
        if (c > 0.0F) Skill.gain(p, c / Math.max(1.0E-3F, cost(1.0F)));
    }

    private static void lowFocus(ServerPlayer p, State s) {
        long now = p.serverLevel().getGameTime();
        if (now - s.lowWarned < 40) return;
        s.lowWarned = now;
        AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.low_focus"), 0xFF9FB8);
    }

    // ------------------------------------------------------------------ orbit layout (shared with the client renderer)

    /** Where a block circles its owner, relative to the owner's feet. Two rings: eight close in at the waist, the rest wider and higher. */
    public static Vec3 orbitOffset(int slot, int count, float time) {
        boolean outer = slot >= 8;
        int idx = outer ? slot - 8 : slot;
        int n = outer ? Math.max(1, count - 8) : Math.max(1, Math.min(count, 8));
        double radius = outer ? 2.7 : 1.9;
        double height = outer ? 1.25 : 0.3;
        double ang = time * (outer ? -0.03 : 0.045) + idx * (Math.PI * 2.0 / n) + (outer ? 0.4 : 0.0);
        double bob = 0.15 * Math.sin(time * 0.07 + slot * 1.7);
        return new Vec3(Math.cos(ang) * radius, height + bob, Math.sin(ang) * radius);
    }

    static boolean holds(ServerPlayer p, TelekineticBlockEntity e) {
        State s = STATES.get(p.getUUID());
        return s != null && s.orbit.contains(e);
    }

    static boolean isHolding(ServerPlayer p, TelekineticBlockEntity e) {
        State s = STATES.get(p.getUUID());
        return s != null && s.grabbedBlock && e.getUUID().equals(s.grabbed);
    }

    public static boolean isFlying(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s != null && s.flight;
    }

    /** Coming down after telekinetic flight was let go in the air. */
    public static boolean isGliding(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s != null && s.glide;
    }

    /** Flying or gliding down by telekinesis: whatever the landing, it does not hurt. */
    static boolean softLanding(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s != null && (s.flight || s.glide);
    }

    private static void reindex(State s) {
        int n = s.orbit.size();
        for (int i = 0; i < n; i++) s.orbit.get(i).setSlot(i, n);
    }

    // ------------------------------------------------------------------ requests from the client

    public static void handle(ServerPlayer p, int action, float value) {
        if (p.isSpectator() || !p.isAlive()) return;
        if (action >= Powers.RIFT) {
            Powers.handle(p, action, value);
            return;
        }
        if (Dreams.inside(p)) return;
        State s = state(p);
        if (action == ESP) {
            s.esp = value > 0.5F;
            return;
        }
        if (action == BOOK) {
            s.book = value > 0.5F;
            return;
        }
        if (action == HOLE) {
            if (value > 0.5F) Starfall.cast(p);
            else BlackHoles.begin(p, value > -0.5F);
            return;
        }
        if (action == HOLE_THROW) {
            BlackHoles.loose(p, value > -0.5F);
            return;
        }
        if (action == HOLE_BLOCKS) {
            BlackHoles.takeBlocks(p, value > 0.5F);
            return;
        }
        if (action == MEDITATE) {
            if (s.meditating) endMeditation(p, s, true);
            else startMeditation(p, s);
            return;
        }
        // reaching for a power breaks meditation
        if (s.meditating && action != DISTANCE) endMeditation(p, s, true);
        boolean stopping = (action == MODE && s.active) || (action == SHIELD && s.shield) || (action == FLIGHT && s.flight)
                || (action == CHARGE && s.chargeStart >= 0) || (action == GRAB && s.grabbed != null);
        if (!AstralConfig.TK_ENABLED.get() && !stopping) {
            if (action == MODE || action == CHARGE || action == SHIELD || action == FLIGHT) {
                AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.disabled", powerName(AstralManager.isIntangible(p))), 0xFF9FB8);
            }
            return;
        }
        switch (action) {
            case MODE -> setActive(p, s, !s.active);
            case GRAB -> {
                if (!s.active) return;
                if (s.grabbed != null) release(p, s);
                else grab(p, s);
            }
            case THROW -> {
                if (!s.active) return;
                if (s.grabbed != null) throwHeld(p, s);
                else fire(p, s);
            }
            case PLACE -> {
                if (s.active) place(p, s);
            }
            case TAKE -> take(p, s);
            case DISTANCE -> {
                s.distance = Mth.clamp(s.distance + Mth.clamp(value, -3.0F, 3.0F), 1.5, reach(p));
                if (s.grabbedBlock && s.grabbed != null && p.serverLevel().getEntity(s.grabbed) instanceof TelekineticBlockEntity tb) {
                    tb.setHoldDistance((float) s.distance);
                }
            }
            case CHARGE -> {
                if (s.chargeStart >= 0) {
                    s.chargeStart = -1; // pressed again: let the gathered force go
                } else {
                    if (!s.active) setActive(p, s, true);
                    s.chargeStart = p.serverLevel().getGameTime();
                    p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.6F, 1.8F);
                }
            }
            case SHIELD -> {
                if (s.shield) {
                    s.shield = false;
                    letLoose(p, s);
                    p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.8F, 1.2F);
                } else {
                    shieldOn(p, s);
                }
            }
            case FLIGHT -> {
                if (s.flight) endFlight(p, s);
                else startFlight(p, s);
            }
            default -> { }
        }
    }

    private static void setActive(ServerPlayer p, State s, boolean on) {
        if (s.active == on) return;
        s.active = on;
        ServerLevel level = p.serverLevel();
        if (on) {
            s.cast = 10;
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9F, 1.7F);
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.mode_on", powerName(AstralManager.isIntangible(p))), 0xC9B6FF);
            return;
        }
        // mode off: everything held by the mind falls
        letGo(p, s);
        s.chargeStart = -1;
        if (!s.orbit.isEmpty()) releaseAll(p, s);
        else level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.7F, 0.9F);
    }

    // ------------------------------------------------------------------ ticking

    public static void tick(ServerPlayer p) {
        State s = state(p);
        ServerLevel level = p.serverLevel();
        boolean draining = false;
        if (s.cast > 0) s.cast--;

        if (s.orbit.removeIf(e -> e.isRemoved() || e.getMode() != TelekineticBlockEntity.ORBIT || e.level() != level)) reindex(s);

        if (s.grabbed != null) {
            Entity t = level.getEntity(s.grabbed);
            if (t instanceof TelekineticBlockEntity tb) {
                if (tb.isRemoved() || tb.getMode() != TelekineticBlockEntity.HELD) {
                    s.grabbed = null;
                    s.grabbedBlock = false;
                } else {
                    drain(p, s, 0.12F);
                    draining = true;
                    if (s.focus <= 0) letGo(p, s);
                }
            } else if (t == null || !canGrab(p, t) || t.distanceTo(p) > reach(p) + 8) {
                s.grabbed = null;
                s.grabbedBlock = false;
            } else {
                hold(p, s, t);
                drain(p, s, holdCost(t));
                draining = true;
                if (s.focus <= 0) s.grabbed = null;
            }
        }

        if (s.chargeStart >= 0) {
            draining = true;
            if (level.getGameTime() - s.chargeStart >= CHARGE_TICKS) {
                s.chargeStart = -1;
                burst(p, s);
            }
        }

        if (s.shield) {
            if (!AstralConfig.TK_SHIELD.get() || s.focus <= 0) {
                s.shield = false;
            } else {
                drain(p, s, SkillTree.has(p, SkillTree.Star.BULWARK) ? 0.25F : 0.4F);
                draining = true;
                shieldTick(p, s);
            }
        }

        s.still = p.position().distanceToSqr(s.wasAt) < 0.0016 ? s.still + 1 : 0;
        s.wasAt = p.position();
        float cap = Skill.cap(p);
        if (s.focus > cap) s.focus = cap;
        if (s.meditating) meditationTick(p, s, cap);

        if (s.flight) {
            if (AstralManager.isAstral(p) || p.isSpectator()) {
                // something else owns flight now: leave its abilities alone
                s.flight = false;
                data(p).remove("tkFlight");
            } else if (!AstralConfig.TK_FLIGHT.get() || !p.getAbilities().mayfly) {
                endFlight(p, s);
            }
        }
        if (s.glide) glideTick(p, s);

        double restSeconds = AstralConfig.TK_FOCUS_REGEN.get();
        if (!draining && !s.meditating && restSeconds > 0.0 && s.focus < cap && ++s.rest > 20) {
            float rate = cap / (float) (restSeconds * 20.0);
            float load = s.orbit.size() / (float) Math.max(1, capacity(p));
            s.focus = Math.min(cap, s.focus + rate * (1.0F - 0.6F * load));
        }
        sync(p, s);
    }

    // ------------------------------------------------------------------ lifting blocks into the orbit

    /** Right click in telekinesis mode: take hold of the creature or block under the crosshair. */
    private static void grab(ServerPlayer p, State s) {
        Entity t = pickEntity(p);
        if (t != null) {
            if (s.focus < cost(5.0F)) {
                lowFocus(p, s);
                return;
            }
            s.grabbed = t.getUUID();
            s.grabbedBlock = false;
            s.distance = Mth.clamp(t.getBoundingBox().getCenter().distanceTo(p.getEyePosition()), 1.5, reach(p));
            s.cast = 10;
            Vec3 c = t.getBoundingBox().getCenter();
            p.serverLevel().playSound(null, c.x, c.y, c.z, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.7F, 1.4F);
            return;
        }
        BlockHitResult hit = pickBlock(p);
        if (hit == null) return;
        ServerLevel level = p.serverLevel();
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!canLift(p, level, pos, state)) return;
        float hardness = state.getDestroySpeed(level, pos);
        if (!spend(p, s, 3.0F + Math.min(hardness, 14.0F) * 0.5F)) return;
        TelekineticBlockEntity e = tearLoose(p, s, level, pos, state, false);
        if (e == null) return;
        s.grabbed = e.getUUID();
        s.grabbedBlock = true;
        s.distance = Mth.clamp(Vec3.atCenterOf(pos).distanceTo(p.getEyePosition()), 2.0, reach(p));
        e.hold((float) s.distance);
        level.playSound(null, pos, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.6F, 1.6F);
    }

    /** Right click again: a held block joins the orbit (or falls if the orbit is full); a creature is let go as it is. */
    private static void release(ServerPlayer p, State s) {
        Entity t = p.serverLevel().getEntity(s.grabbed);
        s.grabbed = null;
        s.grabbedBlock = false;
        if (!(t instanceof TelekineticBlockEntity tb) || tb.isRemoved()) return;
        if (s.orbit.size() >= capacity(p)) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.full"), 0xC9B6FF);
            tb.dropAsFalling();
            return;
        }
        tb.toOrbit();
        s.orbit.add(tb);
        reindex(s);
        p.serverLevel().playSound(null, tb.getX(), tb.getY(), tb.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.6F, 1.5F);
    }

    /** Lets go of whatever is held: a block drops, a creature keeps its momentum. */
    private static void letGo(ServerPlayer p, State s) {
        if (s.grabbed != null && s.grabbedBlock && p.serverLevel().getEntity(s.grabbed) instanceof TelekineticBlockEntity tb) tb.dropAsFalling();
        s.grabbed = null;
        s.grabbedBlock = false;
    }

    private static TelekineticBlockEntity tearLoose(ServerPlayer p, State s, ServerLevel level, BlockPos pos, BlockState state, boolean intoOrbit) {
        TelekineticBlockEntity e = AstralEntities.TK_BLOCK.get().create(level);
        if (e == null) return null;
        BlockState carried = state.hasProperty(BlockStateProperties.WATERLOGGED) ? state.setValue(BlockStateProperties.WATERLOGGED, false) : state;
        level.levelEvent(2001, pos, Block.getId(state));
        level.removeBlock(pos, false);
        e.setup(p, carried, Vec3.atBottomCenterOf(pos));
        level.addFreshEntity(e);
        if (intoOrbit) {
            s.orbit.add(e);
            reindex(s);
        }
        return e;
    }

    /** Flowers, grass, saplings, crops and snow layers: not worth lifting, and aiming looks straight through them. */
    static boolean flimsy(net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState state) {
        return state.canBeReplaced() || state.getBlock() instanceof BushBlock || state.is(BlockTags.FLOWERS)
                || state.is(Blocks.SNOW) || state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean canLift(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || state.getBlock() instanceof LiquidBlock || state.hasBlockEntity()) return false;
        if (flimsy(level, pos, state)) return false;
        if (state.is(BlockTags.WITHER_IMMUNE) || state.is(Blocks.PISTON_HEAD) || state.is(Blocks.MOVING_PISTON)) return false;
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART)) return false;
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0 || hardness > AstralConfig.TK_MAX_HARDNESS.get()) return false;
        if (!p.mayBuild() || !level.mayInteract(p, pos)) return false;
        return !cancelled(new BlockEvent.BreakEvent(level, pos, state, p));
    }

    /** Asks protection mods (claims, spawn protection) whether this player may disturb the block. */
    private static boolean cancelled(BlockEvent.BreakEvent event) {
        acting = true;
        try {
            return !PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(event.level, event.getPlayer(), event.pos, event.state, event.level.getBlockEntity(event.pos));
        } finally {
            acting = false;
        }
    }

    // ------------------------------------------------------------------ the charge: rip up everything close by

    private static void burst(ServerPlayer p, State s) {
        int room = Math.min(12, capacity(p) - s.orbit.size());
        if (room <= 0) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.full"), 0xC9B6FF);
            return;
        }
        if (!spend(p, s, 15.0F)) return;
        ServerLevel level = p.serverLevel();
        BlockPos c = p.blockPosition();
        BlockPos under = c.below();
        int r = 4;
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            if (q.distSqr(c) > r * r + 1 || q.equals(under)) continue;
            if (level.getBlockState(q).isAir() || !exposed(level, q)) continue;
            found.add(q.immutable());
        }
        found.sort(Comparator.comparingDouble(q -> q.distSqr(c)));
        int taken = 0;
        for (BlockPos q : found) {
            if (taken >= room) break;
            BlockState st = level.getBlockState(q);
            if (!canLift(p, level, q, st)) continue;
            tearLoose(p, s, level, q, st, true);
            taken++;
        }
        Vec3 at = p.position();
        Fx.send(level, Fx.TK_SHOCKWAVE, at.x, at.y, at.z, 0.0F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.0F, 0.7F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.4F, 1.5F);
    }

    private static boolean exposed(ServerLevel level, BlockPos q) {
        for (Direction d : Direction.values()) {
            if (level.getBlockState(q.relative(d)).canBeReplaced()) return true;
        }
        return false;
    }

    private static void releaseAll(ServerPlayer p, State s) {
        for (TelekineticBlockEntity e : new ArrayList<>(s.orbit)) e.dropAsFalling();
        s.orbit.clear();
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8F, 0.7F);
    }

    // ------------------------------------------------------------------ throwing and placing

    private static void fire(ServerPlayer p, State s) {
        if (s.orbit.isEmpty()) return;
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        TelekineticBlockEntity pick = null;
        double best = -2;
        for (TelekineticBlockEntity e : s.orbit) {
            double d = e.position().add(0, 0.5, 0).subtract(eye).normalize().dot(look);
            if (d > best) {
                best = d;
                pick = e;
            }
        }
        if (pick == null || !spend(p, s, 2.0F)) return;
        s.orbit.remove(pick);
        reindex(s);
        Vec3 from = pick.position().add(0, 0.5, 0);
        Vec3 v = aimPoint(p, 64.0).subtract(from).normalize().scale(2.2);
        pick.launch(v);
        ServerLevel level = p.serverLevel();
        level.playSound(null, from.x, from.y, from.z, SoundEvents.ENDER_EYE_LAUNCH, SoundSource.PLAYERS, 1.0F, 0.6F);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.5F, 1.6F);
    }

    /** Throws the thing in your grip: a block flies at the crosshair, a creature is flung the way you look. */
    private static void throwHeld(ServerPlayer p, State s) {
        if (!s.grabbedBlock) {
            throwGrabbed(p, s);
            return;
        }
        if (!(p.serverLevel().getEntity(s.grabbed) instanceof TelekineticBlockEntity tb)) {
            s.grabbed = null;
            s.grabbedBlock = false;
            return;
        }
        if (!spend(p, s, 2.0F)) return;
        s.grabbed = null;
        s.grabbedBlock = false;
        Vec3 from = tb.position().add(0, 0.5, 0);
        Vec3 look = p.getLookAngle();
        Vec3 dir = aimPoint(p, 64.0).subtract(from);
        if (dir.lengthSqr() < 1.0 || dir.normalize().dot(look) < 0.3) dir = look; // the crosshair is closer than the block
        tb.launch(dir.normalize().scale(2.2));
        ServerLevel level = p.serverLevel();
        level.playSound(null, from.x, from.y, from.z, SoundEvents.ENDER_EYE_LAUNCH, SoundSource.PLAYERS, 1.0F, 0.6F);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.5F, 1.6F);
    }

    /**
     * The take key: what the mind has drawn in goes into your pack. A held item or orb is picked up as if you had walked
     * over it; a held block (or, with nothing held, every orbiting one) gives what mining it with the tool in your hand
     * would, and what does not fit drops at your feet.
     */
    private static void take(ServerPlayer p, State s) {
        ServerLevel level = p.serverLevel();
        Entity held = s.grabbed == null ? null : level.getEntity(s.grabbed);
        if (held instanceof ItemEntity item) {
            int before = item.getItem().getCount();
            item.setNoPickUpDelay();
            item.playerTouch(p);
            if (!item.isRemoved() && item.getItem().getCount() == before) {
                AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.take_full"), 0xC9B6FF);
                return;
            }
            if (item.isRemoved()) {
                s.grabbed = null;
                s.grabbedBlock = false;
            }
            return;
        }
        if (held instanceof ExperienceOrb orb) {
            p.takeXpDelay = 0;
            orb.playerTouch(p);
            if (orb.isRemoved()) {
                s.grabbed = null;
                s.grabbedBlock = false;
            }
            return;
        }
        List<TelekineticBlockEntity> blocks = new ArrayList<>();
        if (held instanceof TelekineticBlockEntity tb && !tb.isRemoved()) {
            blocks.add(tb);
            s.grabbed = null;
            s.grabbedBlock = false;
        } else if (held == null && !s.orbit.isEmpty()) {
            blocks.addAll(s.orbit);
            s.orbit.clear();
        }
        if (blocks.isEmpty()) return;
        for (TelekineticBlockEntity tb : blocks) {
            BlockState state = tb.getBlockState();
            for (ItemStack drop : Block.getDrops(state, level, tb.blockPosition(), null, p, p.getMainHandItem())) {
                if (!p.getInventory().add(drop) && !drop.isEmpty()) p.drop(drop, false);
            }
            Vec3 c = tb.position().add(0, 0.5, 0);
            Fx.send(level, Fx.TK_SETTLE, c.x, c.y, c.z, 0.0F);
            tb.discard();
        }
        p.containerMenu.broadcastChanges();
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.4F);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7F, 1.5F);
    }

    private static void place(ServerPlayer p, State s) {
        boolean held = s.grabbedBlock && s.grabbed != null;
        if (s.orbit.isEmpty() && !held) return;
        BlockHitResult hit = pickBlock(p);
        if (hit == null) return;
        ServerLevel level = p.serverLevel();
        BlockPos pos = hit.getBlockPos();
        if (!level.getBlockState(pos).canBeReplaced()) pos = pos.relative(hit.getDirection());
        Vec3 dest = Vec3.atCenterOf(pos);
        for (TelekineticBlockEntity other : level.getEntitiesOfClass(TelekineticBlockEntity.class, new AABB(pos).inflate(1.0))) {
            if (other.getMode() == TelekineticBlockEntity.PLACING && other.target().equals(pos)) return;
        }
        if (held && level.getEntity(s.grabbed) instanceof TelekineticBlockEntity tb) {
            // the block in your grip goes first
            if (!canPlaceAt(p, level, pos, tb.getBlockState()) || !spend(p, s, 1.0F)) return;
            s.grabbed = null;
            s.grabbedBlock = false;
            tb.sendTo(pos, hit.getDirection());
            return;
        }
        TelekineticBlockEntity pick = null;
        double best = Double.MAX_VALUE;
        for (TelekineticBlockEntity e : s.orbit) {
            double d = e.position().distanceToSqr(dest);
            if (d < best && canPlaceAt(p, level, pos, e.getBlockState())) {
                best = d;
                pick = e;
            }
        }
        if (pick == null || !spend(p, s, 1.0F)) return;
        s.orbit.remove(pick);
        reindex(s);
        pick.sendTo(pos, hit.getDirection());
    }

    private static boolean canPlaceAt(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state) {
        return level.isInWorldBounds(pos) && level.getBlockState(pos).canBeReplaced() && state.canSurvive(level, pos)
                && level.isUnobstructed(state, pos, CollisionContext.empty()) && p.mayBuild() && level.mayInteract(p, pos);
    }

    /** Called by a block when it reaches the spot it was sent to. */
    static void finishPlace(TelekineticBlockEntity e, ServerPlayer owner) {
        ServerLevel level = (ServerLevel) e.level();
        BlockPos pos = e.target();
        BlockState state = e.getBlockState();
        if (owner == null || !canPlaceAt(owner, level, pos, state)) {
            e.dropAsFalling();
            return;
        }
        BlockState old = level.getBlockState(pos);
        level.setBlock(pos, state, 3);
        boolean denied;
        acting = true;
        try {
            denied = !level.mayInteract(owner, pos); // Fabric has no event for a block being placed
        } finally {
            acting = false;
        }
        if (denied) {
            level.setBlock(pos, old, 3);
            e.dropAsFalling();
            return;
        }
        SoundType st = state.getSoundType();
        level.playSound(null, pos, st.getPlaceSound(), SoundSource.BLOCKS, (st.getVolume() + 1.0F) / 2.0F, st.getPitch() * 0.8F);
        Fx.send(level, Fx.TK_SETTLE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0.0F);
        e.discard();
    }

    // ------------------------------------------------------------------ holding, pulling and throwing creatures

    private static void hold(ServerPlayer p, State s, Entity t) {
        Vec3 target = holdPoint(p, 1.0F, s.distance);
        Vec3 center = t.getBoundingBox().getCenter();
        Vec3 v = target.subtract(center).scale(0.35);
        double len = v.length();
        if (len > 1.4) v = v.scale(1.4 / len);
        if (t instanceof LivingEntity && !t.isNoGravity()) v = v.add(0, 0.08, 0);
        push(t, v);
        t.resetFallDistance();
        if (t instanceof Mob m) m.getNavigation().stop();
        if (p.tickCount % 3 == 0) {
            Fx.send(p.serverLevel(), Fx.TK_HOLD, center.x, center.y, center.z, Math.max(t.getBbWidth(), t.getBbHeight()));
        }
    }

    private static float holdCost(Entity t) {
        if (t instanceof Player) return 0.8F;
        if (!(t instanceof LivingEntity)) return 0.15F;
        return 0.4F + (float) Math.min(1.2, t.getBbWidth() * t.getBbWidth() * t.getBbHeight() * 0.25);
    }

    private static void pull(ServerPlayer p, State s, Entity t) {
        if (!spend(p, s, 8.0F)) return;
        Vec3 center = t.getBoundingBox().getCenter();
        Vec3 d = p.getEyePosition().subtract(center);
        double dist = d.length();
        Vec3 v = d.normalize().scale(Math.min(0.4 + dist * 0.11, 2.4)).add(0, 0.12 + Math.min(dist, 20.0) * 0.012, 0);
        push(t, v);
        if (t instanceof ItemEntity item) item.setNoPickUpDelay();
        ServerLevel level = p.serverLevel();
        Fx.send(level, Fx.TK_PULL, center.x, center.y, center.z, 0.0F);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.ENDER_EYE_LAUNCH, SoundSource.PLAYERS, 0.9F, 1.3F);
    }

    private static void throwGrabbed(ServerPlayer p, State s) {
        Entity t = p.serverLevel().getEntity(s.grabbed);
        s.grabbed = null;
        if (t == null) return;
        drain(p, s, 4.0F);
        s.cast = 10;
        push(t, p.getLookAngle().scale(1.9).add(0, 0.15, 0));
        p.serverLevel().playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.8F, 0.8F);
    }

    private static void push(Entity t, Vec3 v) {
        t.setDeltaMovement(v);
        t.hasImpulse = true;
        t.hurtMarked = true;
    }

    static boolean canGrab(ServerPlayer p, Entity e) {
        if (e == p || !e.isAlive() || e.isSpectator() || e instanceof AstralBodyEntity || e instanceof TelekineticBlockEntity) return false;
        if (e.getType().is(Tags.EntityTypes.BOSSES) || AstralRegistry.intangible(e)) return false;
        if (e instanceof Player other) return AstralConfig.TK_AFFECTS_PLAYERS.get() && p.server.isPvpAllowed() && !other.isCreative();
        return e instanceof LivingEntity || e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof PrimedTnt
                || e instanceof FallingBlockEntity || e instanceof AbstractMinecart || e instanceof Boat;
    }

    // ------------------------------------------------------------------ the shield

    private static void shieldOn(ServerPlayer p, State s) {
        if (!AstralConfig.TK_SHIELD.get()) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.power_disabled"), 0xFF9FB8);
            return;
        }
        if (s.focus < cost(5.0F)) {
            lowFocus(p, s);
            return;
        }
        s.shield = true;
        s.stored = 0.0F;
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.4F);
    }

    /** How far the shield stands off its bearer. */
    public static double shieldRadius() {
        return 2.1 * Math.max(0.3, Tune.SHIELD_SIZE.get());
    }

    /** The shield goes down: everything it took in goes out again, in a ring. */
    private static void letLoose(ServerPlayer p, State s) {
        float held = s.stored;
        s.stored = 0.0F;
        if (held < 3.0F) return;
        ServerLevel level = p.serverLevel();
        Vec3 c = p.getBoundingBox().getCenter();
        double r = shieldRadius() + 3.0 + Math.sqrt(held) * 1.3;
        AstralNetwork.blast(level, Blast.PARRY, c, r, Math.min(1.0, held / 40.0), Vec3.ZERO);
        Marvels.wound(level, p, p, c, r, held * 0.8F);
        level.playSound(null, c.x, c.y, c.z, AstralSounds.STAR_GREAT, SoundSource.PLAYERS, 2.0F, 1.6F);
    }

    private static void shieldTick(ServerPlayer p, State s) {
        ServerLevel level = p.serverLevel();
        Vec3 c = p.getBoundingBox().getCenter();
        double wide = shieldRadius();
        AABB area = new AABB(c, c).inflate(wide + 1.6);
        for (Projectile proj : level.getEntitiesOfClass(Projectile.class, area)) {
            if (proj.getOwner() == p) continue;
            Vec3 v = proj.getDeltaMovement();
            Vec3 to = c.subtract(proj.position());
            if (v.lengthSqr() < 0.01 || v.dot(to) <= 0 || to.length() > wide + 1.1) continue;
            if (proj instanceof AbstractHurtingProjectile) {
                proj.hurt(p.damageSources().playerAttack(p), 1.0F);
            } else {
                // back where it came from, as hard as it came
                net.minecraft.world.entity.Entity shooter = proj.getOwner();
                Vec3 back = shooter == null || shooter == p ? v.scale(-1.0) : shooter.getBoundingBox().getCenter().subtract(proj.position());
                proj.setDeltaMovement(back.normalize().scale(Math.max(1.2, v.length() * 1.15)));
                s.stored += 2.0F;
                proj.setOwner(p);
                proj.hurtMarked = true;
            }
            deflected(p, s, proj.position());
        }
        for (TelekineticBlockEntity tb : level.getEntitiesOfClass(TelekineticBlockEntity.class, area,
                e -> e.getMode() == TelekineticBlockEntity.THROWN && !p.getUUID().equals(e.ownerUuid()))) {
            if (tb.position().distanceTo(c) < wide + 1.1) {
                Vec3 at = tb.position();
                tb.shatter();
                deflected(p, s, at);
            }
        }
        if (p.tickCount % 5 == 0) {
            for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(c, c).inflate(wide), m -> m instanceof Enemy && m.isAlive())) {
                Vec3 away = m.position().subtract(p.position()).multiply(1, 0, 1);
                if (away.lengthSqr() < 1.0E-4) away = new Vec3(1, 0, 0);
                m.setDeltaMovement(m.getDeltaMovement().add(away.normalize().scale(0.5).add(0, 0.15, 0)));
                m.hurtMarked = true;
                drain(p, s, 0.5F);
            }
        }
    }

    private static void deflected(ServerPlayer p, State s, Vec3 at) {
        drain(p, s, 3.0F);
        ServerLevel level = p.serverLevel();
        Fx.send(level, Fx.TK_DEFLECT, at.x, at.y, at.z, 0.0F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8F, 1.4F);
    }

    /** The shield turns aside most of a blow that comes from something (a hit, an arrow, a blast); falls, fire and the like pass. */
    public static float shieldDamage(ServerPlayer p, DamageSource source, float amount) {
        State s = STATES.get(p.getUUID());
        if (s == null || !s.shield || amount <= 0) return amount;
        if (source.is(DamageTypeTags.BYPASSES_SHIELD) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        if (source.getEntity() == null && source.getDirectEntity() == null && !source.is(DamageTypeTags.IS_EXPLOSION)) return amount;
        drain(p, s, 3.0F + amount);
        // what it takes in it keeps, and gives back when it is lowered
        s.stored = Math.min(400.0F, s.stored + amount);
        net.minecraft.world.entity.Entity by = source.getDirectEntity() != null ? source.getDirectEntity() : source.getEntity();
        Vec3 mid = p.getBoundingBox().getCenter(), way = by == null ? p.getLookAngle() : by.getBoundingBox().getCenter().subtract(mid);
        way = way.lengthSqr() < 1.0E-4 ? new Vec3(0, 1, 0) : way.normalize();
        Fx.send(p.serverLevel(), Fx.TK_DEFLECT, mid.x + way.x * shieldRadius(), mid.y + way.y * shieldRadius(), mid.z + way.z * shieldRadius(), Math.min(1.0F, amount / 12.0F));
        if (by instanceof LivingEntity le && le != p) le.knockback(0.7, -way.x, -way.z);
        if (s.focus <= 0) {
            s.shield = false;
            letLoose(p, s);
        }
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.7F, 1.6F);
        return amount * Math.max(0.1F, 0.3F / Skill.power(p)) * (SkillTree.has(p, SkillTree.Star.BULWARK) ? 0.5F : 1.0F);
    }

    // ------------------------------------------------------------------ telekinetic flight (free, until you let it go)

    private static void startFlight(ServerPlayer p, State s) {
        if (!AstralConfig.TK_FLIGHT.get()) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.power_disabled"), 0xFF9FB8);
            return;
        }
        if (AstralManager.isAstral(p)) return; // spirits fly already
        Abilities a = p.getAbilities();
        if (p.isSpectator() || a.mayfly && !p.isCreative()) { // (creative flight steps aside; something else's stays its own)
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.can_fly"), 0xC9B6FF);
            return;
        }
        s.flight = true;
        s.glide = false;
        s.cast = 10;
        data(p).putBoolean("tkFlight", true);
        a.mayfly = true;
        a.flying = true;
        p.onUpdateAbilities();
        ServerLevel level = p.serverLevel();
        Fx.send(level, Fx.TK_FLIGHT, p.getX(), p.getY(), p.getZ(), 0.0F);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.PLAYERS, 0.8F, 1.3F);
        AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.flight_on"), 0xC9B6FF);
    }

    /** Lets flight go. In the air that is not a fall: you sink gently, still posed as in flight, until you land. */
    private static void endFlight(ServerPlayer p, State s) {
        s.flight = false;
        data(p).remove("tkFlight");
        if (p.isSpectator() || AstralManager.isAstral(p)) return;
        if (p.isCreative()) {
            // creative flight takes over where this one ends: in the air you stay up
            sync(p, s);
            p.getAbilities().flying = !p.onGround();
            p.onUpdateAbilities();
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.flight_creative"), 0xC9B6FF);
            return;
        }
        s.glide = !p.onGround() && !p.isInWater() && !p.isPassenger() && !p.isFallFlying();
        s.wet = 0;
        p.resetFallDistance();
        sync(p, s); // before the abilities go, so the client passes from flying to gliding without a tick of falling
        Abilities a = p.getAbilities();
        a.mayfly = false;
        a.flying = false;
        p.onUpdateAbilities();
        AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.flight_off"), 0xC9B6FF);
    }

    /** The way down: no fall builds up, until the ground, a longer swim, or something else that carries you. */
    private static void glideTick(ServerPlayer p, State s) {
        p.resetFallDistance();
        s.wet = p.isInWater() || p.isInLava() ? s.wet + 1 : 0; // falling through a stream of water does not end it
        if (p.onGround() || s.flight || s.wet > 20 || p.isPassenger() || p.isFallFlying() || p.isSleeping() || p.isSpectator()
                || p.getAbilities().flying || AstralManager.isAstral(p)) s.glide = false;
        // the server falls ahead of the player on its own, at full gravity, and would find the ground blocks before they do;
        // it is kept to a feeler's length (unless a push is on its way to them)
        else if (!p.hurtMarked) p.setDeltaMovement(0.0, -0.08, 0.0);
    }

    // ------------------------------------------------------------------ meditation: sit still and gather focus

    private static void startMeditation(ServerPlayer p, State s) {
        if (!AstralConfig.MEDITATE.get()) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.tk.power_disabled"), 0xFF9FB8);
            return;
        }
        if (AstralManager.isAstral(p)) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.meditate.spirit"), 0xFF9FB8);
            return;
        }
        if (s.flight && p.onGround()) endFlight(p, s);
        if (!p.onGround() && !p.isPassenger()) {
            // in the air only while hanging still in flight
            if (!hovering(p) || s.still < 4) {
                AstralManager.feedback(p, Component.translatable("message.asterian_astral.meditate." + (hovering(p) ? "still" : "ground")), 0xFF9FB8);
                return;
            }
        }
        // the mind lets go of everything to turn inward
        setActive(p, s, false);
        s.shield = false;
        s.meditating = true;
        s.circle = 1;
        s.medAt = p.position();
        s.medTicks = 0;
        ServerLevel level = p.serverLevel();
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 0.7F);
        AstralManager.feedback(p, Component.translatable("message.asterian_astral.meditate.on"), 0xC9B6FF);
    }

    private static void endMeditation(ServerPlayer p, State s, boolean tell) {
        if (!s.meditating) return;
        s.meditating = false;
        s.rest = 0;
        if (!tell) return;
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.6F, 1.1F);
        AstralManager.feedback(p, Component.translatable("message.asterian_astral.meditate.off", Math.round(s.focus), Math.round(Skill.cap(p))), 0xC9B6FF);
    }

    /** Up in the air by flight, the mod's own or creative. */
    private static boolean hovering(ServerPlayer p) {
        return !p.onGround() && p.getAbilities().flying;
    }

    private static void meditationTick(ServerPlayer p, State s, float cap) {
        Vec3 at = p.position();
        if (s.medGrace > 0 && (--s.medGrace > 0 && !p.onGround())) s.medAt = at;
        double dx = at.x - s.medAt.x, dz = at.z - s.medAt.z;
        boolean moved = dx * dx + dz * dz > 0.16 || Math.abs(at.y - s.medAt.y) > 0.6 || (s.medGrace <= 0 && !p.onGround() && !p.isPassenger() && !hovering(p));
        if (moved || p.isSpectator() || AstralManager.isAstral(p) || !AstralConfig.MEDITATE.get()) {
            endMeditation(p, s, true);
            return;
        }
        // a moment to settle, then focus flows in: a full pool in the configured time, however large it has grown, and quicker with each level
        if (++s.medTicks < 20) return;
        // and the mind trains: the longer the sitting, the deeper it goes (twice the gain after two minutes)
        double depth = 1.0 + Math.min(1.0, s.medTicks / 2400.0);
        // minds that sit together lift one another
        if (s.medTicks % 20 == 0) {
            int n = circle(p);
            if (n != s.circle) {
                if (n > 1) Powers.say(p, "meditate.circle", Powers.NORMAL, n);
                s.circle = n;
            }
        }
        double together = 1.0 + Math.min(5, s.circle - 1) * AstralConfig.GROUP_MEDITATION.get() * SkillTree.times(p, SkillTree.Star.CHOIR, 2.0);
        Skill.gain(p, AstralConfig.MEDITATE_XP.get() / 20.0 * depth * together);
        if (s.focus >= cap) return;
        float before = s.focus;
        s.focus = Math.min(cap, s.focus + (float) (Skill.gathering(p) * together * SkillTree.times(p, SkillTree.Star.CALM, 1.3) * cap / (AstralConfig.MEDITATE_REGEN.get() * 20.0)));
        if (before < cap && s.focus >= cap) {
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8F, 1.5F);
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.meditate.full"), 0xC9B6FF);
        }
    }

    /** How far apart minds may sit and still meditate as one. */
    public static final double CIRCLE = 8.0;

    /** How many are meditating within reach of this one, itself included. */
    private static int circle(ServerPlayer p) {
        int n = 1;
        for (ServerPlayer o : p.serverLevel().players()) {
            if (o == p || o.distanceToSqr(p) > CIRCLE * CIRCLE) continue;
            State s = STATES.get(o.getUUID());
            if (s != null && s.meditating) n++;
        }
        return n;
    }

    /** A blow breaks meditation. */
    static void onHurt(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s != null && s.meditating) endMeditation(p, s, true);
    }

    static float focus(ServerPlayer p) {
        return state(p).focus;
    }

    static void setFocus(ServerPlayer p, float to) {
        state(p).focus = Math.max(0.0F, Math.min(Skill.cap(p), to));
    }

    /** The skill level moved (a new level, or the command): the pool and the HUD follow. */
    static void skillChanged(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null) return;
        s.focus = Math.min(s.focus, Skill.cap(p));
        s.sentLevel = -1;
    }

    /** For a black hole tearing up the ground: may this player break the block (claims, spawn protection, hardness aside)? */
    static boolean mayDisturb(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state) {
        if (!p.mayBuild() || !level.mayInteract(p, pos)) return false;
        return !cancelled(new BlockEvent.BreakEvent(level, pos, state, p));
    }

    // ------------------------------------------------------------------ aiming

    private static BlockHitResult pickBlock(ServerPlayer p) {
        Vec3 eye = p.getEyePosition();
        Vec3 dir = p.getLookAngle();
        Vec3 end = eye.add(dir.scale(reach(p)));
        Vec3 from = eye;
        for (int i = 0; i < 12; i++) {
            BlockHitResult hit = p.level().clip(new ClipContext(from, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
            if (hit.getType() != HitResult.Type.BLOCK) return null;
            BlockPos pos = hit.getBlockPos();
            if (!flimsy(p.level(), pos, p.level().getBlockState(pos))) return hit;
            // a flower or a tuft of grass: carry on through it to whatever is behind
            from = hit.getLocation();
            for (int k = 0; k < 40 && BlockPos.containing(from).equals(pos); k++) from = from.add(dir.scale(0.05));
        }
        return null;
    }

    private static Entity pickEntity(ServerPlayer p) {
        double reach = reach(p);
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Vec3 end = eye.add(look.scale(reach));
        double limit = reach;
        if (!AstralRegistry.phases(p)) {
            BlockHitResult wall = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (wall.getType() != HitResult.Type.MISS) limit = wall.getLocation().distanceTo(eye);
        }
        Entity best = null;
        double bestD = limit;
        for (Entity e : p.level().getEntities(p, p.getBoundingBox().expandTowards(look.scale(reach)).inflate(1.0), e -> canGrab(p, e))) {
            AABB bb = e.getBoundingBox().inflate(e instanceof ItemEntity || e instanceof ExperienceOrb ? 0.4 : Math.max(0.15, e.getPickRadius()));
            double d;
            if (bb.contains(eye)) d = 0;
            else {
                Optional<Vec3> at = bb.clip(eye, end);
                if (at.isEmpty()) continue;
                d = at.get().distanceTo(eye);
            }
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    private static Vec3 aimPoint(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Vec3 end = eye.add(look.scale(range));
        BlockHitResult b = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        boolean wall = b.getType() != HitResult.Type.MISS && !b.isInside();
        double limit = wall ? b.getLocation().distanceTo(eye) : range;
        Vec3 stop = eye.add(look.scale(limit));
        EntityHitResult eh = ProjectileUtil.getEntityHitResult(p.level(), p, eye, stop, p.getBoundingBox().expandTowards(look.scale(limit)).inflate(1.0),
                e -> e.isPickable() && !e.isSpectator() && !(e instanceof TelekineticBlockEntity));
        if (eh != null) return eh.getEntity().getBoundingBox().getCenter();
        return stop;
    }

    // ------------------------------------------------------------------ syncing and lifecycle

    private static void sync(ServerPlayer p, State s) {
        int flags = s.flags();
        keep(p, flags);
        int focus = Math.round(s.focus);
        int blocks = s.orbit.size();
        int threat = Math.round(AstralManager.bodyThreat(p) * 20.0F);
        double xp = Skill.xp(p);
        int level = Skill.levelFor(xp);
        int cap = Math.round(Skill.cap(p));
        int prog = Math.round(Skill.progress(xp) * 200.0F);
        boolean mine = focus != s.sentFocus || blocks != s.sentBlocks || threat != s.sentThreat || cap != s.sentCap || level != s.sentLevel || prog != s.sentXp;
        if (flags == s.sentFlags && !mine) return;
        AstralNetwork.TkStatePayload payload = new AstralNetwork.TkStatePayload(p.getUUID(), flags, s.focus, blocks, threat / 20.0F, cap, level, prog / 200.0F);
        AstralNetwork.sendToPlayer(p, payload);
        if (flags != s.sentFlags) AstralNetwork.sendTracking(p, payload);
        s.sentFlags = flags;
        s.sentFocus = focus;
        s.sentBlocks = blocks;
        s.sentThreat = threat;
        s.sentCap = cap;
        s.sentLevel = level;
        s.sentXp = prog;
    }

    /** Notes on the player what is on, so that leaving the world (or a crash) does not switch it off. */
    private static void keep(ServerPlayer p, int flags) {
        CompoundTag t = data(p);
        if (t.getInt("tkKept") != (flags & KEPT)) t.putInt("tkKept", flags & KEPT);
        if ((flags & F_GLIDE) != 0) AstralRegistry.SERVER_GLIDING.add(p.getUUID());
        else AstralRegistry.SERVER_GLIDING.remove(p.getUUID());
    }

    static void sendTo(ServerPlayer viewer, ServerPlayer target) {
        // sent even when idle, so a viewer who missed the powers being put down does not keep showing them
        State s = STATES.get(target.getUUID());
        int flags = s == null ? 0 : s.flags();
        AstralNetwork.sendToPlayer(viewer, new AstralNetwork.TkStatePayload(target.getUUID(), flags, s == null ? 0 : s.focus, s == null ? 0 : s.orbit.size(), 0, 0, 0, 0));
    }

    /** About to leave the body: put telekinetic flight down first so the body keeps its own abilities. */
    static void onProject(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null) return;
        if (s.flight) endFlight(p, s);
        s.glide = false;
        endMeditation(p, s, false);
    }

    /** Leaving the world as a spirit: the body may be anywhere on return, so it comes down gently if there is no ground. */
    static void soften(ServerPlayer p) {
        state(p).glide = true;
    }

    static void onLogin(ServerPlayer p) {
        CompoundTag t = data(p);
        if (t.getBoolean("zeroG")) {
            // weightlessness from an older build, left on at logout: give the weight back
            t.remove("zeroG");
            p.setNoGravity(false);
        }
        // everything that was on when you left (or the game crashed) is still on: flight above all, or you would drop out of the sky
        int kept = t.getInt("tkKept");
        boolean flew = t.getBoolean("tkFlight") || (kept & F_FLIGHT) != 0;
        t.remove("tkFlight");
        if (!AstralConfig.TK_ENABLED.get()) kept &= ~(F_ACTIVE | F_SHIELD);
        State s = state(p);
        s.active = (kept & F_ACTIVE) != 0;
        s.shield = (kept & F_SHIELD) != 0 && AstralConfig.TK_SHIELD.get();
        s.esp = (kept & F_ESP) != 0;
        if ((kept & F_MEDITATE) != 0 && AstralConfig.MEDITATE.get() && !p.isSpectator()) {
            s.meditating = true;
        s.circle = 1;
            s.medAt = p.position();
            s.medTicks = 0;
            s.medGrace = 100;
        }
        if (flew && p.isCreative() && !AstralManager.isAstral(p) && AstralConfig.TK_FLIGHT.get()) {
            s.flight = true;
            t.putBoolean("tkFlight", true);
        } else if (!p.isCreative() && !p.isSpectator() && !AstralManager.isAstral(p)) {
            p.resetFallDistance();
            if (flew && AstralConfig.TK_FLIGHT.get()) {
                s.flight = true;
                t.putBoolean("tkFlight", true);
                sync(p, s);
                Abilities a = p.getAbilities();
                a.mayfly = true;
                a.flying = !p.onGround();
                p.onUpdateAbilities();
            } else if (flew || (kept & F_GLIDE) != 0) {
                s.glide = true;
            }
        }
        keep(p, s.flags());
    }

    /** What was on stays noted on the player and is taken up again by {@link #onLogin}; only what is held is let go. */
    static void onLogout(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null) return;
        letGo(p, s);
        for (TelekineticBlockEntity e : s.orbit) e.dropAsFalling();
        keep(p, s.flags());
        STATES.remove(p.getUUID());
        AstralRegistry.SERVER_GLIDING.remove(p.getUUID());
        BlackHoles.forget(p);
        Starfall.forget(p);
    }

    static void onDeath(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null) return;
        letGo(p, s);
        for (TelekineticBlockEntity e : s.orbit) e.dropAsFalling();
        s.orbit.clear();
        s.active = false;
        s.shield = false;
        s.chargeStart = -1;
        s.flight = false;
        s.glide = false;
        s.esp = false;
        data(p).remove("tkFlight");
        s.meditating = false;
        keep(p, s.flags());
    }

    static void onDimension(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null) return;
        letGo(p, s);
        for (TelekineticBlockEntity e : s.orbit) e.dropAsFalling();
        s.orbit.clear();
    }

    static void onGameMode(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s != null) s.glide = false;
        if (s != null && s.flight) {
            // the new game mode sets the abilities itself
            s.flight = false;
            data(p).remove("tkFlight");
        }
    }

    static void shutdown(MinecraftServer server) {
        for (UUID id : new ArrayList<>(STATES.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) onLogout(p);
        }
        STATES.clear();
    }

    private static CompoundTag data(ServerPlayer p) {
        CompoundTag root = dev.asterion.astral.fabric.Kept.of(p);
        if (!root.contains(TAG, Tag.TAG_COMPOUND)) root.put(TAG, new CompoundTag());
        return root.getCompound(TAG);
    }

    private Telekinesis() {}
}

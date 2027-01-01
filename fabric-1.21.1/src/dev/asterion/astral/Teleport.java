package dev.asterion.astral;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Teleporting, in the body or as a spirit: to a point in sight, to a spot picked on the sky map, or to another player.
 * Every jump is cast: the cast starts as soon as you begin choosing where to go (CHARGE), and plays for as long as you
 * choose, the caster rising half a block and threads of light gathering round them; once a spot is picked it surges
 * for {@link #SELECT_TICKS} more, the caster blazing with light, and then they vanish in a burst.
 */
public final class Teleport {
    public static final int SIGHT = 0, MAP = 1, PLAYER = 2, QUERY = 3, CHARGE = 4, CANCEL = 5;
    /** How long the cast takes to gather fully while you choose (it keeps going for as long as you do). */
    public static final int CHARGE_TICKS = 30;
    /** From picking the spot to the peak (DEPART): 400 ms of surge. */
    public static final int SELECT_TICKS = 8;
    /** Ticks from the peak (DEPART) to the jump itself: the client's warp-out. */
    public static final int WARP_TICKS = 6;
    /** Cast phases, as sent in {@link AstralNetwork.CastPayload}. */
    public static final int CAST_START = 0, CAST_DEPART = 1, CAST_ARRIVE = 2, CAST_CANCEL = 3, CAST_RELEASE = 4;
    /** A cast nobody finishes (a map left open) fizzles after this long. */
    private static final int CHARGE_LIMIT = 20 * 120;

    private static final class Pending {
        final long departAt, jumpAt;
        final ServerLevel level;
        final Vec3 to;
        final UUID target;
        boolean departed;

        Pending(long departAt, long jumpAt, ServerLevel level, Vec3 to, UUID target) {
            this.departAt = departAt;
            this.jumpAt = jumpAt;
            this.level = level;
            this.to = to;
            this.target = target;
        }
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Long> CHARGING = new HashMap<>();
    private static final Map<UUID, Long> LAST_QUERY = new HashMap<>();

    /** Focus a jump costs before the telekinesis cost multiplier: a little to start, more the further it goes. */
    public static float cost(double distance) {
        return (float) Math.min(80.0, 4.0 + distance * 0.12);
    }

    public static int mapRadius() {
        return AstralConfig.TP_MAP_CHUNKS.get() * 16;
    }

    public static void handle(ServerPlayer p, AstralNetwork.TeleportPayload msg) {
        if (msg.mode() == QUERY) {
            sendSouls(p);
            return;
        }
        if (PENDING.containsKey(p.getUUID()) || p.isSpectator()) return;
        if (msg.mode() == CHARGE) {
            if (AstralConfig.TELEPORT.get() && !CHARGING.containsKey(p.getUUID())) {
                CHARGING.put(p.getUUID(), p.serverLevel().getGameTime());
                cast(p, CAST_START, p.position());
            }
            return;
        }
        if (msg.mode() == CANCEL) {
            if (CHARGING.remove(p.getUUID()) != null) cast(p, CAST_CANCEL, p.position());
            return;
        }
        if (Pocket.inside(p)) {
            fail(p, "pocket");
            return;
        }
        if (!AstralConfig.TELEPORT.get()) {
            fail(p, "disabled");
            return;
        }
        ServerLevel level = p.serverLevel();
        Vec3 to;
        UUID target = null;
        switch (msg.mode()) {
            case SIGHT, MAP -> {
                to = new Vec3(msg.x(), msg.y(), msg.z());
                double reach = msg.mode() == SIGHT ? AstralConfig.TP_SIGHT_RANGE.get() * Skill.growth(p) * SkillTree.times(p, SkillTree.Star.FARSIGHT, 1.4) + 3.0 : mapRadius() + 8.0;
                boolean inReach = msg.mode() == SIGHT ? to.distanceTo(p.getEyePosition()) <= reach
                        : Math.max(Math.abs(to.x - p.getX()), Math.abs(to.z - p.getZ())) <= reach;
                if (!inReach || !level.isLoaded(BlockPos.containing(to))) {
                    fail(p, "out_of_reach");
                    return;
                }
                to = room(p, level, to);
                if (to == null) {
                    fail(p, "no_room");
                    return;
                }
            }
            case PLAYER -> {
                if (!AstralConfig.TP_TO_PLAYERS.get()) {
                    fail(p, "disabled");
                    return;
                }
                ServerPlayer other = msg.target() == null ? null : p.server.getPlayerList().getPlayer(msg.target());
                if (other == null || other == p || other.isSpectator()) {
                    fail(p, "gone");
                    return;
                }
                if (other.level() != level) {
                    fail(p, "other_world");
                    return;
                }
                to = other.position();
                target = other.getUUID();
            }
            default -> {
                return;
            }
        }
        if (!p.isCreative() && !Telekinesis.payFocus(p, cost(to.distanceTo(p.position())) * (float) SkillTree.times(p, SkillTree.Star.STEP, 0.75))) {
            if (CHARGING.remove(p.getUUID()) != null) cast(p, CAST_CANCEL, p.position());
            AstralNetwork.sendToPlayer(p, new AstralNetwork.TeleportResultPayload(false));
            return;
        }
        long now = level.getGameTime();
        if (CHARGING.remove(p.getUUID()) == null) cast(p, CAST_START, p.position());
        // the spot is picked: the cast surges for a moment, then the caster goes
        cast(p, CAST_RELEASE, p.position());
        PENDING.put(p.getUUID(), new Pending(now + SELECT_TICKS, now + SELECT_TICKS + WARP_TICKS, level, to, target));
    }

    /** Tells the caster and everyone watching them how the cast goes. */
    private static void cast(ServerPlayer p, int phase, Vec3 at) {
        AstralNetwork.sendTrackingAndSelf(p, new AstralNetwork.CastPayload(p.getId(), phase, at.x, at.y, at.z));
    }

    /** A body (or a spirit that has lowered itself to the physical plane) needs room to stand; a phasing spirit goes anywhere. */
    private static Vec3 room(ServerPlayer p, ServerLevel level, Vec3 to) {
        if (AstralRegistry.phases(p)) return to;
        for (int up = 0; up <= 2; up++) {
            Vec3 at = to.add(0, up, 0);
            if (level.noCollision(p, p.getBoundingBox().move(at.subtract(p.position())).deflate(1.0E-3))) return at;
        }
        return null;
    }

    static void tick(ServerPlayer p) {
        long now = p.serverLevel().getGameTime();
        Long charged = CHARGING.get(p.getUUID());
        if (charged != null && (now - charged > CHARGE_LIMIT || !p.isAlive())) {
            CHARGING.remove(p.getUUID());
            cast(p, CAST_CANCEL, p.position());
        }
        Pending pd = PENDING.get(p.getUUID());
        if (pd == null) return;
        if (!pd.departed && now >= pd.departAt) {
            pd.departed = true;
            cast(p, CAST_DEPART, p.position());
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8F, 1.4F);
        }
        if (now < pd.jumpAt) return;
        PENDING.remove(p.getUUID());
        if (p.level() != pd.level || !p.isAlive()) {
            cast(p, CAST_CANCEL, p.position());
            AstralNetwork.sendToPlayer(p, new AstralNetwork.TeleportResultPayload(false));
            return;
        }
        Vec3 to = pd.to;
        if (pd.target != null) {
            ServerPlayer other = p.server.getPlayerList().getPlayer(pd.target);
            if (other == null || other.level() != pd.level) {
                cast(p, CAST_CANCEL, p.position());
                fail(p, "gone");
                return;
            }
            to = other.position(); // they may have moved during the warp
        }
        Vec3 from = p.position();
        p.teleportTo(pd.level, to.x, to.y, to.z, p.getYRot(), p.getXRot());
        p.resetFallDistance();
        // the light show itself is drawn by every client from the cast messages; this is only glitter lingering where they stood
        Fx.send(pd.level, Fx.TP_LINGER, from.x, from.y, from.z, 0.0F);
        Fx.send(pd.level, Fx.TP_ARRIVE, to.x, to.y, to.z, 0.0F);
        cast(p, CAST_ARRIVE, from);
        pd.level.playSound(null, from.x, from.y, from.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.7F, 1.6F);
        pd.level.playSound(null, to.x, to.y, to.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, 1.5F);
        AstralNetwork.sendToPlayer(p, new AstralNetwork.TeleportResultPayload(true));
    }

    private static void fail(ServerPlayer p, String why) {
        if (CHARGING.remove(p.getUUID()) != null) cast(p, CAST_CANCEL, p.position());
        AstralManager.feedback(p, Component.translatable("message.asterian_astral.tp." + why), 0xFF9FB8);
        AstralNetwork.sendToPlayer(p, new AstralNetwork.TeleportResultPayload(false));
    }

    /** Where everyone else is, for the soul-finding mode and the map. At most four answers a second. */
    private static void sendSouls(ServerPlayer p) {
        long now = p.serverLevel().getGameTime();
        Long last = LAST_QUERY.get(p.getUUID());
        if (last != null && now - last < 5) return;
        LAST_QUERY.put(p.getUUID(), now);
        List<AstralNetwork.Soul> list = new ArrayList<>();
        if (AstralConfig.TP_TO_PLAYERS.get()) {
            for (ServerPlayer o : p.server.getPlayerList().getPlayers()) {
                if (o == p || o.isSpectator()) continue;
                list.add(new AstralNetwork.Soul(o.getUUID(), o.getGameProfile().getName(), o.level().dimension().location().toString(), o.getX(), o.getY(), o.getZ()));
            }
        }
        AstralNetwork.sendToPlayer(p, new AstralNetwork.SoulsPayload(list));
    }

    static void forget(ServerPlayer p) {
        PENDING.remove(p.getUUID());
        CHARGING.remove(p.getUUID());
        LAST_QUERY.remove(p.getUUID());
    }

    private Teleport() {}
}

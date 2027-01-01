package dev.asterion.astral;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Dream walking: a spirit slips into the dream of a sleeping player near it, a starry space like the pocket realm but
 * shared, where the sleeper and every visitor float and see one another. Nobody moves in the world meanwhile. The
 * dream ends when the sleeper wakes or the last visitor goes; either may step out with the pocket key.
 */
public final class Dreams {
    private static final double REACH = 12.0;

    private static final class Place {
        Vec3 at;
        float yaw, pitch;

        Place(Vec3 at, float yaw) {
            this.at = at;
            this.yaw = yaw;
        }
    }

    /** By sleeper: everyone in the dream (the sleeper first) and where they float. */
    private static final Map<UUID, Map<UUID, Place>> DREAMS = new HashMap<>();

    private static UUID dreamOf(UUID who) {
        for (Map.Entry<UUID, Map<UUID, Place>> e : DREAMS.entrySet()) if (e.getValue().containsKey(who)) return e.getKey();
        return null;
    }

    public static boolean inside(ServerPlayer p) {
        return !DREAMS.isEmpty() && dreamOf(p.getUUID()) != null;
    }

    /** For the sleep mixin: a visited sleeper sleeps on, so the night is not skipped out from under the dream. */
    public static boolean visited(net.minecraft.world.entity.player.Player sleeper) {
        return sleeper instanceof ServerPlayer && DREAMS.containsKey(sleeper.getUUID());
    }

    static void enter(ServerPlayer p) {
        if (!AstralManager.isAstral(p) || AstralManager.riding(p)) {
            Powers.say(p, "dream.body", Powers.WARN);
            return;
        }
        double reach = REACH * SkillTree.times(p, SkillTree.Star.DREAMER, 3.0);
        Vec3 look = p.getLookAngle(), eye = p.getEyePosition();
        ServerPlayer best = null;
        double bestScore = Double.MAX_VALUE;
        for (ServerPlayer o : p.serverLevel().players()) {
            if (o == p || !o.isSleeping()) continue;
            Vec3 d = o.position().subtract(eye);
            double dist = d.length();
            if (dist > reach) continue;
            double score = dist * (2.0 - d.normalize().dot(look)); // the one you look at, else the nearest
            if (score < bestScore) {
                bestScore = score;
                best = o;
            }
        }
        if (best == null) {
            Powers.say(p, "dream.nobody", Powers.WARN);
            return;
        }
        if (!Telekinesis.payFocus(p, 15.0F)) return;
        Map<UUID, Place> dream = DREAMS.get(best.getUUID());
        if (dream == null) {
            dream = new LinkedHashMap<>();
            dream.put(best.getUUID(), new Place(new Vec3(0, 0, 4), 180.0F));
            DREAMS.put(best.getUUID(), dream);
        }
        int n = dream.size(); // visitors side by side, facing the dreamer
        dream.put(p.getUUID(), new Place(new Vec3((n % 2 == 0 ? 1 : -1) * (n / 2) * 2.0, 0, -1.0), 0.0F));
        Powers.say(p, "dream.enter", Powers.NORMAL, best.getDisplayName());
        Powers.say(best, "dream.visited", Powers.NORMAL, p.getDisplayName());
        for (ServerPlayer o : new ServerPlayer[] {p, best}) {
            o.serverLevel().playSound(null, o.getX(), o.getY(), o.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8F, 0.9F);
        }
        send(p.server, best.getUUID(), dream);
    }

    /** A member's own eye, as their client moves it. {@code turn} packs yaw and pitch, a byte each, in 256ths of a turn. */
    static void move(ServerPlayer p, double x, double y, double z, int turn) {
        UUID id = dreamOf(p.getUUID());
        if (id == null) return;
        Place pl = DREAMS.get(id).get(p.getUUID());
        Vec3 at = new Vec3(x, y, z);
        double l = at.length(), max = Pocket.ROOM - 1.0;
        if (!Double.isFinite(l)) return;
        pl.at = l > max ? at.scale(max / l) : at;
        pl.yaw = (byte) (turn >> 8) * 360.0F / 256.0F;
        pl.pitch = (byte) turn * 360.0F / 256.0F;
    }

    /** Runs for every player; a sleeper keeps their dream going, and anyone who no longer belongs in one steps out. */
    static void tick(ServerPlayer p) {
        if (DREAMS.isEmpty()) return;
        UUID id = dreamOf(p.getUUID());
        if (id == null) return;
        if (id.equals(p.getUUID())) {
            Map<UUID, Place> dream = DREAMS.get(id);
            if (!p.isSleeping() || dream.size() < 2) {
                end(p.server, id);
                return;
            }
            if (p.tickCount % 2 == 0) send(p.server, id, dream);
        } else if (!AstralManager.isAstral(p) || p.server.getPlayerList().getPlayer(id) == null) {
            leave(p, true);
        }
    }

    static void leave(ServerPlayer p, boolean quiet) {
        UUID id = dreamOf(p.getUUID());
        if (id == null) return;
        if (!quiet) p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8F, 0.7F);
        Map<UUID, Place> dream = DREAMS.get(id);
        if (id.equals(p.getUUID()) || dream.size() <= 2) {
            end(p.server, id);
            return;
        }
        dream.remove(p.getUUID());
        AstralNetwork.sendToPlayer(p, AstralNetwork.DreamPayload.outside());
    }

    private static void end(MinecraftServer server, UUID id) {
        Map<UUID, Place> dream = DREAMS.remove(id);
        if (dream == null) return;
        for (UUID m : dream.keySet()) {
            ServerPlayer o = server.getPlayerList().getPlayer(m);
            if (o != null) AstralNetwork.sendToPlayer(o, AstralNetwork.DreamPayload.outside());
        }
    }

    private static void send(MinecraftServer server, UUID id, Map<UUID, Place> dream) {
        List<AstralNetwork.Dreamer> list = new ArrayList<>();
        for (Map.Entry<UUID, Place> e : dream.entrySet()) {
            Place pl = e.getValue();
            ServerPlayer o = server.getPlayerList().getPlayer(e.getKey());
            list.add(new AstralNetwork.Dreamer(e.getKey(), o == null ? "" : o.getGameProfile().getName(), (float) pl.at.x, (float) pl.at.y, (float) pl.at.z, pl.yaw, pl.pitch));
        }
        AstralNetwork.DreamPayload msg = new AstralNetwork.DreamPayload(true, id, list);
        for (UUID m : dream.keySet()) {
            ServerPlayer o = server.getPlayerList().getPlayer(m);
            if (o != null) AstralNetwork.sendToPlayer(o, msg);
        }
    }

    static void clear() {
        DREAMS.clear();
    }

    private Dreams() {}
}

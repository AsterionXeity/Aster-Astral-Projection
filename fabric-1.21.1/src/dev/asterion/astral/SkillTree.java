package dev.asterion.astral;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * The constellation tree: every level past the first gives one point, and points light stars. Each constellation is a
 * path; a star can be lit once the one it hangs from is. Stars only ever add to a power: nothing you could do without
 * them is locked away. Which are lit is kept with the player as bits, one for each star, in the order below.
 */
public final class SkillTree {
    public enum Path { COMBAT, SPIRIT, SPACE, MIND }

    /** Offsets are where the star sits in its constellation, in degrees right and up of its middle. */
    public enum Star {
        FORCE(Path.COMBAT, null, 1, 0, -17),
        GRIP(Path.COMBAT, FORCE, 1, -10, -8),
        MIGHT(Path.COMBAT, FORCE, 2, 7, -5),
        ORBIT(Path.COMBAT, GRIP, 2, -17, 3),
        BULWARK(Path.COMBAT, MIGHT, 2, 15, 5),
        CRUSH(Path.COMBAT, MIGHT, 3, 1, 14),

        CORD(Path.SPIRIT, null, 1, -16, -10),
        LINGER(Path.SPIRIT, CORD, 1, -6, -3),
        DREAMER(Path.SPIRIT, LINGER, 1, -10, 9),
        GUEST(Path.SPIRIT, LINGER, 2, 5, -9),
        MIRROR(Path.SPIRIT, LINGER, 2, 6, 6),
        UNBOUND(Path.SPIRIT, MIRROR, 3, 17, 12),

        STEP(Path.SPACE, null, 1, -17, 2),
        FARSIGHT(Path.SPACE, STEP, 1, -8, 11),
        WELL(Path.SPACE, STEP, 1, -7, -8),
        GATES(Path.SPACE, FARSIGHT, 2, 5, 9),
        HOLD(Path.SPACE, WELL, 2, 6, -9),
        ECHO(Path.SPACE, GATES, 3, 17, 1),

        CALM(Path.MIND, null, 1, 0, -14),
        DEPTH(Path.MIND, CALM, 1, 10, -6),
        INSIGHT(Path.MIND, CALM, 2, -10, -6),
        CHOIR(Path.MIND, INSIGHT, 2, -12, 7),
        MENDER(Path.MIND, DEPTH, 2, 12, 7),
        THRIFT(Path.MIND, MENDER, 3, 0, 15);

        public final Path path;
        public final Star parent;
        public final int cost;
        public final float x, y;

        Star(Path path, Star parent, int cost, float x, float y) {
            this.path = path;
            this.parent = parent;
            this.cost = cost;
            this.x = x;
            this.y = y;
        }

        public long bit() {
            return 1L << ordinal();
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final String TAG = "asterian_astral", KEY = "stars";

    /** Client: the stars the local player has lit. */
    public static volatile long clientLit;

    // ------------------------------------------------------------------ both sides

    public static boolean lit(long bits, Star s) {
        return (bits & s.bit()) != 0;
    }

    public static int spent(long bits) {
        int n = 0;
        for (Star s : Star.values()) if (lit(bits, s)) n += s.cost;
        return n;
    }

    /** Points left to spend at a level (never below none, should the level have been set back). */
    public static int points(long bits, int level) {
        return Math.max(0, level - 1 - spent(bits));
    }

    /** The same for the local player, on the client. */
    public static double clientTimes(Star s, double with) {
        return lit(clientLit, s) ? with : 1.0;
    }

    // ------------------------------------------------------------------ server

    static boolean has(Player p, Star s) {
        return AstralConfig.SKILL_TREE.get() && lit(bits(p), s);
    }

    /** {@code with} if the star is lit, 1 if not. */
    static double times(Player p, Star s, double with) {
        return has(p, s) ? with : 1.0;
    }

    private static long bits(Player p) {
        return data(p).getLong(KEY);
    }

    static void light(ServerPlayer p, int id) {
        if (!AstralConfig.SKILL_TREE.get() || id < 0 || id >= Star.values().length) return;
        Star s = Star.values()[id];
        long bits = bits(p);
        if (lit(bits, s) || (s.parent != null && !lit(bits, s.parent)) || points(bits, Skill.level(p)) < s.cost) {
            sync(p);
            return;
        }
        data(p).putLong(KEY, bits | s.bit());
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.5F);
        sync(p);
        Telekinesis.skillChanged(p);
    }

    /** Puts every star out and hands the points back. */
    static void clear(ServerPlayer p) {
        if (bits(p) == 0L) return;
        data(p).remove(KEY);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.8F, 0.8F);
        sync(p);
        Telekinesis.skillChanged(p);
    }

    static int free(Player p) {
        return points(bits(p), Skill.level(p));
    }

    static int used(Player p) {
        return spent(bits(p));
    }

    static void sync(ServerPlayer p) {
        AstralNetwork.sendToPlayer(p, new AstralNetwork.StarsPayload(AstralConfig.SKILL_TREE.get() ? bits(p) : 0L));
    }

    static void copy(Player from, Player to) {
        long bits = bits(from);
        if (bits != 0L) data(to).putLong(KEY, bits);
    }

    private static CompoundTag data(Player p) {
        CompoundTag root = dev.asterion.astral.fabric.Kept.of(p);
        if (!root.contains(TAG, Tag.TAG_COMPOUND)) root.put(TAG, new CompoundTag());
        return root.getCompound(TAG);
    }

    private SkillTree() {}
}

package dev.asterion.astral;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * Astral skill: every point of focus you spend on a power trains it, and so does every moment of meditation (more
 * the longer you sit). Each level widens your focus pool and makes the
 * powers stronger. The math is shared by both sides (the client learns its level from the focus sync); the
 * experience itself is kept on the server, with the player, through death.
 */
public final class Skill {
    private static final String TAG = "asterian_astral";
    private static final String KEY = "skillXp";

    // ------------------------------------------------------------------ the curve (both sides)

    public static int maxLevel() {
        return AstralConfig.SKILL_MAX_LEVEL.get();
    }

    /** Experience (focus spent) to go from {@code level} to the next. */
    public static double toNext(int level) {
        return (100.0 + 25.0 * level) / Math.max(0.01, AstralConfig.SKILL_GAIN.get());
    }

    /** Total experience at which {@code level} is reached (level 1 is where everyone starts). */
    public static double xpAt(int level) {
        double t = 0.0;
        for (int l = 1; l < level; l++) t += toNext(l);
        return t;
    }

    public static int levelFor(double xp) {
        int level = 1, max = maxLevel();
        double t = 0.0;
        while (level < max) {
            t += toNext(level);
            if (xp < t) break;
            level++;
        }
        return level;
    }

    /** How far through the current level, 0..1 (1 at the top level). */
    public static float progress(double xp) {
        int level = levelFor(xp);
        if (level >= maxLevel()) return 1.0F;
        return (float) Math.max(0.0, Math.min(1.0, (xp - xpAt(level)) / toNext(level)));
    }

    /** The focus pool at a level. */
    public static float cap(int level) {
        return Telekinesis.MAX_FOCUS + (float) (AstralConfig.SKILL_FOCUS_PER_LEVEL.get() * (Math.max(1, level) - 1));
    }

    /** How hard the powers hit at a level: damage and shielding go by this. */
    public static float power(int level) {
        return 1.0F + (float) (AstralConfig.SKILL_POWER_PER_LEVEL.get() * (Math.max(1, level) - 1));
    }

    /** How fast focus gathers in meditation at a level (1 at level 1). */
    public static float gathering(int level) {
        return 1.0F + (float) (AstralConfig.MEDITATE_PER_LEVEL.get() * (Math.max(1, level) - 1));
    }

    /** How far the powers reach and how long they last: half the gain of {@link #power}. */
    public static double growth(int level) {
        return 1.0 + (power(level) - 1.0) * 0.5;
    }

    // ------------------------------------------------------------------ a player's skill (server)

    public static double xp(Player p) {
        return data(p).getDouble(KEY);
    }

    public static int level(Player p) {
        return levelFor(xp(p));
    }

    public static float cap(Player p) {
        return cap(level(p)) * (float) SkillTree.times(p, SkillTree.Star.DEPTH, 1.2);
    }

    public static float power(Player p) {
        return power(level(p));
    }

    public static float gathering(Player p) {
        return gathering(level(p));
    }

    public static double growth(Player p) {
        return growth(level(p));
    }

    /** Spent focus becomes experience; a new level is announced. */
    static void gain(ServerPlayer p, double amount) {
        if (amount <= 0.0) return;
        double before = xp(p);
        int was = levelFor(before);
        if (was >= maxLevel()) return;
        double after = before + amount * SkillTree.times(p, SkillTree.Star.INSIGHT, 1.2);
        data(p).putDouble(KEY, after);
        int now = levelFor(after);
        if (now > was) leveled(p, now);
    }

    /** For the command: puts a player at the start of a level. */
    static void setLevel(ServerPlayer p, int level) {
        int l = Math.max(1, Math.min(maxLevel(), level));
        data(p).putDouble(KEY, xpAt(l));
        Telekinesis.skillChanged(p);
    }

    /** For the command: gives (or takes) experience. */
    static void addXp(ServerPlayer p, double amount) {
        int was = level(p);
        data(p).putDouble(KEY, Math.max(0.0, xp(p) + amount));
        if (level(p) > was) leveled(p, level(p));
        else Telekinesis.skillChanged(p);
    }

    private static void leveled(ServerPlayer p, int level) {
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.2F);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.6F);
        Fx.send(p.serverLevel(), Fx.LEVEL_UP, p.getX(), p.getY(), p.getZ(), 0.0F);
        AstralManager.feedback(p, Component.translatable("message.asterian_astral.skill.level_up", level, Math.round(cap(p))), 0xC9B6FF);
        Telekinesis.skillChanged(p);
    }

    /** The skill stays yours through death. */
    static void copy(Player from, Player to) {
        double xp = xp(from);
        if (xp > 0.0) data(to).putDouble(KEY, xp);
    }

    private static CompoundTag data(Player p) {
        CompoundTag root = dev.asterion.astral.fabric.Kept.of(p);
        if (!root.contains(TAG, Tag.TAG_COMPOUND)) root.put(TAG, new CompoundTag());
        return root.getCompound(TAG);
    }

    private Skill() {}
}

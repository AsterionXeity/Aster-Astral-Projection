package dev.asterion.astral;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntBiFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * /astral: stats, level get|set|add, xp add, focus fill|set, cast, set|get|settings|reset|preset, stop, flashing, and
 * project|return|plane|status. Your own things need no rights; everything else needs permission level 2.
 */
public final class AstralCommands {
    private static final int ACCENT = 0xC9B6FF, PALE = 0x9FB4FF, WARM = 0xFFB3E6;

    /** Abilities /astral cast knows, and what each does; the flag is the ability's second use. */
    private static final Map<String, Integer> CASTS = Map.ofEntries(Map.entry("quasar", Powers.QUASAR), Map.entry("star", Powers.STAR), Map.entry("end", Powers.END),
            Map.entry("black_hole", Telekinesis.HOLE), Map.entry("constellation", Telekinesis.HOLE), Map.entry("burst", Telekinesis.CHARGE), Map.entry("shield", Telekinesis.SHIELD),
            Map.entry("flight", Telekinesis.FLIGHT), Map.entry("rift", Powers.RIFT), Map.entry("gravity", Powers.GRAVITY), Map.entry("double", Powers.DOUBLE), Map.entry("mend", Powers.MEND));

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("astral");
        root.executes(c -> help(c.getSource()));
        root.then(Commands.literal("help").executes(c -> help(c.getSource())));

        // ---- you, your level and your focus
        root.then(who(Commands.literal("stats"), AstralCommands::stats));
        LiteralArgumentBuilder<CommandSourceStack> level = who(Commands.literal("level"), AstralCommands::stats);
        level.then(op("set").then(number("level", IntegerArgumentType.integer(1), (src, ps, c) -> {
            for (ServerPlayer p : ps) {
                Skill.setLevel(p, IntegerArgumentType.getInteger(c, "level"));
                told(src, p);
            }
            return ps.size();
        })));
        level.then(op("add").then(number("levels", IntegerArgumentType.integer(), (src, ps, c) -> {
            for (ServerPlayer p : ps) {
                Skill.setLevel(p, Skill.level(p) + IntegerArgumentType.getInteger(c, "levels"));
                told(src, p);
            }
            return ps.size();
        })));
        level.then(op("max").executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            Skill.setLevel(p, Skill.maxLevel());
            told(c.getSource(), p);
            return 1;
        }));
        root.then(level);
        root.then(op("xp").then(Commands.literal("add").then(number("amount", DoubleArgumentType.doubleArg(), (src, ps, c) -> {
            for (ServerPlayer p : ps) {
                Skill.addXp(p, DoubleArgumentType.getDouble(c, "amount"));
                told(src, p);
            }
            return ps.size();
        }))));
        LiteralArgumentBuilder<CommandSourceStack> focus = op("focus");
        focus.then(who(Commands.literal("fill"), (src, ps) -> {
            for (ServerPlayer p : ps) {
                Telekinesis.setFocus(p, Float.MAX_VALUE);
                src.sendSuccess(() -> Component.translatable("commands.asterian_astral.focus", p.getDisplayName(), Math.round(Telekinesis.focus(p)), Math.round(Skill.cap(p))), true);
            }
            return ps.size();
        }));
        root.then(focus);

        // ---- the great effects: sizes, presets, stopping them
        root.then(op("set").then(Commands.argument("setting", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(Tune.keys().stream().map(k -> k.name), b))
                .then(Commands.argument("value", DoubleArgumentType.doubleArg())
                        .executes(c -> set(c.getSource(), StringArgumentType.getString(c, "setting"), DoubleArgumentType.getDouble(c, "value"))))));
        root.then(Commands.literal("get").then(Commands.argument("setting", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(Tune.keys().stream().map(k -> k.name), b))
                .executes(c -> get(c.getSource(), StringArgumentType.getString(c, "setting")))));
        root.then(Commands.literal("settings").executes(c -> settings(c.getSource(), ""))
                .then(Commands.argument("group", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(Tune.keys().stream().map(k -> k.name.split("\\.")[0]).distinct(), b))
                        .executes(c -> settings(c.getSource(), StringArgumentType.getString(c, "group")))));
        root.then(op("reset").executes(c -> preset(c.getSource(), "normal")).then(Commands.argument("setting", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(Tune.keys().stream().map(k -> k.name), b))
                .executes(c -> {
                    Tune.Key k = Tune.find(StringArgumentType.getString(c, "setting"));
                    return set(c.getSource(), StringArgumentType.getString(c, "setting"), k == null ? 0.0 : k.normal);
                })));
        LiteralArgumentBuilder<CommandSourceStack> preset = op("preset");
        for (String name : List.of("normal", "max", "gentle")) preset.then(Commands.literal(name).executes(c -> preset(c.getSource(), name)));
        root.then(preset);
        root.then(op("stop").executes(c -> stop(c.getSource())));
        LiteralArgumentBuilder<CommandSourceStack> cast = op("cast");
        CASTS.keySet().stream().sorted().forEach(name -> cast.then(Commands.literal(name).executes(c -> cast(c.getSource(), name, false)).then(Commands.literal("sneaking").executes(c -> cast(c.getSource(), name, true)))));
        // a black hole opens at once, as if it had been held for this long
        cast.then(Commands.literal("black_hole").then(Commands.argument("seconds", DoubleArgumentType.doubleArg(0.0)).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            Telekinesis.setFocus(p, Float.MAX_VALUE);
            BlackHoles.open(p, (float) Math.min(1.0, DoubleArgumentType.getDouble(c, "seconds") / Math.max(0.05, Tune.HOLE_CHARGE.get())), true);
            return 1;
        })));
        root.then(cast);

        // ---- your own screen
        root.then(Commands.literal("flashing").then(Commands.literal("reduce").executes(c -> flashing(c.getSource(), true))).then(Commands.literal("normal").executes(c -> flashing(c.getSource(), false))));

        // ---- projecting
        root.then(who(Commands.literal("project"), (src, ps) -> project(src, ps, !(ps.size() == 1 && src.getEntity() == ps.iterator().next()))));
        root.then(who(Commands.literal("return"), AstralCommands::ret));
        root.then(Commands.literal("plane").executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            if (!AstralManager.isAstral(p)) {
                c.getSource().sendFailure(Component.translatable("commands.asterian_astral.not_projecting", p.getDisplayName()));
                return 0;
            }
            AstralManager.togglePlane(p);
            return 1;
        }));
        root.then(who(Commands.literal("status"), AstralCommands::status));
        d.register(root);
    }

    // ------------------------------------------------------------------ building blocks

    private interface Doing {
        int go(CommandSourceStack src, Collection<ServerPlayer> players, CommandContext<CommandSourceStack> c) throws CommandSyntaxException;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> op(String name) {
        return Commands.literal(name).requires(s -> s.hasPermission(2));
    }

    /** "... " for yourself, "... players" for others. */
    private static LiteralArgumentBuilder<CommandSourceStack> who(LiteralArgumentBuilder<CommandSourceStack> at, ToIntBiFunction<CommandSourceStack, Collection<ServerPlayer>> what) {
        return at.executes(c -> what.applyAsInt(c.getSource(), self(c.getSource())))
                .then(Commands.argument("players", EntityArgument.players()).requires(s -> s.hasPermission(2))
                        .executes(c -> what.applyAsInt(c.getSource(), EntityArgument.getPlayers(c, "players"))));
    }

    private static <T> ArgumentBuilder<CommandSourceStack, ?> number(String name, com.mojang.brigadier.arguments.ArgumentType<T> type, Doing what) {
        return Commands.argument(name, type).executes(c -> what.go(c.getSource(), self(c.getSource()), c))
                .then(Commands.argument("players", EntityArgument.players()).executes(c -> what.go(c.getSource(), EntityArgument.getPlayers(c, "players"), c)));
    }

    private static Collection<ServerPlayer> self(CommandSourceStack src) throws CommandSyntaxException {
        return List.of(src.getPlayerOrException());
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("commands.asterian_astral." + key, args);
    }

    private static void line(CommandSourceStack src, Component c) {
        src.sendSuccess(() -> c, false);
    }

    private static void row(CommandSourceStack src, String key, Object... values) {
        line(src, Component.literal("  ").append(text(key + ".name").withStyle(s -> s.withColor(PALE))).append(" ").append(text(key, values).withStyle(ChatFormatting.WHITE)));
    }

    private static String n(double v) {
        return String.format(java.util.Locale.ROOT, "%,d", Math.round(v));
    }

    private static int help(CommandSourceStack src) {
        line(src, text("help.title").withStyle(s -> s.withColor(ACCENT)));
        for (String s : List.of("stats", "level", "focus", "cast", "settings", "preset", "stop", "flashing", "project")) row(src, "help." + s);
        return 1;
    }

    // ------------------------------------------------------------------ levels

    private static int stats(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            double xp = Skill.xp(p);
            int level = Skill.levelFor(xp);
            boolean top = level >= Skill.maxLevel();
            line(src, text("stats.title", p.getDisplayName(), level, Skill.maxLevel()).withStyle(s -> s.withColor(ACCENT)));
            float k = Skill.progress(xp);
            StringBuilder bar = new StringBuilder();
            for (int i = 0; i < 20; i++) bar.append(i < Math.round(k * 20.0F) ? '|' : '.');
            if (top) row(src, "stats.xp_top", n(xp));
            else row(src, "stats.xp", bar.toString(), n(xp - Skill.xpAt(level)), n(Skill.toNext(level)), n(Skill.toNext(level) - (xp - Skill.xpAt(level))));
            row(src, "stats.focus", n(Telekinesis.focus(p)), n(Skill.cap(p)));
            row(src, "stats.power", Math.round(Skill.power(p) * 100.0F), Math.round(Skill.growth(p) * 100.0), Math.round(Skill.gathering(p) * 100.0F));
            row(src, "stats.stars", SkillTree.free(p), SkillTree.used(p));
            double g = Marvels.growth(p);
            row(src, "stats.reach", n(Tune.QUASAR_RADIUS.get() * g), n(Tune.QUASAR_BLAST.get() * g), n(Tune.STAR_BLAST.get() * g), n(Tune.HOLE_RADIUS.get() * g), n(Tune.END_RADIUS.get()));
        }
        int[] r = Ruin.state();
        row(src, "stats.world", n(Ruin.blocksEver), r[2], n(r[0] + r[1]), String.format(java.util.Locale.ROOT, "%.1f", Ruin.spent));
        return players.size();
    }

    private static void told(CommandSourceStack src, ServerPlayer p) {
        src.sendSuccess(() -> text("level.now", p.getDisplayName(), Skill.level(p), Skill.maxLevel(), n(Skill.cap(p)), Math.round(Skill.power(p) * 100.0F)), true);
    }

    // ------------------------------------------------------------------ sizes

    private static void sync(CommandSourceStack src) {
        Tune.save();
        for (ServerPlayer p : src.getServer().getPlayerList().getPlayers()) AstralNetwork.sendToPlayer(p, new AstralNetwork.TunePayload(Tune.all()));
    }

    private static int set(CommandSourceStack src, String name, double value) {
        Tune.Key k = Tune.find(name);
        if (k == null) {
            src.sendFailure(text("set.unknown", name));
            return 0;
        }
        Tune.set(k, value);
        sync(src);
        src.sendSuccess(() -> text("set.done", k.name, Tune.show(k.get()), Tune.show(k.normal)), true);
        return 1;
    }

    private static MutableComponent shown(Tune.Key k) {
        boolean own = k.get() != k.normal;
        return Component.literal(k.name).withStyle(s -> s.withColor(PALE)).append(Component.literal(" = " + Tune.show(k.get())).withStyle(s -> s.withColor(own ? WARM : 0xFFFFFF)))
                .append(Component.literal("  " + k.what).withStyle(ChatFormatting.GRAY));
    }

    private static int get(CommandSourceStack src, String name) {
        Tune.Key k = Tune.find(name);
        if (k == null) {
            src.sendFailure(text("set.unknown", name));
            return 0;
        }
        line(src, shown(k));
        line(src, text("get.more", Tune.show(k.normal), Tune.show(k.most)).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static int settings(CommandSourceStack src, String group) {
        line(src, text("settings.title").withStyle(s -> s.withColor(ACCENT)));
        int n = 0;
        for (Tune.Key k : Tune.keys()) {
            if (!k.name.startsWith(group)) continue;
            line(src, Component.literal("  ").append(shown(k)));
            n++;
        }
        return n;
    }

    private static int preset(CommandSourceStack src, String name) {
        Tune.preset(name);
        sync(src);
        src.sendSuccess(() -> text("preset." + name), true);
        return 1;
    }

    private static int stop(CommandSourceStack src) {
        int jobs = Ruin.stopAll(), things = 0;
        for (ServerLevel l : src.getServer().getAllLevels()) {
            java.util.ArrayList<Entity> out = new java.util.ArrayList<>();
            for (Entity e : l.getAllEntities()) if (e instanceof MarvelEntity || e instanceof BlackHoleEntity || e instanceof StarfallEntity || e instanceof HoleDebrisEntity) out.add(e);
            out.forEach(Entity::discard);
            things += out.size();
        }
        int n = things;
        src.sendSuccess(() -> text("stop", n, jobs), true);
        return things + jobs;
    }

    private static int cast(CommandSourceStack src, String name, boolean sneak) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        Telekinesis.setFocus(p, Float.MAX_VALUE);
        if (name.equals("end") && !sneak) Marvels.sure(p);
        if (name.equals("black_hole") && !sneak) BlackHoles.open(p, 0.3F, true);
        else Telekinesis.handle(p, CASTS.get(name), sneak || name.equals("constellation") ? 1.0F : 0.0F);
        return 1;
    }

    private static int flashing(CommandSourceStack src, boolean less) throws CommandSyntaxException {
        AstralNetwork.sendToPlayer(src.getPlayerOrException(), new AstralNetwork.BlastPayload(Blast.FLASHING, 0, 0, 0, 0, less ? 1.0F : 0.0F, 0, 0, 0));
        return 1;
    }

    // ------------------------------------------------------------------ projecting

    private static int project(CommandSourceStack src, Collection<ServerPlayer> players, boolean force) {
        int n = 0;
        for (ServerPlayer p : players) {
            if (AstralManager.tryProject(p, force)) {
                n++;
                src.sendSuccess(() -> text("projected", p.getDisplayName()), true);
            } else if (force) {
                src.sendFailure(text("failed", p.getDisplayName()));
            }
        }
        return n;
    }

    private static int ret(CommandSourceStack src, Collection<ServerPlayer> players) {
        int n = 0;
        for (ServerPlayer p : players) {
            if (!AstralManager.isAstral(p)) {
                src.sendFailure(text("not_projecting", p.getDisplayName()));
                continue;
            }
            boolean self = src.getEntity() == p;
            AstralManager.returnToBody(p, self ? AstralManager.Reason.MANUAL : AstralManager.Reason.COMMAND);
            n++;
            if (!self) src.sendSuccess(() -> text("returned", p.getDisplayName()), true);
        }
        return n;
    }

    private static int status(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            if (AstralManager.isAstral(p)) {
                long dist = Math.round(AstralManager.distanceFromBody(p));
                line(src, text("status.on", p.getDisplayName(), dist));
            } else {
                int cd = (AstralManager.cooldownTicks(p) + 19) / 20;
                line(src, cd > 0 ? text("status.cooldown", p.getDisplayName(), cd) : text("status.off", p.getDisplayName()));
            }
        }
        return players.size();
    }

    private AstralCommands() {}
}

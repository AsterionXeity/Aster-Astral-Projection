package dev.asterion.astral;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** /astral project|return|plane|status|skill [targets] and /astral skill set &lt;level&gt; [targets]; targets and set need permission level 2. */
public final class AstralCommands {
    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("astral")
                .then(Commands.literal("project")
                        .executes(c -> project(c.getSource(), self(c.getSource()), false))
                        .then(Commands.argument("targets", EntityArgument.players()).requires(s -> s.hasPermission(2))
                                .executes(c -> project(c.getSource(), EntityArgument.getPlayers(c, "targets"), true))))
                .then(Commands.literal("return")
                        .executes(c -> ret(c.getSource(), self(c.getSource())))
                        .then(Commands.argument("targets", EntityArgument.players()).requires(s -> s.hasPermission(2))
                                .executes(c -> ret(c.getSource(), EntityArgument.getPlayers(c, "targets")))))
                .then(Commands.literal("plane")
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            if (!AstralManager.isAstral(p)) {
                                c.getSource().sendFailure(Component.translatable("commands.asterian_astral.not_projecting", p.getDisplayName()));
                                return 0;
                            }
                            AstralManager.togglePlane(p);
                            return 1;
                        }))
                .then(Commands.literal("status")
                        .executes(c -> status(c.getSource(), self(c.getSource())))
                        .then(Commands.argument("targets", EntityArgument.players()).requires(s -> s.hasPermission(2))
                                .executes(c -> status(c.getSource(), EntityArgument.getPlayers(c, "targets")))))
                .then(Commands.literal("skill")
                        .executes(c -> skill(c.getSource(), self(c.getSource())))
                        .then(Commands.literal("set").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, 200))
                                        .executes(c -> setSkill(c.getSource(), self(c.getSource()), IntegerArgumentType.getInteger(c, "level")))
                                        .then(Commands.argument("targets", EntityArgument.players())
                                                .executes(c -> setSkill(c.getSource(), EntityArgument.getPlayers(c, "targets"), IntegerArgumentType.getInteger(c, "level"))))))
                        .then(Commands.argument("targets", EntityArgument.players()).requires(s -> s.hasPermission(2))
                                .executes(c -> skill(c.getSource(), EntityArgument.getPlayers(c, "targets"))))));
    }

    private static Collection<ServerPlayer> self(CommandSourceStack src) throws CommandSyntaxException {
        return List.of(src.getPlayerOrException());
    }

    private static int project(CommandSourceStack src, Collection<ServerPlayer> players, boolean force) {
        int n = 0;
        for (ServerPlayer p : players) {
            if (AstralManager.tryProject(p, force)) {
                n++;
                src.sendSuccess(() -> Component.translatable("commands.asterian_astral.projected", p.getDisplayName()), true);
            } else if (force) {
                src.sendFailure(Component.translatable("commands.asterian_astral.failed", p.getDisplayName()));
            }
        }
        return n;
    }

    private static int ret(CommandSourceStack src, Collection<ServerPlayer> players) {
        int n = 0;
        for (ServerPlayer p : players) {
            if (!AstralManager.isAstral(p)) {
                src.sendFailure(Component.translatable("commands.asterian_astral.not_projecting", p.getDisplayName()));
                continue;
            }
            boolean self = src.getEntity() == p;
            AstralManager.returnToBody(p, self ? AstralManager.Reason.MANUAL : AstralManager.Reason.COMMAND);
            n++;
            if (!self) src.sendSuccess(() -> Component.translatable("commands.asterian_astral.returned", p.getDisplayName()), true);
        }
        return n;
    }

    private static int status(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            if (AstralManager.isAstral(p)) {
                long dist = Math.round(AstralManager.distanceFromBody(p));
                src.sendSuccess(() -> Component.translatable("commands.asterian_astral.status.on", p.getDisplayName(), dist), false);
            } else {
                int cd = (AstralManager.cooldownTicks(p) + 19) / 20;
                src.sendSuccess(() -> cd > 0
                        ? Component.translatable("commands.asterian_astral.status.cooldown", p.getDisplayName(), cd)
                        : Component.translatable("commands.asterian_astral.status.off", p.getDisplayName()), false);
            }
        }
        return players.size();
    }

    private static int skill(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            double xp = Skill.xp(p);
            int level = Skill.levelFor(xp);
            int pct = Math.round(Skill.progress(xp) * 100.0F);
            src.sendSuccess(() -> Component.translatable("commands.asterian_astral.skill", p.getDisplayName(), level, Skill.maxLevel(), pct,
                    Math.round(Skill.cap(level)), Math.round(Skill.power(level) * 100.0F)), false);
        }
        return players.size();
    }

    private static int setSkill(CommandSourceStack src, Collection<ServerPlayer> players, int level) {
        for (ServerPlayer p : players) {
            Skill.setLevel(p, level);
            int now = Skill.level(p);
            src.sendSuccess(() -> Component.translatable("commands.asterian_astral.skill.set", p.getDisplayName(), now), true);
        }
        return players.size();
    }

    private AstralCommands() {}
}

package dev.asterion.astral;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** The powers of the wheel: rift gates, gravity shift, the double, mending, possession, dreams, and the star tree's requests. */
public final class Powers {
    /** Actions, sent like telekinesis's own (all of its are below these). The value is 1 with sneak held. */
    public static final int RIFT = 32, GRAVITY = 33, DOUBLE = 34, MEND = 35, POSSESS = 36, DREAM = 37, LIGHT_STAR = 40, CLEAR_STARS = 41, LOOK = 42, QUASAR = 50, STAR = 51, END = 52;

    static final int NORMAL = 0xC9B6FF, WARN = 0xFF9FB8;

    static void handle(ServerPlayer p, int action, float value) {
        if (action == LOOK) {
            RiftLand.ask(p, Math.round(value));
            return;
        }
        if (action == LIGHT_STAR) {
            SkillTree.light(p, Math.round(value));
            return;
        }
        if (action == CLEAR_STARS) {
            SkillTree.clear(p);
            return;
        }
        if (Pocket.inside(p) || Dreams.inside(p) || p.isSleeping()) return;
        boolean sneak = value > 0.5F;
        boolean allowed = switch (action) {
            case RIFT -> AstralConfig.RIFTS.get();
            case GRAVITY -> AstralConfig.GRAVITY_SHIFT.get();
            case DOUBLE -> AstralConfig.DOUBLES.get();
            case MEND -> AstralConfig.MENDING.get();
            case POSSESS -> AstralConfig.POSSESSION.get();
            case DREAM -> AstralConfig.DREAMS.get();
            case QUASAR, STAR, END -> AstralConfig.GREAT_POWERS.get();
            default -> false;
        };
        if (!allowed) {
            say(p, "power.disabled", WARN);
            return;
        }
        switch (action) {
            case RIFT -> Rifts.cast(p, sneak);
            case GRAVITY -> GravityShift.cast(p, sneak);
            case DOUBLE -> Doubles.cast(p, sneak);
            case MEND -> Mending.toggle(p, sneak);
            case POSSESS -> AstralManager.possess(p);
            case DREAM -> Dreams.enter(p);
            case QUASAR -> Marvels.quasar(p);
            case STAR -> Marvels.star(p, sneak);
            case END -> Marvels.end(p, sneak);
            default -> { }
        }
    }

    static void say(ServerPlayer p, String key, int color, Object... args) {
        AstralManager.feedback(p, Component.translatable("message.asterian_astral." + key, args), color);
    }

    static void tick(ServerPlayer p) {
        Doubles.tick(p);
        Mending.tick(p);
        Dreams.tick(p);
        RiftLand.tick(p);
    }

    /** The player leaves the world: nothing of theirs stays behind. */
    static void forget(ServerPlayer p) {
        Rifts.close(p, true);
        GravityShift.forget(p);
        Doubles.end(p, true);
        Mending.stop(p);
        Dreams.leave(p, true);
        RiftLand.forget(p);
        Marvels.forget(p);
    }

    static void clear() {
        Rifts.clear();
        GravityShift.clear();
        Doubles.clear();
        Mending.clear();
        Dreams.clear();
        RiftLand.clear();
        Marvels.clear();
    }

    private Powers() {}
}

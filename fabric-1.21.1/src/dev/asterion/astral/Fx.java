package dev.asterion.astral;

import net.minecraft.server.level.ServerLevel;

/**
 * The mod's own effects in place of vanilla particles. The server only says what happened and where; every client in
 * range draws it with the mod's glitter and light (client/ClientFx). Code in shared classes that already runs on the
 * client calls {@link #local} instead.
 */
public final class Fx {
    public static final int PLANE = 0, PROJECT_OUT = 1, PROJECT_IN = 2, TK_SHOCKWAVE = 3, TK_SETTLE = 4, TK_HOLD = 5, TK_PULL = 6,
            TK_DEFLECT = 7, TK_FLIGHT = 8, TK_SHATTER = 9, TP_LINGER = 10, BODY_AMBIENT = 11, STAR_FALL = 12, STAR_GATHER = 13, STAR_GREAT = 14,
            HOLE_OPEN = 15, HOLE_COLLAPSE = 16, LEVEL_UP = 17, MEND = 18, RIFT_OPEN = 19, SWAP = 20, POSSESS = 21, TP_ARRIVE = 22;

    public interface Sink {
        void play(int kind, double x, double y, double z, float arg);
    }

    /** Set by the client when it starts; does nothing on a dedicated server. */
    public static volatile Sink client = (kind, x, y, z, arg) -> { };

    /** Shows an effect to every player near it. {@code arg} means something per kind (the plane, a size, a tick). */
    public static void send(ServerLevel level, int kind, double x, double y, double z, float arg) {
        AstralNetwork.sendNear(level, x, y, z, 96.0, new AstralNetwork.FxPayload(kind, x, y, z, arg));
    }

    /** Draws an effect on this client only. */
    public static void local(int kind, double x, double y, double z, float arg) {
        client.play(kind, x, y, z, arg);
    }

    private Fx() {}
}

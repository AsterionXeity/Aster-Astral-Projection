package dev.asterion.astral;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Which outer skin layers a player shows and which hand they use. Only a kind of player may reach these, hence the parent. */
abstract class Looks extends Player {
    record Own(byte parts, byte hand) {}

    /** Gives {@code to} the looks of {@code from}, and returns what they had. */
    static Own lend(ServerPlayer from, ServerPlayer to) {
        Own own = of(to);
        wear(to, of(from));
        return own;
    }

    static void wear(ServerPlayer p, Own looks) {
        p.getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, looks.parts);
        p.getEntityData().set(DATA_PLAYER_MAIN_HAND, looks.hand);
    }

    private static Own of(ServerPlayer p) {
        return new Own(p.getEntityData().get(DATA_PLAYER_MODE_CUSTOMISATION), p.getEntityData().get(DATA_PLAYER_MAIN_HAND));
    }

    private Looks(Level level, BlockPos pos) {
        super(level, pos, 0.0F, null);
    }
}

package dev.asterion.astral.fabric.neoforge.event.entity.player;

import net.minecraft.world.entity.player.Player;

public abstract class PlayerXpEvent extends PlayerEvent {
    protected PlayerXpEvent(Player player) {
        super(player);
    }

    public static final class PickupXp extends PlayerXpEvent {
        public PickupXp(Player player) {
            super(player);
        }
    }
}

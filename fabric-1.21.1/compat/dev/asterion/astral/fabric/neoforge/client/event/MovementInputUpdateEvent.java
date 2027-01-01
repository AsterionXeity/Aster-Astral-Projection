package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.client.player.Input;
import net.minecraft.world.entity.player.Player;

public final class MovementInputUpdateEvent extends Event {
    private final Player player;
    private final Input input;

    public MovementInputUpdateEvent(Player player, Input input) {
        this.player = player;
        this.input = input;
    }

    public Player getEntity() {
        return player;
    }

    public Input getInput() {
        return input;
    }
}

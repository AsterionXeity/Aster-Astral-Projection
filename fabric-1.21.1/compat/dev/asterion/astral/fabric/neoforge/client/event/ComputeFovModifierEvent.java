package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.world.entity.player.Player;

public final class ComputeFovModifierEvent extends Event {
    private final Player player;
    private float to;

    public ComputeFovModifierEvent(Player player, float is) {
        this.player = player;
        this.to = is;
    }

    public Player getPlayer() {
        return player;
    }

    public float getNewFovModifier() {
        return to;
    }

    public void setNewFovModifier(float to) {
        this.to = to;
    }
}

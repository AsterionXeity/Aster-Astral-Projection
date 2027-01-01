package dev.asterion.astral.fabric.neoforge.event.tick;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.world.entity.player.Player;

public abstract class PlayerTickEvent extends Event {
    public static final class Post extends PlayerTickEvent {
        private final Player player;

        public Post(Player player) {
            this.player = player;
        }

        public Player getEntity() {
            return player;
        }
    }
}

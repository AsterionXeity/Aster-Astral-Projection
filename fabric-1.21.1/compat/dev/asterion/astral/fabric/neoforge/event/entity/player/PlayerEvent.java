package dev.asterion.astral.fabric.neoforge.event.entity.player;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public abstract class PlayerEvent extends Event {
    private final Player player;

    protected PlayerEvent(Player player) {
        this.player = player;
    }

    public Player getEntity() {
        return player;
    }

    public static final class PlayerChangeGameModeEvent extends PlayerEvent {
        public PlayerChangeGameModeEvent(Player player) {
            super(player);
        }
    }

    public static final class PlayerChangedDimensionEvent extends PlayerEvent {
        public PlayerChangedDimensionEvent(Player player) {
            super(player);
        }
    }

    public static final class PlayerLoggedInEvent extends PlayerEvent {
        public PlayerLoggedInEvent(Player player) {
            super(player);
        }
    }

    public static final class PlayerLoggedOutEvent extends PlayerEvent {
        public PlayerLoggedOutEvent(Player player) {
            super(player);
        }
    }

    public static final class Clone extends PlayerEvent {
        private final Player was;

        public Clone(Player player, Player was) {
            super(player);
            this.was = was;
        }

        public Player getOriginal() {
            return was;
        }
    }

    public static final class StartTracking extends PlayerEvent {
        private final Entity target;

        public StartTracking(Player player, Entity target) {
            super(player);
            this.target = target;
        }

        public Entity getTarget() {
            return target;
        }
    }
}

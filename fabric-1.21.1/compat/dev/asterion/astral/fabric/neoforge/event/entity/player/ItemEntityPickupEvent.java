package dev.asterion.astral.fabric.neoforge.event.entity.player;

import dev.asterion.astral.fabric.bus.api.Event;
import dev.asterion.astral.fabric.neoforge.common.util.TriState;
import net.minecraft.world.entity.player.Player;

public abstract class ItemEntityPickupEvent extends Event {
    public static final class Pre extends ItemEntityPickupEvent {
        private final Player player;
        public TriState can = TriState.DEFAULT;

        public Pre(Player player) {
            this.player = player;
        }

        public Player getPlayer() {
            return player;
        }

        public void setCanPickup(TriState to) {
            can = to;
        }
    }
}

package dev.asterion.astral.fabric.neoforge.event.entity.player;

import dev.asterion.astral.fabric.neoforge.common.util.TriState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public abstract class PlayerInteractEvent extends PlayerEvent {
    protected PlayerInteractEvent(Player player) {
        super(player);
    }

    public static final class RightClickBlock extends PlayerInteractEvent {
        public TriState item = TriState.DEFAULT;

        public RightClickBlock(Player player) {
            super(player);
        }

        public void setUseItem(TriState to) {
            item = to;
        }
    }

    public static final class RightClickItem extends PlayerInteractEvent {
        public RightClickItem(Player player) {
            super(player);
        }
    }

    public static final class LeftClickBlock extends PlayerInteractEvent {
        public LeftClickBlock(Player player) {
            super(player);
        }
    }

    public static final class EntityInteract extends PlayerInteractEvent {
        private final Entity target;

        public EntityInteract(Player player, Entity target) {
            super(player);
            this.target = target;
        }

        public Entity getTarget() {
            return target;
        }
    }

    public static final class EntityInteractSpecific extends PlayerInteractEvent {
        private final Entity target;

        public EntityInteractSpecific(Player player, Entity target) {
            super(player);
            this.target = target;
        }

        public Entity getTarget() {
            return target;
        }
    }
}

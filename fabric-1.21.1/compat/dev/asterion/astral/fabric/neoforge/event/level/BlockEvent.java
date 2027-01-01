package dev.asterion.astral.fabric.neoforge.event.level;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public abstract class BlockEvent extends Event {
    public static final class BreakEvent extends BlockEvent {
        public final Level level;
        public final BlockPos pos;
        public final BlockState state;
        private final Player player;

        public BreakEvent(Level level, BlockPos pos, BlockState state, Player player) {
            this.level = level;
            this.pos = pos;
            this.state = state;
            this.player = player;
        }

        public Player getPlayer() {
            return player;
        }
    }

    public static final class EntityPlaceEvent extends BlockEvent {
        private final Entity entity;

        public EntityPlaceEvent(Entity entity) {
            this.entity = entity;
        }

        public Entity getEntity() {
            return entity;
        }
    }
}

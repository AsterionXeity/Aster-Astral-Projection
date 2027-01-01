package dev.asterion.astral.fabric.neoforge.event.entity.item;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

public final class ItemTossEvent extends Event {
    private final ItemEntity item;
    private final Player player;

    public ItemTossEvent(ItemEntity item, Player player) {
        this.item = item;
        this.player = player;
    }

    public ItemEntity getEntity() {
        return item;
    }

    public Player getPlayer() {
        return player;
    }
}

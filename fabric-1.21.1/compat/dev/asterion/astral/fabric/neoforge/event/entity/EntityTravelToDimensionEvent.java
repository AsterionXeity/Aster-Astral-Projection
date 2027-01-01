package dev.asterion.astral.fabric.neoforge.event.entity;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.world.entity.Entity;

public final class EntityTravelToDimensionEvent extends Event {
    private final Entity entity;

    public EntityTravelToDimensionEvent(Entity entity) {
        this.entity = entity;
    }

    public Entity getEntity() {
        return entity;
    }
}

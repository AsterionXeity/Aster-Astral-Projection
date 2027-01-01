package dev.asterion.astral.fabric.neoforge.event.entity;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.world.entity.Entity;

public final class EntityMountEvent extends Event {
    private final Entity rider;

    public EntityMountEvent(Entity rider) {
        this.rider = rider;
    }

    public boolean isMounting() {
        return true;
    }

    public Entity getEntityMounting() {
        return rider;
    }
}

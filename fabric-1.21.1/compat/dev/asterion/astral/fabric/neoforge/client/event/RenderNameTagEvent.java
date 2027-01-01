package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;
import dev.asterion.astral.fabric.neoforge.common.util.TriState;
import net.minecraft.world.entity.Entity;

public final class RenderNameTagEvent extends Event {
    private final Entity entity;
    public TriState can = TriState.DEFAULT;

    public RenderNameTagEvent(Entity entity) {
        this.entity = entity;
    }

    public Entity getEntity() {
        return entity;
    }

    public void setCanRender(TriState to) {
        can = to;
    }
}

package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.client.DeltaTracker;

public abstract class RenderFrameEvent extends Event {
    private final DeltaTracker pt;

    protected RenderFrameEvent(DeltaTracker pt) {
        this.pt = pt;
    }

    public DeltaTracker getPartialTick() {
        return pt;
    }

    public static final class Pre extends RenderFrameEvent {
        public Pre(DeltaTracker pt) {
            super(pt);
        }
    }

    public static final class Post extends RenderFrameEvent {
        public Post(DeltaTracker pt) {
            super(pt);
        }
    }
}

package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.resources.ResourceLocation;

public abstract class RenderGuiLayerEvent extends Event {
    public static final class Pre extends RenderGuiLayerEvent {
        private final ResourceLocation name;

        public Pre(ResourceLocation name) {
            this.name = name;
        }

        public ResourceLocation getName() {
            return name;
        }
    }
}

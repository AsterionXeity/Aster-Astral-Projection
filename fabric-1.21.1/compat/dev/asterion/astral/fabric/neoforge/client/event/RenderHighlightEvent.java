package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;

public abstract class RenderHighlightEvent extends Event {
    public static final class Block extends RenderHighlightEvent {}
}

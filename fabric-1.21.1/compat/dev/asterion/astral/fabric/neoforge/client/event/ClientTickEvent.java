package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;

public abstract class ClientTickEvent extends Event {
    public static final class Pre extends ClientTickEvent {}

    public static final class Post extends ClientTickEvent {}
}

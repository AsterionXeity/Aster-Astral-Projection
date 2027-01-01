package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;

public abstract class ClientPlayerNetworkEvent extends Event {
    public static final class LoggingOut extends ClientPlayerNetworkEvent {}
}

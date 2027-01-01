package dev.asterion.astral.fabric.neoforge.network.event;

import dev.asterion.astral.fabric.bus.api.Event;
import dev.asterion.astral.fabric.neoforge.network.registration.PayloadRegistrar;

public final class RegisterPayloadHandlersEvent extends Event {
    public PayloadRegistrar registrar(String version) {
        return new PayloadRegistrar();
    }
}

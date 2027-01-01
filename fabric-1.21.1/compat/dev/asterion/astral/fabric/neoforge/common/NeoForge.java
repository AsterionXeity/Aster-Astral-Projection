package dev.asterion.astral.fabric.neoforge.common;

import dev.asterion.astral.fabric.bus.api.IEventBus;

public final class NeoForge {
    public static final IEventBus EVENT_BUS = new IEventBus();

    private NeoForge() {}
}

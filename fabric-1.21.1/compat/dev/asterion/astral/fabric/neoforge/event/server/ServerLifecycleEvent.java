package dev.asterion.astral.fabric.neoforge.event.server;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.server.MinecraftServer;

public abstract class ServerLifecycleEvent extends Event {
    private final MinecraftServer server;

    protected ServerLifecycleEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() {
        return server;
    }
}

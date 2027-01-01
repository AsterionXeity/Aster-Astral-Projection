package dev.asterion.astral.fabric.neoforge.event.server;

import net.minecraft.server.MinecraftServer;

public final class ServerStoppedEvent extends ServerLifecycleEvent {
    public ServerStoppedEvent(MinecraftServer server) {
        super(server);
    }
}

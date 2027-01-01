package dev.asterion.astral.fabric.neoforge.event.server;

import net.minecraft.server.MinecraftServer;

public final class ServerAboutToStartEvent extends ServerLifecycleEvent {
    public ServerAboutToStartEvent(MinecraftServer server) {
        super(server);
    }
}

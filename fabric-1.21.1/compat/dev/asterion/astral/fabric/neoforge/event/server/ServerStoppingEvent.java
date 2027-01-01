package dev.asterion.astral.fabric.neoforge.event.server;

import net.minecraft.server.MinecraftServer;

public final class ServerStoppingEvent extends ServerLifecycleEvent {
    public ServerStoppingEvent(MinecraftServer server) {
        super(server);
    }
}

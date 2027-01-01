package dev.asterion.astral.fabric.neoforge.event.tick;

import dev.asterion.astral.fabric.neoforge.event.server.ServerLifecycleEvent;
import net.minecraft.server.MinecraftServer;

public final class ServerTickEvent {
    public static final class Post extends ServerLifecycleEvent {
        public Post(MinecraftServer server) {
            super(server);
        }
    }

    private ServerTickEvent() {}
}

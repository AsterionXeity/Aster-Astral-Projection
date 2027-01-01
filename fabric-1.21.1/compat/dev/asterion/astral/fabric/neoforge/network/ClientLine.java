package dev.asterion.astral.fabric.neoforge.network;

import dev.asterion.astral.fabric.neoforge.network.registration.PayloadRegistrar;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The client's end of the line, in a class of its own so a server never loads it. */
public final class ClientLine {
    public static <T extends CustomPacketPayload> void receive(CustomPacketPayload.Type<T> type, BiConsumer<T, PayloadRegistrar.From> then) {
        ClientPlayNetworking.registerGlobalReceiver(type, (payload, ctx) -> then.accept(payload, new PayloadRegistrar.From(ctx.player())));
    }

    static void send(CustomPacketPayload payload) {
        ClientPlayNetworking.send(payload);
    }

    private ClientLine() {}
}

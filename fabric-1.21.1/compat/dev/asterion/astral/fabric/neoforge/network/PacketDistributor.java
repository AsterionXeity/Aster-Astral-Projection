package dev.asterion.astral.fabric.neoforge.network;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class PacketDistributor {
    public static void sendToServer(CustomPacketPayload payload) {
        ClientLine.send(payload);
    }

    public static void sendToPlayer(ServerPlayer p, CustomPacketPayload payload) {
        if (p.connection != null && ServerPlayNetworking.canSend(p, payload.type())) ServerPlayNetworking.send(p, payload);
    }

    public static void sendToAllPlayers(CustomPacketPayload payload, net.minecraft.server.MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendToPlayer(p, payload);
    }

    public static void sendToPlayersTrackingEntity(Entity e, CustomPacketPayload payload) {
        for (ServerPlayer p : PlayerLookup.tracking(e)) if (p != e) sendToPlayer(p, payload);
    }

    public static void sendToPlayersTrackingEntityAndSelf(Entity e, CustomPacketPayload payload) {
        sendToPlayersTrackingEntity(e, payload);
        if (e instanceof ServerPlayer p) sendToPlayer(p, payload);
    }

    public static void sendToPlayersNear(ServerLevel level, ServerPlayer but, double x, double y, double z, double radius, CustomPacketPayload payload) {
        for (ServerPlayer p : level.players()) if (p != but && p.distanceToSqr(x, y, z) < radius * radius) sendToPlayer(p, payload);
    }

    private PacketDistributor() {}
}

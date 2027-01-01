package dev.asterion.astral;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class AstralNetwork {
    public static final int PROJECT = 0, RETURN = 1, PLANE = 2, MEDITATE_ON = 3, MEDITATE_OFF = 4, PLANE_NEXT = 5, POCKET = 6;
    private static final String VERSION = "10";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(AstralProjection.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);

    /** Client asks to project, return or shift planes. */
    public record ActionPayload(int action) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(action);
        }

        static ActionPayload read(FriendlyByteBuf buf) {
            return new ActionPayload(buf.readVarInt());
        }
    }

    /** Server relays that a player started or stopped meditating, so others can ease their model into the pose. */
    public record MeditatePayload(UUID player, boolean on) {
        void write(FriendlyByteBuf buf) {
            buf.writeUUID(player);
            buf.writeBoolean(on);
        }

        static MeditatePayload read(FriendlyByteBuf buf) {
            return new MeditatePayload(buf.readUUID(), buf.readBoolean());
        }
    }

    /** Server tells clients who is projecting, where their body is, and how long the cord is. */
    public record StatePayload(UUID player, boolean active, int bodyId, double bx, double by, double bz,
                               long start, int duration, int returnDelay, float range, boolean phase, boolean physical, boolean etheric, boolean visible, UUID host, int vessel) {
        static StatePayload inactive(UUID player) {
            return new StatePayload(player, false, -1, 0, 0, 0, 0, 0, 0, 0, false, false, false, false, null, -1);
        }

        void write(FriendlyByteBuf buf) {
            buf.writeUUID(player);
            buf.writeBoolean(active);
            if (!active) return;
            buf.writeVarInt(bodyId);
            buf.writeDouble(bx);
            buf.writeDouble(by);
            buf.writeDouble(bz);
            buf.writeLong(start);
            buf.writeVarInt(duration);
            buf.writeVarInt(returnDelay);
            buf.writeFloat(range);
            buf.writeByte((phase ? 1 : 0) | (physical ? 2 : 0) | (visible ? 4 : 0) | (etheric ? 8 : 0) | (host != null ? 16 : 0));
            if (host != null) {
                buf.writeUUID(host);
                buf.writeVarInt(vessel);
            }
        }

        static StatePayload read(FriendlyByteBuf buf) {
            UUID player = buf.readUUID();
            if (!buf.readBoolean()) return inactive(player);
            int bodyId = buf.readVarInt();
            double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
            long start = buf.readLong();
            int duration = buf.readVarInt();
            int returnDelay = buf.readVarInt();
            float range = buf.readFloat();
            int flags = buf.readByte();
            UUID host = (flags & 16) != 0 ? buf.readUUID() : null;
            int vessel = host != null ? buf.readVarInt() : -1;
            return new StatePayload(player, true, bodyId, x, y, z, start, duration, returnDelay, range, (flags & 1) != 0, (flags & 2) != 0, (flags & 8) != 0, (flags & 4) != 0, host, vessel);
        }
    }

    /** Client uses a telekinetic power (see the action numbers in {@link Telekinesis}). */
    public record TkPayload(int action, float value) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(action);
            buf.writeFloat(value);
        }

        static TkPayload read(FriendlyByteBuf buf) {
            return new TkPayload(buf.readVarInt(), buf.readFloat());
        }
    }

    /** Server tells a player their focus and the threat to their body, and everyone watching which powers they have up. */
    public record TkStatePayload(UUID player, int flags, float focus, int blocks, float threat, int cap, int level, float progress) {
        void write(FriendlyByteBuf buf) {
            buf.writeUUID(player);
            buf.writeVarInt(flags);
            buf.writeFloat(focus);
            buf.writeVarInt(blocks);
            buf.writeFloat(threat);
            buf.writeVarInt(cap);
            buf.writeVarInt(level);
            buf.writeFloat(progress);
        }

        static TkStatePayload read(FriendlyByteBuf buf) {
            return new TkStatePayload(buf.readUUID(), buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readFloat());
        }
    }

    /** Client asks to teleport (see the modes in {@link Teleport}), or for where everyone is. */
    public record TeleportPayload(int mode, double x, double y, double z, UUID target) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(mode);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeBoolean(target != null);
            if (target != null) buf.writeUUID(target);
        }

        static TeleportPayload read(FriendlyByteBuf buf) {
            int mode = buf.readVarInt();
            double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
            return new TeleportPayload(mode, x, y, z, buf.readBoolean() ? buf.readUUID() : null);
        }
    }

    /** Server tells the client whether its jump happened. */
    public record TeleportResultPayload(boolean ok) {
        void write(FriendlyByteBuf buf) {
            buf.writeBoolean(ok);
        }

        static TeleportResultPayload read(FriendlyByteBuf buf) {
            return new TeleportResultPayload(buf.readBoolean());
        }
    }

    /** The teleport cast, for everyone who can see the caster. */
    public record CastPayload(int entity, int phase, double x, double y, double z) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeByte(phase);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
        }

        static CastPayload read(FriendlyByteBuf buf) {
            return new CastPayload(buf.readVarInt(), buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readDouble());
        }
    }

    /** Server shows one of the mod's effects ({@link Fx}) to the players near it. */
    public record FxPayload(int kind, double x, double y, double z, float arg) {
        void write(FriendlyByteBuf buf) {
            buf.writeByte(kind);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeFloat(arg);
        }

        static FxPayload read(FriendlyByteBuf buf) {
            return new FxPayload(buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat());
        }
    }

    /** Client, in its pocket realm: where its eye is ({@link Pocket#CAMERA}), an item to take back, or where one now floats. */
    public record PocketPayload(int action, int id, double x, double y, double z) {
        void write(FriendlyByteBuf buf) {
            buf.writeByte(action);
            buf.writeVarInt(id);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
        }

        static PocketPayload read(FriendlyByteBuf buf) {
            return new PocketPayload(buf.readByte(), buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble());
        }
    }

    /** Server tells a player whether they are in their pocket realm, and (if so) everything it holds. */
    public record PocketSyncPayload(boolean inside, List<net.minecraft.nbt.CompoundTag> entries) {
        void write(FriendlyByteBuf buf) {
            buf.writeBoolean(inside);
            buf.writeVarInt(entries.size());
            for (net.minecraft.nbt.CompoundTag t : entries) buf.writeNbt(t);
        }

        static PocketSyncPayload read(FriendlyByteBuf buf) {
            boolean in = buf.readBoolean();
            int n = Math.min(buf.readVarInt(), Pocket.MAX_ENTRIES * 2);
            List<net.minecraft.nbt.CompoundTag> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                net.minecraft.nbt.CompoundTag t = buf.readNbt();
                if (t != null) list.add(t);
            }
            return new PocketSyncPayload(in, list);
        }
    }

    /** Someone is mending someone with a thread of light (entity ids; no target: they stopped). */
    public record MendPayload(int healer, int target) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(healer);
            buf.writeVarInt(target);
        }

        static MendPayload read(FriendlyByteBuf buf) {
            return new MendPayload(buf.readVarInt(), buf.readVarInt());
        }
    }

    /** Server tells a player which stars of the constellation tree they have lit. */
    public record StarsPayload(long lit) {
        void write(FriendlyByteBuf buf) {
            buf.writeLong(lit);
        }

        static StarsPayload read(FriendlyByteBuf buf) {
            return new StarsPayload(buf.readLong());
        }
    }

    public record Dreamer(UUID id, String name, float x, float y, float z, float yaw, float pitch) {}

    /** Everyone sharing a dream, and where in it they float; or that you are in none. */
    public record DreamPayload(boolean inside, UUID sleeper, List<Dreamer> who) {
        static DreamPayload outside() {
            return new DreamPayload(false, new UUID(0L, 0L), List.of());
        }

        void write(FriendlyByteBuf buf) {
            buf.writeBoolean(inside);
            buf.writeUUID(sleeper);
            buf.writeVarInt(who.size());
            for (Dreamer d : who) {
                buf.writeUUID(d.id());
                buf.writeUtf(d.name());
                buf.writeFloat(d.x());
                buf.writeFloat(d.y());
                buf.writeFloat(d.z());
                buf.writeFloat(d.yaw());
                buf.writeFloat(d.pitch());
            }
        }

        static DreamPayload read(FriendlyByteBuf buf) {
            boolean in = buf.readBoolean();
            UUID sleeper = buf.readUUID();
            int n = Math.min(buf.readVarInt(), 256);
            List<Dreamer> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) list.add(new Dreamer(buf.readUUID(), buf.readUtf(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));
            return new DreamPayload(in, sleeper, list);
        }
    }

    public static void sendToServer(PocketPayload payload) {
        CHANNEL.sendToServer(payload);
    }

    static void sendToPlayer(ServerPlayer p, PocketSyncPayload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), payload);
    }

    public record Soul(UUID id, String name, String dim, double x, double y, double z) {}

    /** Server answers where the other players are. */
    public record SoulsPayload(List<Soul> souls) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(souls.size());
            for (Soul s : souls) {
                buf.writeUUID(s.id());
                buf.writeUtf(s.name());
                buf.writeUtf(s.dim());
                buf.writeDouble(s.x());
                buf.writeDouble(s.y());
                buf.writeDouble(s.z());
            }
        }

        static SoulsPayload read(FriendlyByteBuf buf) {
            int n = Math.min(buf.readVarInt(), 1024);
            List<Soul> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) list.add(new Soul(buf.readUUID(), buf.readUtf(), buf.readUtf(), buf.readDouble(), buf.readDouble(), buf.readDouble()));
            return new SoulsPayload(list);
        }
    }

    public static void sendToServer(TeleportPayload payload) {
        CHANNEL.sendToServer(payload);
    }

    static void sendToPlayer(ServerPlayer p, TeleportResultPayload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), payload);
    }

    static void sendTrackingAndSelf(ServerPlayer p, CastPayload payload) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), payload);
    }

    static void sendToPlayer(ServerPlayer p, SoulsPayload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), payload);
    }

    /** The sizes of the great effects, as the server has them. */
    public record TunePayload(java.util.Map<String, Double> values) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(values.size());
            values.forEach((k, v) -> {
                buf.writeUtf(k);
                buf.writeDouble(v);
            });
        }

        static TunePayload read(FriendlyByteBuf buf) {
            int n = Math.min(buf.readVarInt(), 1024);
            java.util.Map<String, Double> m = new java.util.HashMap<>();
            for (int i = 0; i < n; i++) m.put(buf.readUtf(), buf.readDouble());
            return new TunePayload(m);
        }
    }

    /** One of the great effects ({@link Blast}): what, where, how large, how strong, and a direction or second place. */
    public record BlastPayload(int kind, double x, double y, double z, float radius, float power, float dx, float dy, float dz) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(kind);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeFloat(radius);
            buf.writeFloat(power);
            buf.writeFloat(dx);
            buf.writeFloat(dy);
            buf.writeFloat(dz);
        }

        static BlastPayload read(FriendlyByteBuf buf) {
            return new BlastPayload(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat());
        }
    }

    /** Everyone in that world sees it, however far. */
    static void blast(net.minecraft.server.level.ServerLevel level, int kind, net.minecraft.world.phys.Vec3 at, double radius, double power, net.minecraft.world.phys.Vec3 dir) {
        BlastPayload b = new BlastPayload(kind, at.x, at.y, at.z, (float) radius, (float) power, (float) dir.x, (float) dir.y, (float) dir.z);
        for (ServerPlayer p : level.players()) sendToPlayer(p, b);
    }

    static void sendToPlayer(ServerPlayer p, TunePayload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), payload);
    }

    static void sendToPlayer(ServerPlayer p, BlastPayload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), payload);
    }

    static void register() {
        CHANNEL.messageBuilder(ActionPayload.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ActionPayload::write).decoder(ActionPayload::read)
                .consumerMainThread(AstralNetwork::onAction).add();
        CHANNEL.messageBuilder(StatePayload.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(StatePayload::write).decoder(StatePayload::read)
                .consumerMainThread(AstralNetwork::onState).add();
        CHANNEL.messageBuilder(MeditatePayload.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MeditatePayload::write).decoder(MeditatePayload::read)
                .consumerMainThread(AstralNetwork::onMeditate).add();
        CHANNEL.messageBuilder(TkPayload.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TkPayload::write).decoder(TkPayload::read)
                .consumerMainThread(AstralNetwork::onTk).add();
        CHANNEL.messageBuilder(TkStatePayload.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TkStatePayload::write).decoder(TkStatePayload::read)
                .consumerMainThread(AstralNetwork::onTkState).add();
        CHANNEL.messageBuilder(TeleportPayload.class, 5, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TeleportPayload::write).decoder(TeleportPayload::read)
                .consumerMainThread((payload, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    if (p != null) Teleport.handle(p, payload);
                }).add();
        CHANNEL.messageBuilder(TeleportResultPayload.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TeleportResultPayload::write).decoder(TeleportResultPayload::read)
                .consumerMainThread((payload, ctx) -> dev.asterion.astral.client.ClientTeleport.handleResult(payload)).add();
        CHANNEL.messageBuilder(SoulsPayload.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SoulsPayload::write).decoder(SoulsPayload::read)
                .consumerMainThread((payload, ctx) -> dev.asterion.astral.client.ClientTeleport.handleSouls(payload)).add();
        CHANNEL.messageBuilder(CastPayload.class, 8, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CastPayload::write).decoder(CastPayload::read)
                .consumerMainThread((payload, ctx) -> dev.asterion.astral.client.ClientCast.handle(payload)).add();
        CHANNEL.messageBuilder(FxPayload.class, 9, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FxPayload::write).decoder(FxPayload::read)
                .consumerMainThread((payload, ctx) -> dev.asterion.astral.client.ClientFx.handle(payload)).add();
        CHANNEL.messageBuilder(PocketPayload.class, 10, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PocketPayload::write).decoder(PocketPayload::read)
                .consumerMainThread((payload, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    if (p != null) Pocket.handle(p, payload);
                }).add();
        CHANNEL.messageBuilder(PocketSyncPayload.class, 11, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PocketSyncPayload::write).decoder(PocketSyncPayload::read)
                .consumerMainThread((payload, ctx) -> dev.asterion.astral.client.ClientPocket.handleSync(payload)).add();
        CHANNEL.messageBuilder(MendPayload.class, 12, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MendPayload::write).decoder(MendPayload::read)
                .consumerMainThread((payload, ctx) -> dev.asterion.astral.client.ClientPowers.handleMend(payload)).add();
        CHANNEL.messageBuilder(StarsPayload.class, 13, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(StarsPayload::write).decoder(StarsPayload::read)
                .consumerMainThread((payload, ctx) -> dev.asterion.astral.client.ClientPowers.handleStars(payload)).add();
        CHANNEL.messageBuilder(DreamPayload.class, 14, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DreamPayload::write).decoder(DreamPayload::read)
                .consumerMainThread((payload, ctx) -> dev.asterion.astral.client.ClientPocket.handleDream(payload)).add();
        CHANNEL.messageBuilder(TunePayload.class, 15, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TunePayload::write).decoder(TunePayload::read)
                .consumerMainThread((payload, ctx) -> dev.asterion.astral.client.Spectacle.tuned(payload)).add();
        CHANNEL.messageBuilder(BlastPayload.class, 16, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BlastPayload::write).decoder(BlastPayload::read)
                .consumerMainThread((payload, ctx) -> dev.asterion.astral.client.Spectacle.blast(payload)).add();
    }

    static void sendTrackingAndSelf(ServerPlayer p, MendPayload payload) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), payload);
    }

    static void sendToPlayer(ServerPlayer p, StarsPayload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), payload);
    }

    static void sendToPlayer(ServerPlayer p, DreamPayload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), payload);
    }

    static void sendNear(net.minecraft.server.level.ServerLevel level, double x, double y, double z, double radius, FxPayload payload) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(x, y, z, radius, level.dimension())), payload);
    }

    private static void onTk(TkPayload payload, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) Telekinesis.handle(p, payload.action(), payload.value());
    }

    private static void onTkState(TkStatePayload payload, Supplier<NetworkEvent.Context> ctx) {
        dev.asterion.astral.client.ClientTelekinesis.handleState(payload);
    }

    public static void sendToServer(TkPayload payload) {
        CHANNEL.sendToServer(payload);
    }

    static void sendToPlayer(ServerPlayer p, TkStatePayload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), payload);
    }

    static void sendTracking(ServerPlayer p, TkStatePayload payload) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> p), payload);
    }

    private static void onAction(ActionPayload payload, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p == null) return;
        switch (payload.action()) {
            case PROJECT -> AstralManager.tryProject(p, false);
            case RETURN -> { if (AstralManager.isAstral(p) && AstralManager.settled(p)) AstralManager.returnToBody(p, AstralManager.Reason.MANUAL); }
            case PLANE -> AstralManager.togglePlane(p);
            case PLANE_NEXT -> AstralManager.togglePlane(p, 1);
            case POCKET -> Pocket.toggle(p);
            case MEDITATE_ON, MEDITATE_OFF -> AstralManager.meditate(p, payload.action() == MEDITATE_ON);
            default -> { }
        }
    }

    private static void onState(StatePayload payload, Supplier<NetworkEvent.Context> ctx) {
        dev.asterion.astral.client.ClientAstral.handleState(payload);
    }

    private static void onMeditate(MeditatePayload payload, Supplier<NetworkEvent.Context> ctx) {
        dev.asterion.astral.client.ClientAstral.handleMeditate(payload);
    }

    public static void sendToServer(ActionPayload payload) {
        CHANNEL.sendToServer(payload);
    }

    static void sendTrackingAndSelf(ServerPlayer p, StatePayload payload) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), payload);
    }

    static void sendTracking(ServerPlayer p, MeditatePayload payload) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> p), payload);
    }

    static void sendToPlayer(ServerPlayer p, StatePayload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), payload);
    }

    private AstralNetwork() {}
}

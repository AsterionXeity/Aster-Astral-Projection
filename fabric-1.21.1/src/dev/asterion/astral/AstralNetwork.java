package dev.asterion.astral;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import io.netty.buffer.ByteBuf;
import dev.asterion.astral.fabric.neoforge.network.PacketDistributor;
import dev.asterion.astral.fabric.neoforge.network.event.RegisterPayloadHandlersEvent;
import dev.asterion.astral.fabric.neoforge.network.registration.PayloadRegistrar;

public final class AstralNetwork {
    public static final int PROJECT = 0, RETURN = 1, PLANE = 2, MEDITATE_ON = 3, MEDITATE_OFF = 4, PLANE_NEXT = 5, POCKET = 6;

    /** Client asks to project, return or shift planes. */
    public record ActionPayload(int action) implements CustomPacketPayload {
        public static final Type<ActionPayload> TYPE = new Type<>(AstralProjection.id("action"));
        public static final StreamCodec<ByteBuf, ActionPayload> CODEC = ByteBufCodecs.VAR_INT.map(ActionPayload::new, ActionPayload::action);

        @Override
        public Type<ActionPayload> type() {
            return TYPE;
        }
    }

    /** Server relays that a player started or stopped meditating, so others can ease their model into the pose. */
    public record MeditatePayload(UUID player, boolean on) implements CustomPacketPayload {
        public static final Type<MeditatePayload> TYPE = new Type<>(AstralProjection.id("meditate"));
        public static final StreamCodec<FriendlyByteBuf, MeditatePayload> CODEC = CustomPacketPayload.codec(MeditatePayload::write, MeditatePayload::read);

        void write(FriendlyByteBuf buf) {
            buf.writeUUID(player);
            buf.writeBoolean(on);
        }

        static MeditatePayload read(FriendlyByteBuf buf) {
            return new MeditatePayload(buf.readUUID(), buf.readBoolean());
        }

        @Override
        public Type<MeditatePayload> type() {
            return TYPE;
        }
    }

    /** Server tells clients who is projecting, where their body is, and how long the cord is. */
    public record StatePayload(UUID player, boolean active, int bodyId, double bx, double by, double bz,
                               long start, int duration, int returnDelay, float range, boolean phase, boolean physical, boolean etheric, boolean visible, UUID host, int vessel) implements CustomPacketPayload {
        public static final Type<StatePayload> TYPE = new Type<>(AstralProjection.id("state"));
        public static final StreamCodec<FriendlyByteBuf, StatePayload> CODEC = CustomPacketPayload.codec(StatePayload::write, StatePayload::read);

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

        @Override
        public Type<StatePayload> type() {
            return TYPE;
        }
    }

    /** Client uses a telekinetic power (see the action numbers in {@link Telekinesis}). */
    public record TkPayload(int action, float value) implements CustomPacketPayload {
        public static final Type<TkPayload> TYPE = new Type<>(AstralProjection.id("tk"));
        public static final StreamCodec<ByteBuf, TkPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, TkPayload::action, ByteBufCodecs.FLOAT, TkPayload::value, TkPayload::new);

        @Override
        public Type<TkPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server tells a player their focus (and its cap), their astral skill level and how far into it, and the threat to
     * their body; and everyone watching which powers they have up.
     */
    public record TkStatePayload(UUID player, int flags, float focus, int blocks, float threat, int cap, int level, float progress) implements CustomPacketPayload {
        public static final Type<TkStatePayload> TYPE = new Type<>(AstralProjection.id("tk_state"));
        public static final StreamCodec<FriendlyByteBuf, TkStatePayload> CODEC = CustomPacketPayload.codec(TkStatePayload::write, TkStatePayload::read);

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

        @Override
        public Type<TkStatePayload> type() {
            return TYPE;
        }
    }

    /** Client asks to teleport (see the modes in {@link Teleport}), or for where everyone is. */
    public record TeleportPayload(int mode, double x, double y, double z, UUID target) implements CustomPacketPayload {
        public static final Type<TeleportPayload> TYPE = new Type<>(AstralProjection.id("teleport"));
        public static final StreamCodec<FriendlyByteBuf, TeleportPayload> CODEC = CustomPacketPayload.codec(TeleportPayload::write, TeleportPayload::read);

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

        @Override
        public Type<TeleportPayload> type() {
            return TYPE;
        }
    }

    /** Server tells the client whether its jump happened, so the warp can settle in the new place or fade out. */
    public record TeleportResultPayload(boolean ok) implements CustomPacketPayload {
        public static final Type<TeleportResultPayload> TYPE = new Type<>(AstralProjection.id("teleport_result"));
        public static final StreamCodec<ByteBuf, TeleportResultPayload> CODEC = ByteBufCodecs.BOOL.map(TeleportResultPayload::new, TeleportResultPayload::ok);

        @Override
        public Type<TeleportResultPayload> type() {
            return TYPE;
        }
    }

    /** The teleport cast, for everyone who can see the caster: it starts, peaks and leaves, arrives, or is cancelled. */
    public record CastPayload(int entity, int phase, double x, double y, double z) implements CustomPacketPayload {
        public static final Type<CastPayload> TYPE = new Type<>(AstralProjection.id("cast"));
        public static final StreamCodec<FriendlyByteBuf, CastPayload> CODEC = CustomPacketPayload.codec(CastPayload::write, CastPayload::read);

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

        @Override
        public Type<CastPayload> type() {
            return TYPE;
        }
    }

    /** Server shows one of the mod's effects ({@link Fx}) to the players near it. */
    public record FxPayload(int kind, double x, double y, double z, float arg) implements CustomPacketPayload {
        public static final Type<FxPayload> TYPE = new Type<>(AstralProjection.id("fx"));
        public static final StreamCodec<FriendlyByteBuf, FxPayload> CODEC = CustomPacketPayload.codec(FxPayload::write, FxPayload::read);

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

        @Override
        public Type<FxPayload> type() {
            return TYPE;
        }
    }

    /** Client, in its pocket realm: where its eye is ({@link Pocket#CAMERA}), an item to take back, or where one now floats. */
    public record PocketPayload(int action, int id, double x, double y, double z) implements CustomPacketPayload {
        public static final Type<PocketPayload> TYPE = new Type<>(AstralProjection.id("pocket"));
        public static final StreamCodec<FriendlyByteBuf, PocketPayload> CODEC = CustomPacketPayload.codec(PocketPayload::write, PocketPayload::read);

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

        @Override
        public Type<PocketPayload> type() {
            return TYPE;
        }
    }

    /** Server tells a player whether they are in their pocket realm, and (if so) everything it holds. */
    public record PocketSyncPayload(boolean inside, List<net.minecraft.nbt.CompoundTag> entries) implements CustomPacketPayload {
        public static final Type<PocketSyncPayload> TYPE = new Type<>(AstralProjection.id("pocket_sync"));
        public static final StreamCodec<FriendlyByteBuf, PocketSyncPayload> CODEC = CustomPacketPayload.codec(PocketSyncPayload::write, PocketSyncPayload::read);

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

        @Override
        public Type<PocketSyncPayload> type() {
            return TYPE;
        }
    }

    public record Soul(UUID id, String name, String dim, double x, double y, double z) {}

    /** Server answers where the other players are. */
    public record SoulsPayload(List<Soul> souls) implements CustomPacketPayload {
        public static final Type<SoulsPayload> TYPE = new Type<>(AstralProjection.id("souls"));
        public static final StreamCodec<FriendlyByteBuf, SoulsPayload> CODEC = CustomPacketPayload.codec(SoulsPayload::write, SoulsPayload::read);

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

        @Override
        public Type<SoulsPayload> type() {
            return TYPE;
        }
    }

    /** Someone is mending someone with a thread of light (entity ids; no target: they stopped). */
    public record MendPayload(int healer, int target) implements CustomPacketPayload {
        public static final Type<MendPayload> TYPE = new Type<>(AstralProjection.id("mend"));
        public static final StreamCodec<FriendlyByteBuf, MendPayload> CODEC = CustomPacketPayload.codec(MendPayload::write, MendPayload::read);

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(healer);
            buf.writeVarInt(target);
        }

        static MendPayload read(FriendlyByteBuf buf) {
            return new MendPayload(buf.readVarInt(), buf.readVarInt());
        }

        @Override
        public Type<MendPayload> type() {
            return TYPE;
        }
    }

    /** Server tells a player which stars of the constellation tree they have lit. */
    public record StarsPayload(long lit) implements CustomPacketPayload {
        public static final Type<StarsPayload> TYPE = new Type<>(AstralProjection.id("stars"));
        public static final StreamCodec<FriendlyByteBuf, StarsPayload> CODEC = CustomPacketPayload.codec(StarsPayload::write, StarsPayload::read);

        void write(FriendlyByteBuf buf) {
            buf.writeLong(lit);
        }

        static StarsPayload read(FriendlyByteBuf buf) {
            return new StarsPayload(buf.readLong());
        }

        @Override
        public Type<StarsPayload> type() {
            return TYPE;
        }
    }

    public record Dreamer(UUID id, String name, float x, float y, float z, float yaw, float pitch) {}

    /** Everyone sharing a dream, and where in it they float; or that you are in none. */
    public record DreamPayload(boolean inside, UUID sleeper, List<Dreamer> who) implements CustomPacketPayload {
        public static final Type<DreamPayload> TYPE = new Type<>(AstralProjection.id("dream"));
        public static final StreamCodec<FriendlyByteBuf, DreamPayload> CODEC = CustomPacketPayload.codec(DreamPayload::write, DreamPayload::read);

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

        @Override
        public Type<DreamPayload> type() {
            return TYPE;
        }
    }

    /** The sizes of the great effects, as the server has them. */
    public record TunePayload(java.util.Map<String, Double> values) implements CustomPacketPayload {
        public static final Type<TunePayload> TYPE = new Type<>(AstralProjection.id("tune"));
        public static final StreamCodec<FriendlyByteBuf, TunePayload> CODEC = CustomPacketPayload.codec(TunePayload::write, TunePayload::read);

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

        @Override
        public Type<TunePayload> type() {
            return TYPE;
        }
    }

    /** One of the great effects ({@link Blast}): what, where, how large, how strong, and a direction or second place. */
    public record BlastPayload(int kind, double x, double y, double z, float radius, float power, float dx, float dy, float dz) implements CustomPacketPayload {
        public static final Type<BlastPayload> TYPE = new Type<>(AstralProjection.id("blast"));
        public static final StreamCodec<FriendlyByteBuf, BlastPayload> CODEC = CustomPacketPayload.codec(BlastPayload::write, BlastPayload::read);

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

        @Override
        public Type<BlastPayload> type() {
            return TYPE;
        }
    }

    /** Everyone in that world sees it, however far. */
    static void blast(net.minecraft.server.level.ServerLevel level, int kind, net.minecraft.world.phys.Vec3 at, double radius, double power, net.minecraft.world.phys.Vec3 dir) {
        BlastPayload b = new BlastPayload(kind, at.x, at.y, at.z, (float) radius, (float) power, (float) dir.x, (float) dir.y, (float) dir.z);
        for (ServerPlayer p : level.players()) sendToPlayer(p, b);
    }

    public static void sendToServer(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    static void sendToPlayer(ServerPlayer p, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(p, payload);
    }

    static void sendTrackingAndSelf(ServerPlayer p, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, payload);
    }

    static void sendNear(ServerLevel level, double x, double y, double z, double radius, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayersNear(level, null, x, y, z, radius, payload);
    }

    static void sendTracking(ServerPlayer p, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayersTrackingEntity(p, payload);
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("10");
        r.playToServer(ActionPayload.TYPE, ActionPayload.CODEC, (payload, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer p)) return;
            switch (payload.action()) {
                case PROJECT -> AstralManager.tryProject(p, false);
                case RETURN -> { if (AstralManager.isAstral(p) && AstralManager.settled(p)) AstralManager.returnToBody(p, AstralManager.Reason.MANUAL); }
                case PLANE -> AstralManager.togglePlane(p);
                case PLANE_NEXT -> AstralManager.togglePlane(p, 1);
                case POCKET -> Pocket.toggle(p);
                case MEDITATE_ON, MEDITATE_OFF -> AstralManager.meditate(p, payload.action() == MEDITATE_ON);
                default -> { }
            }
        });
        r.playToServer(TkPayload.TYPE, TkPayload.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p) Telekinesis.handle(p, payload.action(), payload.value());
        });
        r.playToServer(PocketPayload.TYPE, PocketPayload.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p) Pocket.handle(p, payload);
        });
        r.playToClient(PocketSyncPayload.TYPE, PocketSyncPayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientPocket.handleSync(payload));
        r.playToServer(TeleportPayload.TYPE, TeleportPayload.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p) Teleport.handle(p, payload);
        });
        r.playToClient(TeleportResultPayload.TYPE, TeleportResultPayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientTeleport.handleResult(payload));
        r.playToClient(CastPayload.TYPE, CastPayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientCast.handle(payload));
        r.playToClient(FxPayload.TYPE, FxPayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientFx.handle(payload));
        r.playToClient(SoulsPayload.TYPE, SoulsPayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientTeleport.handleSouls(payload));
        r.playToClient(TkStatePayload.TYPE, TkStatePayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientTelekinesis.handleState(payload));
        r.playToClient(MendPayload.TYPE, MendPayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientPowers.handleMend(payload));
        r.playToClient(StarsPayload.TYPE, StarsPayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientPowers.handleStars(payload));
        r.playToClient(DreamPayload.TYPE, DreamPayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientPocket.handleDream(payload));
        r.playToClient(TunePayload.TYPE, TunePayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.Spectacle.tuned(payload));
        r.playToClient(BlastPayload.TYPE, BlastPayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.Spectacle.blast(payload));
        r.playToClient(StatePayload.TYPE, StatePayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientAstral.handleState(payload));
        r.playToClient(MeditatePayload.TYPE, MeditatePayload.CODEC, (payload, ctx) -> dev.asterion.astral.client.ClientAstral.handleMeditate(payload));
    }

    private AstralNetwork() {}
}

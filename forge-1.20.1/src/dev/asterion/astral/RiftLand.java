package dev.asterion.astral;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/**
 * The land around a far rift gate, for those who look through the near one from further away than the server would show it
 * them. A client asks, gate by gate, for as long as it looks; it is sent the chunks nearest the far gate first, is told of
 * changes there, and is told to forget them once it stops asking. The chunks are kept loaded, but nothing in them runs.
 */
public final class RiftLand {
    /** How long one asking lasts, in ticks; chunks sent per tick; and how close to the gate one must be. */
    private static final int LASTS = 400, PER_TICK = 4;
    private static final double NEAR = 80.0;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("asterian_astral_rift_land", Comparator.comparingLong(ChunkPos::toLong), 120);

    private static final class Looker {
        final ServerLevel level;
        final Map<Integer, Integer> gates = new HashMap<>();
        final LongOpenHashSet sent = new LongOpenHashSet();
        LongArrayList wanted = new LongArrayList();
        int next;

        Looker(ServerLevel level) {
            this.level = level;
        }
    }

    private static final Map<UUID, Looker> LOOKERS = new HashMap<>();

    /** A client looks through this gate. */
    static void ask(ServerPlayer p, int gate) {
        if (AstralConfig.RIFT_LAND.get() <= 0 || !(p.serverLevel().getEntity(gate) instanceof RiftEntity r) || farOf(r, p) == null) return;
        Looker l = LOOKERS.get(p.getUUID());
        if (l == null || l.level != p.serverLevel()) LOOKERS.put(p.getUUID(), l = new Looker(p.serverLevel()));
        if (l.gates.size() >= 4 && !l.gates.containsKey(gate)) return;
        if (l.gates.put(gate, p.server.getTickCount() + LASTS) == null) l.next = 0;
    }

    private static Vec3 farOf(RiftEntity r, ServerPlayer p) {
        return r.isRemoved() || !r.joined() || r.distanceToSqr(p) > NEAR * NEAR ? null : r.farMiddle();
    }

    static void tick(ServerPlayer p) {
        Looker l = LOOKERS.get(p.getUUID());
        if (l == null) return;
        if (l.level != p.serverLevel()) { // the client has let go of that whole world
            LOOKERS.remove(p.getUUID());
            return;
        }
        int now = p.server.getTickCount();
        if (now >= l.next) {
            l.next = now + 40;
            plan(l, p, now);
        }
        // what the server shows the player anyway is its own to send, change and take back
        for (LongIterator it = l.sent.iterator(); it.hasNext(); ) if (shown(p, it.nextLong())) it.remove();
        int left = PER_TICK;
        for (int i = 0; i < l.wanted.size() && left > 0; i++) {
            long at = l.wanted.getLong(i);
            if (l.sent.contains(at) || shown(p, at)) continue;
            LevelChunk c = l.level.getChunkSource().getChunkNow(ChunkPos.getX(at), ChunkPos.getZ(at));
            if (c == null) continue; // still being read or made
            send(p, l.level, c);
            l.sent.add(at);
            left--;
        }
        if (l.gates.isEmpty() && l.sent.isEmpty()) LOOKERS.remove(p.getUUID());
    }

    /** Which chunks are wanted now, the nearest to a far gate first; they are kept loaded, the rest is taken back. */
    private static void plan(Looker l, ServerPlayer p, int now) {
        l.gates.values().removeIf(until -> until < now);
        int r = AstralConfig.RIFT_LAND.get();
        LongOpenHashSet all = new LongOpenHashSet();
        List<long[]> order = new ArrayList<>();
        for (int id : l.gates.keySet()) {
            Vec3 far = l.level.getEntity(id) instanceof RiftEntity g ? farOf(g, p) : null;
            if (far == null) continue;
            int cx = Mth.floor(far.x) >> 4, cz = Mth.floor(far.z) >> 4;
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    int d = x * x + z * z;
                    if (d > r * r + r) continue;
                    ChunkPos at = new ChunkPos(cx + x, cz + z);
                    if (!all.add(at.toLong())) continue;
                    order.add(new long[] {d, at.toLong()});
                    if (!shown(p, at.toLong())) l.level.getChunkSource().addRegionTicket(TICKET, at, 0, at);
                }
            }
        }
        order.sort(Comparator.comparingLong(o -> o[0]));
        l.wanted = new LongArrayList(order.size());
        for (long[] o : order) l.wanted.add(o[1]);
        for (LongIterator it = l.sent.iterator(); it.hasNext(); ) {
            long at = it.nextLong();
            if (all.contains(at)) continue;
            it.remove();
            if (!shown(p, at)) p.connection.send(new ClientboundForgetLevelChunkPacket(ChunkPos.getX(at), ChunkPos.getZ(at)));
        }
    }

    /** The server sends this chunk to the player anyway. */
    private static boolean shown(ServerPlayer p, long at) {
        net.minecraft.core.SectionPos s = p.getLastSectionPos();
        return net.minecraft.server.level.ChunkMap.isChunkInRange(ChunkPos.getX(at), ChunkPos.getZ(at), s.x(), s.z(), p.server.getPlayerList().getViewDistance());
    }

    private static void send(ServerPlayer p, ServerLevel level, LevelChunk c) {
        p.connection.send(new ClientboundLevelChunkWithLightPacket(c, level.getLightEngine(), null, null));
    }

    /** Those who are told of changes in a chunk, with those who see it through a rift. */
    public static List<ServerPlayer> with(ServerLevel level, ChunkPos at, List<ServerPlayer> told) {
        if (LOOKERS.isEmpty()) return told;
        List<ServerPlayer> all = null;
        for (Map.Entry<UUID, Looker> e : LOOKERS.entrySet()) {
            if (e.getValue().level != level || !e.getValue().sent.contains(at.toLong())) continue;
            if (!(level.getPlayerByUUID(e.getKey()) instanceof ServerPlayer p) || told.contains(p)) continue;
            if (all == null) all = new ArrayList<>(told);
            all.add(p);
        }
        return all == null ? told : all;
    }

    static void forget(ServerPlayer p) {
        LOOKERS.remove(p.getUUID());
    }

    static void clear() {
        LOOKERS.clear();
    }

    private RiftLand() {}
}

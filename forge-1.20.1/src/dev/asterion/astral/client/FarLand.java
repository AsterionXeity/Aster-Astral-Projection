package dev.asterion.astral.client;

import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.Powers;
import dev.asterion.astral.RiftEntity;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ChunkEvent;

/**
 * Chunks around far rift gates. The game keeps a square of chunks around you and refuses all others; those the server sends
 * for a gate you look through are kept here instead, and handed out wherever the game asks for a chunk it does not have.
 * Only with Sodium (or Embeddium), whose renderer takes chunks wherever they lie; the plain one draws a square around you.
 */
public final class FarLand {
    /** The game's own square of chunks (see the mixin of its class). */
    public interface Shelf {
        boolean asterian_astral$reaches(int x, int z);

        void asterian_astral$put(int x, int z, LevelChunk chunk);
    }

    private record Spot(int x, int z, int r, long until) {}

    private static final Map<Long, LevelChunk> LAND = new ConcurrentHashMap<>();
    private static final Map<Integer, Spot> ASKED = new HashMap<>();
    private static final Map<Integer, Long> AGAIN = new HashMap<>();
    /** Set while there is any: chunks are asked for a great deal, from many threads. */
    private static volatile boolean any;
    private static ClientLevel level;
    private static Field shelf;
    private static Method tracker, added;
    private static boolean looked;

    // ------------------------------------------------------------------ asking

    /** The gate is in view, near enough to look through. */
    static void ask(ClientLevel in, RiftEntity g) {
        Vec3 far = g.farMiddle();
        if (far == null || g.farLand() <= 0 || !available()) return;
        world(in);
        long now = in.getGameTime();
        Long next = AGAIN.get(g.getId());
        if (next != null && now < next && next - now <= 60) return;
        AGAIN.put(g.getId(), now + 60);
        ASKED.put(g.getId(), new Spot(Mth.floor(far.x) >> 4, Mth.floor(far.z) >> 4, g.farLand(), now + 500));
        AstralNetwork.sendToServer(new AstralNetwork.TkPayload(Powers.LOOK, g.getId()));
    }

    /** Once in a while: what nothing asks for any more goes, should the server not have said so. */
    static void tidy(ClientLevel in) {
        if (in != level) world(in);
        if (level == null || ASKED.isEmpty() && !any || level.getGameTime() % 40 != 0) return;
        long now = level.getGameTime();
        ASKED.values().removeIf(s -> s.until < now || s.until > now + 1000);
        AGAIN.keySet().retainAll(ASKED.keySet());
        Minecraft mc = Minecraft.getInstance();
        if (!any || mc.getConnection() == null) return;
        List<ChunkPos> gone = new ArrayList<>();
        for (LevelChunk c : LAND.values()) if (!wanted(c.getPos().x, c.getPos().z)) gone.add(c.getPos());
        for (ChunkPos p : gone) mc.getConnection().handleForgetLevelChunk(new ClientboundForgetLevelChunkPacket(p.x, p.z));
    }

    private static void world(ClientLevel in) {
        if (in == level) return;
        level = in;
        any = false;
        LAND.clear();
        ASKED.clear();
        AGAIN.clear();
    }

    private static boolean wanted(int x, int z) {
        for (Spot s : ASKED.values()) if (Math.abs(s.x - x) <= s.r + 1 && Math.abs(s.z - z) <= s.r + 1) return true;
        return false;
    }

    // ------------------------------------------------------------------ the chunks

    /** A chunk comes in; answers with it if it was taken in here, or null to have the game deal with it. */
    public static LevelChunk receive(ClientLevel in, ClientChunkCache cache, int x, int z, FriendlyByteBuf data, CompoundTag heights,
                                     Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> blockEntities) {
        if (in != level || !any && ASKED.isEmpty()) return null;
        Shelf s = shelf(cache);
        if (s == null) return null;
        long key = ChunkPos.asLong(x, z);
        if (s.asterian_astral$reaches(x, z)) {
            // it has come within the game's own reach: it moves there, to be brought up to date like any other
            LevelChunk had = LAND.remove(key);
            any = !LAND.isEmpty();
            if (had != null) s.asterian_astral$put(x, z, had);
            return null;
        }
        if (!wanted(x, z)) return null;
        LevelChunk c = LAND.get(key);
        if (c == null) c = new LevelChunk(in, new ChunkPos(x, z));
        c.replaceWithPacketData(data, heights, blockEntities);
        LAND.put(key, c);
        any = true;
        in.onChunkLoaded(c.getPos());
        MinecraftForge.EVENT_BUS.post(new ChunkEvent.Load(c, false));
        try {
            added.invoke(tracker.invoke(null, in), x, z, 1); // 1: its blocks are here (its light is told of by the usual way)
        } catch (ReflectiveOperationException | RuntimeException ex) {
            AstralProjection.LOG.warn("Could not hand the land beyond a rift to the renderer", ex);
            tracker = null;
        }
        return c;
    }

    /** The server takes a chunk back. */
    public static void forget(ClientLevel in, int x, int z) {
        if (!any || in != level) return;
        LevelChunk c = LAND.remove(ChunkPos.asLong(x, z));
        any = !LAND.isEmpty();
        if (c == null) return;
        MinecraftForge.EVENT_BUS.post(new ChunkEvent.Unload(c));
        in.unload(c);
    }

    /** The chunk at a place the game itself has none for, or null. */
    public static LevelChunk at(ClientLevel in, int x, int z) {
        return any && in == level ? LAND.get(ChunkPos.asLong(x, z)) : null;
    }

    /** Enough stands around the far gate to be worth a look. */
    static boolean ready(ClientLevel in, Vec3 far) {
        int cx = Mth.floor(far.x) >> 4, cz = Mth.floor(far.z) >> 4;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (!in.getChunkSource().hasChunk(cx + x, cz + z)) return false;
        return true;
    }

    // ------------------------------------------------------------------ the game's insides

    private static Shelf shelf(ClientChunkCache cache) {
        try {
            if (shelf == null) {
                for (Field f : ClientChunkCache.class.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    f.setAccessible(true);
                    if (f.get(cache) instanceof Shelf) shelf = f;
                }
            }
            return shelf == null ? null : (Shelf) shelf.get(cache);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    /** The renderer can draw land that lies away from you. */
    static boolean available() {
        if (!looked) {
            looked = true;
            for (String root : new String[] {"net.caffeinemc.mods.sodium.", "me.jellysquid.mods.sodium.", "org.embeddedt.embeddium.impl."}) {
                try {
                    Method get = Class.forName(root + "client.render.chunk.map.ChunkTrackerHolder").getMethod("get", ClientLevel.class);
                    added = get.getReturnType().getMethod("onChunkStatusAdded", int.class, int.class, int.class);
                    tracker = get;
                    break;
                } catch (ReflectiveOperationException | LinkageError none) {
                    tracker = null;
                }
            }
        }
        return tracker != null;
    }

    private FarLand() {}
}

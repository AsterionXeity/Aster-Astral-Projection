package dev.asterion.astral;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Tears the land down for good, without a limit to how much. Each piece of work is a {@link Shape}; the chunks it touches
 * are gone through from the middle outward, a few milliseconds of every tick, so the game goes on meanwhile. Blocks are
 * not broken one by one: a stretch of sixteen cubed that lies wholly inside is simply replaced by an empty one, and only at
 * the edge are blocks looked at singly. Then the chunk's light is worked out anew (on the game's own light thread) and it is
 * sent once. Land nobody has loaded is loaded, or made, as the front gets there.
 */
public final class Ruin {
    /** What is to go. Distances are in blocks. */
    public interface Shape {
        double x();

        double z();

        /** How far from the middle, sideways, anything of it lies. */
        double reach();

        /** Less than 0 inside, more outside, as near as makes no difference to a true distance. */
        double depth(double x, double y, double z);

        /** How ragged its edge is, at most, in blocks. */
        double ragged();
    }

    /** A ball, {@code squash} times as high as it is wide. */
    public record Ball(double x, double y, double z, double r, double squash) implements Shape {
        @Override
        public double reach() {
            return r + ragged();
        }

        @Override
        public double depth(double px, double py, double pz) {
            double dy = (py - y) / squash;
            return Math.sqrt((px - x) * (px - x) + dy * dy + (pz - z) * (pz - z)) - r;
        }

        @Override
        public double ragged() {
            return Math.min(9.0, r * 0.14);
        }
    }

    /** Everything about a line from one place to another; wider toward its end by {@code flare} times. */
    public record Beam(double x0, double y0, double z0, double x1, double y1, double z1, double r) implements Shape {
        @Override
        public double x() {
            return (x0 + x1) * 0.5;
        }

        @Override
        public double z() {
            return (z0 + z1) * 0.5;
        }

        @Override
        public double reach() {
            return Math.sqrt((x1 - x0) * (x1 - x0) + (z1 - z0) * (z1 - z0)) * 0.5 + r + ragged();
        }

        @Override
        public double depth(double px, double py, double pz) {
            double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, l = dx * dx + dy * dy + dz * dz;
            double t = l < 1.0E-6 ? 0.0 : Mth.clamp(((px - x0) * dx + (py - y0) * dy + (pz - z0) * dz) / l, 0.0, 1.0);
            double ex = px - x0 - dx * t, ey = py - y0 - dy * t, ez = pz - z0 - dz * t;
            return Math.sqrt(ex * ex + ey * ey + ez * ez) - r;
        }

        @Override
        public double ragged() {
            return Math.min(5.0, r * 0.16);
        }
    }

    /** Everything from the sky to the floor of the world, out to {@code r}. */
    public record All(double x, double z, double r) implements Shape {
        @Override
        public double reach() {
            return r + ragged();
        }

        @Override
        public double depth(double px, double py, double pz) {
            return Math.sqrt((px - x) * (px - x) + (pz - z) * (pz - z)) - r;
        }

        @Override
        public double ragged() {
            return Math.min(9.0, r * 0.1);
        }
    }

    public static final class Job {
        final ServerLevel level;
        final Shape shape;
        final ServerPlayer by;
        /** Blocks the front moves each tick. */
        final double speed;
        final int seed;
        private double front;
        private int ring;
        private final int rings;
        private final int cx, cz;
        private final ArrayDeque<ChunkPos> ready = new ArrayDeque<>();
        private final List<ChunkPos> coming = new ArrayList<>();
        private boolean stopped;
        public long blocks;
        public int chunks;

        Job(ServerLevel level, Shape shape, ServerPlayer by, double speed) {
            this.level = level;
            this.shape = shape;
            this.by = by;
            this.speed = Math.max(0.05, speed);
            seed = level.random.nextInt(10000);
            cx = Mth.floor(shape.x()) >> 4;
            cz = Mth.floor(shape.z()) >> 4;
            rings = (int) Math.min(2_000_000, Math.ceil(shape.reach() / 16.0) + 1);
        }

        /** How far out it has come. */
        public double front() {
            return Math.min(front, shape.reach());
        }

        public boolean done() {
            return stopped || ring > rings && ready.isEmpty() && coming.isEmpty();
        }

        public void stop() {
            stopped = true;
            for (ChunkPos c : coming) level.getChunkSource().removeRegionTicket(TICKET, c, 0, c);
            coming.clear();
            ready.clear();
        }
    }

    private static final TicketType<ChunkPos> TICKET = TicketType.create("asterian_astral_ruin", Comparator.comparingLong(ChunkPos::toLong), 1200);
    private static final EnumSet<Heightmap.Types> HEIGHTS = EnumSet.of(Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
    private static final List<Job> JOBS = new ArrayList<>();
    private static int turn;
    public static long blocksEver;
    /** Milliseconds the last tick's work took. */
    public static double spent;

    private Ruin() {}

    /** Whether great effects may destroy anything at all. */
    public static boolean allowed() {
        return Tune.DESTROY.on();
    }

    /** Begins tearing down; {@code speed} is how fast the front runs outward, in blocks a tick. Null if nothing may be destroyed. */
    public static Job start(ServerLevel level, Shape shape, ServerPlayer by, double speed) {
        if (!allowed() || shape.reach() < 0.5) return null;
        Job j = new Job(level, shape, by, speed);
        JOBS.add(j);
        return j;
    }

    public static int stopAll() {
        int n = JOBS.size();
        for (Job j : JOBS) j.stop();
        JOBS.clear();
        return n;
    }

    static void clear() {
        JOBS.clear();
    }

    /** Chunks still to be torn down, waiting to be loaded, and pieces of work. */
    public static int[] state() {
        int a = 0, b = 0;
        for (Job j : JOBS) {
            a += j.ready.size();
            b += j.coming.size();
        }
        return new int[] {a, b, JOBS.size()};
    }

    static void tick(MinecraftServer server) {
        spent = 0.0;
        if (JOBS.isEmpty()) return;
        long from = System.nanoTime(), until = from + (long) (Math.max(0.5, Tune.MILLIS.get()) * 1.0E6);
        int loads = Math.max(1, Tune.LOADS.i()), out = 0;
        for (Job j : JOBS) {
            j.front += j.speed;
            out += j.coming.size();
        }
        for (Job j : JOBS) out += spread(j, loads - out);
        // a chunk of each in turn, until the time is up
        boolean any = true;
        while (any && System.nanoTime() < until) {
            any = false;
            for (int i = 0; i < JOBS.size() && System.nanoTime() < until; i++) {
                Job j = JOBS.get((i + turn) % JOBS.size());
                ChunkPos c = j.ready.poll();
                if (c == null) continue;
                any = true;
                LevelChunk chunk = j.level.getChunkSource().getChunkNow(c.x, c.z);
                if (chunk != null) carve(j, chunk);
                j.level.getChunkSource().removeRegionTicket(TICKET, c, 0, c);
            }
        }
        turn++;
        JOBS.removeIf(Job::done);
        spent = (System.nanoTime() - from) / 1.0E6;
    }

    /** Moves the front on: rings of chunks it has reached are lined up, and those not there yet are sent for. */
    private static int spread(Job j, int room) {
        int sent = 0;
        for (Iterator<ChunkPos> it = j.coming.iterator(); it.hasNext(); ) {
            ChunkPos c = it.next();
            if (j.level.getChunkSource().getChunkNow(c.x, c.z) == null) continue;
            it.remove();
            j.ready.add(c);
        }
        while (j.ring <= j.rings && (j.ring - 1) * 16.0 <= j.front && j.ready.size() < 4096 && room - sent > 0) {
            int k = j.ring++;
            // the chunks between k and k + 1 away
            long lo = (long) k * k, hi = (long) (k + 1) * (k + 1);
            for (int dx = -k - 1; dx <= k + 1; dx++) {
                long x2 = (long) dx * dx;
                if (x2 >= hi) continue;
                int z1 = (int) Math.sqrt((double) (hi - 1 - x2)), z0 = x2 >= lo ? 0 : (int) Math.ceil(Math.sqrt((double) (lo - x2)));
                for (int dz = z0; dz <= z1; dz++) {
                    sent += reach(j, j.cx + dx, j.cz + dz);
                    if (dz != 0) sent += reach(j, j.cx + dx, j.cz - dz);
                }
            }
        }
        return sent;
    }

    private static int reach(Job j, int cx, int cz) {
        double x = (cx << 4) + 8.0 - j.shape.x(), z = (cz << 4) + 8.0 - j.shape.z();
        if (Math.sqrt(x * x + z * z) > j.shape.reach() + 14.0) return 0;
        ChunkPos c = new ChunkPos(cx, cz);
        if (!j.level.getWorldBorder().isWithinBounds(c)) return 0;
        if (j.level.getChunkSource().getChunkNow(cx, cz) != null) {
            j.ready.add(c);
            return 0;
        }
        if (!Tune.UNLOADED.on()) return 0;
        j.level.getChunkSource().addRegionTicket(TICKET, c, 0, c);
        j.coming.add(c);
        return 1;
    }

    // ------------------------------------------------------------------ one chunk

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** A ragged edge: a slow wave through space, -1 to 1, the same wherever it is asked. */
    static double wave(double x, double y, double z, int seed) {
        return Math.sin(x * 0.23 + seed) * 0.34 + Math.sin(y * 0.29 + seed * 1.7 + x * 0.07) * 0.28 + Math.sin(z * 0.21 + seed * 0.6 - y * 0.09) * 0.38;
    }

    private static int hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1103515245;
        return (h ^ h >>> 16) & 0xFFFF;
    }

    /** What the heat leaves of what stood at the edge. */
    private static BlockState burnt(int x, int y, int z, double out) {
        int k = hash(x, y, z) % 100;
        // still glowing along cracks that run through the crust, violet where they meet; black glass and ash between
        double a = Math.abs(wave(x * 1.7, y * 1.7, z * 1.7, 11)), b = Math.abs(wave(z * 1.3, x * 1.3, y * 1.3, 29)), crack = 0.055 * (1.6 - Math.min(1.0, out * 0.6));
        if (a < crack && b < 0.16) return Blocks.CRYING_OBSIDIAN.defaultBlockState();
        if (a < crack || b < crack * 0.6) return Blocks.MAGMA_BLOCK.defaultBlockState();
        double deep = wave(x * 0.6, y * 0.6, z * 0.6, 53) + (k - 50) * 0.004;
        if (out < 1.1) return (deep > 0.12 ? Blocks.OBSIDIAN : deep > -0.25 ? Blocks.BLACKSTONE : Blocks.SMOOTH_BASALT).defaultBlockState();
        if (k > 78) return null;
        return (deep > 0.0 ? Blocks.BLACKSTONE : Blocks.SMOOTH_BASALT).defaultBlockState();
    }

    private static void carve(Job j, LevelChunk chunk) {
        ServerLevel level = j.level;
        ChunkPos cp = chunk.getPos();
        int x0 = cp.getMinBlockX(), z0 = cp.getMinBlockZ();
        if (j.by != null) {
            BlockPos mid = new BlockPos(x0 + 8, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 8, 8), z0 + 8);
            // land that is somebody's (spawn, a claim) is asked about once for each chunk
            if (!Telekinesis.mayDisturb(j.by, level, mid, chunk.getBlockState(mid))) return;
        }
        boolean bedrock = Tune.BEDROCK.on(), scorch = Tune.SCORCH.on();
        double rag = j.shape.ragged(), rim = scorch ? 2.2 : 0.0;
        LevelChunkSection[] all = chunk.getSections();
        // those the land was made with but nobody has looked at yet are not there until asked for; then they can be taken away
        for (BlockPos p : new ArrayList<>(chunk.getBlockEntitiesPos())) if (chunk.getBlockState(p).hasBlockEntity()) chunk.getBlockEntity(p);
        List<Integer> emptied = null;
        boolean any = false;
        long gone = 0;
        for (int i = 0; i < all.length; i++) {
            LevelChunkSection sec = all[i];
            if (sec.hasOnlyAir()) continue;
            int y0 = level.getSectionYFromSectionIndex(i) << 4;
            double d = j.shape.depth(x0 + 8, y0 + 8, z0 + 8);
            if (d - 13.9 > rag + rim) continue;
            boolean floor = !bedrock && sec.getStates().maybeHas(s -> s.is(Blocks.BEDROCK));
            if (d + 13.9 < -rag && !floor) {
                all[i] = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, AIR, PalettedContainer.Strategy.SECTION_STATES), sec.getBiomes());
                if (emptied == null) emptied = new ArrayList<>();
                emptied.add(level.getSectionYFromSectionIndex(i));
                gone += 4096;
                any = true;
                continue;
            }
            sec.acquire();
            try {
                for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    BlockState st = sec.getBlockState(x, y, z);
                    if (st.isAir() || !bedrock && st.is(Blocks.BEDROCK)) continue;
                    int bx = x0 + x, by = y0 + y, bz = z0 + z;
                    double e = j.shape.depth(bx + 0.5, by + 0.5, bz + 0.5) + wave(bx, by, bz, j.seed) * rag;
                    if (e < 0.0) {
                        sec.setBlockState(x, y, z, AIR, false);
                        gone++;
                        any = true;
                    } else if (e < rim) {
                        // plants burn away, water at the edge is held back by glass, and the rest is scorched
                        BlockState to = st.blocksMotion() ? burnt(bx, by, bz, e) : st.getFluidState().isEmpty() ? AIR : e < 1.3 ? Blocks.OBSIDIAN.defaultBlockState() : null;
                        if (to != null && to != st) {
                            sec.setBlockState(x, y, z, to, false);
                            any = true;
                        }
                    }
                }
            } finally {
                sec.release();
            }
            if (sec.hasOnlyAir()) {
                if (emptied == null) emptied = new ArrayList<>();
                emptied.add(level.getSectionYFromSectionIndex(i));
            }
        }
        if (!any) return;
        j.blocks += gone;
        j.chunks++;
        blocksEver += gone;
        for (BlockPos p : new ArrayList<>(chunk.getBlockEntitiesPos())) if (!chunk.getBlockState(p).hasBlockEntity()) chunk.removeBlockEntity(p);
        Heightmap.primeHeightmaps(chunk, HEIGHTS);
        chunk.initializeLightSources();
        chunk.setUnsaved(true);
        ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
        if (emptied != null) for (int y : emptied) light.updateSectionStatus(SectionPos.of(cp, y), true);
        // seen at once in its old light, and again when the new light is there
        MinecraftServer server = level.getServer();
        light.lightChunk(chunk, false).whenCompleteAsync((c, ex) -> send(level, chunk), server);
    }

    private static void send(ServerLevel level, LevelChunk chunk) {
        List<ServerPlayer> who = level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false);
        if (who.isEmpty()) return;
        ClientboundLevelChunkWithLightPacket packet = new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);
        for (ServerPlayer p : who) p.connection.send(packet);
    }

    /** The top of the land here as it stands (or {@code or} where it is not loaded). */
    public static double top(ServerLevel level, double x, double z, double or) {
        LevelChunk c = level.getChunkSource().getChunkNow(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
        return c == null ? or : c.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x) & 15, Mth.floor(z) & 15) + 1;
    }

    public static Vec3 floor(ServerLevel level, Vec3 at) {
        return new Vec3(at.x, level.getMinBuildHeight(), at.z);
    }
}

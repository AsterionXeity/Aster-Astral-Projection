package dev.asterion.astral.client;

import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.BlackHoleEntity;
import dev.asterion.astral.Blast;
import dev.asterion.astral.MarvelEntity;
import dev.asterion.astral.Marvels;
import dev.asterion.astral.Tune;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.DoubleSupplier;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import dev.asterion.astral.AstralSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Directs the great effects as they are seen: what hangs in the sky, the specks it lets go, the land it throws up, the
 * light and dark it casts, and what all that does to the view. The server only says what is where ({@link MarvelEntity})
 * and when something bursts ({@link Blast}).
 */
public final class Spectacle {
    static final float[] HOT = {0.66F, 0.78F, 1.0F}, WARM = {0.5F, 0.24F, 1.0F}, COLD = {0.10F, 0.04F, 0.42F}, PINK = {1.0F, 0.34F, 0.86F};

    private static final Motes.Look INFALL = Motes.look(Motes.SPARK, new float[] {0.45F, 0.22F, 1.5F}, new float[] {1.6F, 1.9F, 3.4F}).fly(0.1F, 0.0F).streak(0.022F),
            OUTFLOW = Motes.look(Motes.SPARK, new float[] {1.8F, 2.1F, 3.6F}, new float[] {0.5F, 0.2F, 1.6F}).fly(0.25F, 0.0F).streak(0.022F),
            BRAID = Motes.look(Motes.SPARK, new float[] {0.42F, 0.66F, 1.55F}, new float[] {0.34F, 0.11F, 1.05F}).fly(0.0F, 0.0F).streak(0.009F).pulled(0.0F).twinkle(0.35F),
            PEARL = Motes.look(Motes.STAR, new float[] {1.7F, 2.0F, 3.4F}, new float[] {0.9F, 0.4F, 2.4F}).fly(0.0F, 0.0F).pulled(0.0F).twinkle(0.8F),
            GRAIN = Motes.look(Motes.GLOW, new float[] {0.8F, 0.4F, 2.6F}, new float[] {2.2F, 2.4F, 4.0F}).fly(0.1F, 0.0F).twinkle(0.5F),
            RISE = Motes.look(Motes.GLOW, new float[] {0.7F, 0.35F, 2.0F}, new float[] {0.4F, 0.7F, 2.4F}).fly(0.5F, -2.0F).toss(6.0F).twinkle(0.5F),
            STREAM = Motes.look(Motes.SPARK, new float[] {0.9F, 1.2F, 2.6F}, new float[] {0.9F, 0.3F, 2.6F}).fly(0.0F, 0.0F).streak(0.03F).pulled(0.0F),
            SPARK = Motes.look(Motes.SPARK, new float[] {2.4F, 2.6F, 4.4F}, new float[] {0.8F, 0.15F, 1.8F}).fly(0.35F, 22.0F).streak(0.026F).bounce(0.38F),
            EMBER = Motes.look(Motes.GLOW, new float[] {2.4F, 1.4F, 4.4F}, new float[] {0.35F, 0.08F, 1.0F}).fly(0.9F, 3.0F).toss(9.0F).twinkle(0.6F).bounce(0.05F),
            FIRE = Motes.look(Motes.CLOUD, new float[] {1.3F, 1.0F, 2.6F}, new float[] {0.14F, 0.03F, 0.42F}).fly(1.5F, -3.0F).toss(5.0F).grow(3.2F).cover(0.25F),
            DUST = Motes.look(Motes.SMOKE, new float[] {0.050F, 0.036F, 0.10F}, new float[] {0.012F, 0.009F, 0.026F}).fly(1.1F, 0.2F).toss(6.0F).grow(4.2F).cover(0.34F),
            STARDUST = Motes.look(Motes.STAR, new float[] {2.4F, 2.4F, 3.6F}, new float[] {0.8F, 0.3F, 2.2F}).fly(0.6F, 0.6F).toss(2.0F).twinkle(1.0F);

    private Spectacle() {}

    // ------------------------------------------------------------------ what the server says

    public static void tuned(AstralNetwork.TunePayload p) {
        // in your own world the server's numbers are these very numbers
        if (!Minecraft.getInstance().hasSingleplayerServer()) Tune.take(p.values());
    }

    public static void blast(AstralNetwork.BlastPayload b) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 at = new Vec3(b.x(), b.y(), b.z()), dir = new Vec3(b.dx(), b.dy(), b.dz());
        switch (b.kind()) {
            case Blast.IGNITE -> ignite(at, dir, b.radius(), b.power());
            case Blast.BORE -> bore(mc.level, at, dir, b.radius());
            case Blast.NOVA -> nova(mc.level, at, b.radius(), at.add(dir));
            case Blast.SKY -> skyburst(at, b.radius(), dir);
            case Blast.SLAM -> slam(mc.level, at, b.radius());
            case Blast.STAR -> {
                if (b.power() < 0.0F) meteor(at.add(dir), at, b.radius());
                else hurled(at, dir, b.radius(), b.power());
            }
            case Blast.BURST -> crater(mc.level, at, b.radius(), b.power() > 0.5F);
            case Blast.EAT -> bite(mc.level, at, b.radius());
            case Blast.PARRY -> Mantle.release(at, b.radius(), b.power());
            case Blast.END -> end(mc.level, at, b.power(), dir);
            case Blast.FLASHING -> {
                AstralConfig.REDUCE_FLASHING.set(b.power() > 0.5F);
                AstralConfig.REDUCE_FLASHING.save();
                if (mc.player != null) mc.player.displayClientMessage(Component.translatable(b.power() > 0.5F ? "message.asterian_astral.flashing.less" : "message.asterian_astral.flashing.normal"), false);
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------------ the land thrown up

    /** Blocks thrown out of a round piece of land, from the middle outward as a front passes. */
    private static final class Tear {
        ClientLevel level;
        Vec3 at;
        double r, inner, speed, up, begun, seconds, depth;
        int n, done;
        float heat;
        double size = 1.0;
    }

    private static final List<Tear> TEARS = new ArrayList<>();
    private static final RandomSource RND = RandomSource.create();

    static void tear(ClientLevel level, Vec3 at, double inner, double r, double n, double speed, double up, double depth, double seconds, float heat) {
        Tear t = new Tear();
        t.level = level;
        t.at = at;
        t.inner = inner;
        t.r = r;
        t.n = (int) Math.min(Integer.MAX_VALUE / 2, n * Tune.DEBRIS_DENSITY.get());
        t.speed = speed;
        t.up = up;
        t.depth = depth;
        t.seconds = seconds;
        t.heat = heat;
        t.begun = Lumen.clock();
        if (t.n > 0) TEARS.add(t);
    }

    private static void tearOn() {
        for (int i = TEARS.size() - 1; i >= 0; i--) {
            Tear t = TEARS.get(i);
            double k = t.seconds <= 0.0 ? 1.0 : Math.min(1.0, (Lumen.clock() - t.begun) / t.seconds + 0.02);
            int to = (int) (t.n * k * k);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (; t.done < to; t.done++) {
                double q = Math.sqrt((t.done + RND.nextDouble()) / t.n), r = t.inner + (t.r - t.inner) * q, a = RND.nextDouble() * Mth.TWO_PI;
                double cx = Math.cos(a), cz = Math.sin(a);
                int x = Mth.floor(t.at.x + cx * r), z = Mth.floor(t.at.z + cz * r);
                int y = t.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1 - (int) (RND.nextDouble() * RND.nextDouble() * t.depth);
                if (y <= t.level.getMinBuildHeight()) continue;
                BlockState st = t.level.getBlockState(p.set(x, y, z));
                if (st.isAir() || st.getRenderShape() != RenderShape.MODEL) continue;
                double near = 1.0 - 0.55 * q, j = 0.45 + RND.nextDouble() * 0.75, s = 0.35 + RND.nextDouble() * 0.7;
                Rubble.toss(t.level, st, p, cx * t.speed * j * (0.5 + q) + RND.nextGaussian() * 3.0, t.up * near * (0.4 + RND.nextDouble() * 0.9), cz * t.speed * j * (0.5 + q) + RND.nextGaussian() * 3.0,
                        6.0 + RND.nextDouble() * 9.0, s * t.size, t.heat * (float) (near * RND.nextDouble()), 0.0);
            }
            if (k >= 1.0) TEARS.remove(i);
        }
    }

    // ------------------------------------------------------------------ bursts

    private static final class Nova {
        Vec3 at;
        double begun, life, r;
        float power, flat, seed;
        float[] hot = HOT, warm = WARM, cold = COLD;
    }

    private static final List<Nova> NOVAS = new ArrayList<>();

    /** How wide a hole's blackness is for its size. What gets in there is gone, and does not come out again. */
    static final double SHADOW = 3.8;

    static void fireball(Vec3 at, double r, double life, float power) {
        Nova n = new Nova();
        n.at = at;
        n.begun = Lumen.clock();
        n.life = life;
        n.r = r;
        n.power = power;
        n.seed = RND.nextFloat() * 40.0F;
        if (NOVAS.size() > 12) NOVAS.remove(0);
        NOVAS.add(n);
    }

    private static void novas() {
        for (int i = NOVAS.size() - 1; i >= 0; i--) {
            Nova n = NOVAS.get(i);
            float a = (float) ((Lumen.clock() - n.begun) / n.life);
            if (a >= 1.0F) {
                NOVAS.remove(i);
                continue;
            }
            double grown = n.r * (1.0 - Math.pow(1.0 - a, 5.0)) * (0.9 + 0.35 * a);
            Vec3 at = n.at.add(0, n.r * 0.35 * a * a, 0);
            // one who stands in it sees it blow past, not a white wall
            double in = 1.0 - at.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) / Math.max(1.0, grown * 1.05);
            float shown = n.power * (1.0F - 0.86F * smooth(in * 3.0) * smooth((a - 0.02) / 0.10));
            Lumen.body("nova", at, p -> p.f("R", (float) Math.max(0.1, grown)).f("Age", a).f("Power", shown).f("Flat1", n.flat).f("Seed", n.seed)
                    .f("Hot", n.hot[0], n.hot[1], n.hot[2]).f("Warm", n.warm[0], n.warm[1], n.warm[2]).f("Cold", n.cold[0], n.cold[1], n.cold[2]));
            float light = (float) Math.exp(-a * 5.0) * n.power;
            Lumen.sun(at, light * 1.2F, HOT);
            if (a < 0.25F) {
                float k = ScreenFx.within(at.x, at.y, at.z, n.r * 1.5, n.r * 7.0 + 60.0);
                Lumen.expose(1.0F - 0.45F * k * (1.0F - a * 4.0F));
            }
        }
    }

    /** The greatest burst there is, short of the end: {@code r} is how much land it takes. */
    private static void nova(ClientLevel level, Vec3 at, double r, Vec3 from) {
        float near = ScreenFx.within(at.x, at.y, at.z, r * 1.6, r * 9.0 + 120.0);
        double big = r / 56.0;
        fireball(at, r * 1.25, 3.4 + r / 26.0, 1.0F);
        if (from.distanceTo(at) > 4.0) fireball(from, r * 0.55, 1.6, 1.0F);
        // what still went round it is flung out from where it hung
        Lumen.front(from, 46.0 + r * 0.7, r * 3.0, 6.0 + r * 0.14, 1.0, 0.3);
        Lumen.flood(Lumen.WHITE, 0.98F * near);
        Lumen.kick(30.0F * near);
        Lumen.front(at, 70.0 + r * 0.8, r * 6.0, 5.0 + r * 0.16, 1.8, 0.8);
        Lumen.front(at, 38.0 + r * 0.45, r * 4.0, 4.0 + r * 0.12, 0.9, 0.3);
        ScreenFx.shake(1.4F * near);
        ScreenFx.chroma(near);
        ScreenFx.shock(at.x, at.y, at.z, near, 26);
        ScreenFx.flare(at.x, at.y + r * 0.3, at.z, (float) (r * 4.0), HOT, 4.0F, 50);
        ScreenFx.wave(at.x, at.y, at.z, (float) (r * 5.0), 60, HOT, 1.6F);
        aftershock = Math.max(aftershock, 5.0F * near);
        double n = Math.min(3.0, 0.35 + big * big * 0.65);
        Motes.emit(SPARK, 60_000 * n).at(at).ball(r * 0.25).speed(r * 0.3, r * 2.4).life(1.2, 4.5).size(0.10, 0.42 + big * 0.2).drift(0, r * 0.35, 0).go();
        Motes.emit(STARDUST, 60_000 * n).at(at).shell(r * 0.3).speed(r * 0.2, r * 1.3).life(2.0, 5.5).size(0.12, 0.5).go();
        Motes.emit(FIRE, 5_000 * Math.min(1.0, n)).at(at).ball(r * 0.5).speed(r * 0.1, r * 0.75).life(1.2, 3.6).size(r * 0.03, r * 0.12).go();
        Motes.emit(DUST, 7_000 * Math.min(1.0, n)).at(at).land(r * 1.15, 0.5).speed(r * 0.15, r * 1.1).life(2.0, 6.0).size(r * 0.04, r * 0.16).drift(0, 1.0, 0).over(0.5, 0.12).go();
        Motes.emit(EMBER, 80_000 * n).at(at.add(0, r * 0.4, 0)).ball(r * 1.3).speed(0, r * 0.25).life(3.0, 8.0).size(0.05, 0.22).drift(0, 5.0, 0).over(2.5, 0.4).go();
        // (smoke and fire grow with the burst, so there are never more of them: that many wide ones through each other would stop the card)
        // the middle went into the hole: only the land round about is thrown up
        tear(level, at, r * 0.5, r * 1.05, 12_000 * Math.min(6.0, big * big), 26.0 + r * 0.42, 24.0 + r * 0.55, 7.0, 0.35, 0.9F);
    }

    /** A quasar bursting where it hangs: the fire stays up there, and a wall of pressed air and light drives down at the land. */
    private static void skyburst(Vec3 at, double r, Vec3 down) {
        float near = ScreenFx.within(at.x, at.y, at.z, r * 2.6, r * 10.0 + 160.0);
        double far = Math.max(1.0, down.length()), go = far / (Marvels.Q_SLAM / 20.0), n = Math.min(3.0, 0.35 + r * r / 3136.0 * 0.65);
        Vec3 dir = down.scale(1.0 / far);
        fireball(at, r * 1.15, 3.4 + r / 26.0, 1.0F);
        Lumen.flood(Lumen.WHITE, 0.9F * near);
        Lumen.kick(26.0F * near);
        // it reaches the land just as the land breaks
        Lumen.front(at, go, r * 6.0 + far, 5.0 + r * 0.14, 1.8, 0.9);
        Lumen.front(at, go * 0.5, r * 3.0 + far, 4.0 + r * 0.1, 0.8, 0.3);
        ScreenFx.shake(1.1F * near);
        ScreenFx.chroma(near);
        ScreenFx.shock(at.x, at.y, at.z, near, 26);
        ScreenFx.flare(at.x, at.y, at.z, (float) (r * 5.0), HOT, 4.0F, 50);
        Motes.emit(SPARK, 70_000 * n).at(at).ball(r * 0.2).speed(r * 0.3, r * 2.6).life(1.2, 4.5).size(0.06, 0.26 + r * 0.003).go();
        Motes.emit(STARDUST, 70_000 * n).at(at).shell(r * 0.3).speed(r * 0.2, r * 1.4).life(2.0, 5.5).size(0.10, 0.42).go();
        Motes.emit(FIRE, 3_500 * Math.min(1.0, n)).at(at).ball(r * 0.45).speed(r * 0.1, r * 0.7).life(1.2, 3.4).size(r * 0.03, r * 0.11).go();
        // the shockwave on its way down
        Motes.emit(STREAM, 90_000 * n).at(at).cone(r * 0.45, 0.42, dir.x, dir.y, dir.z).speed(go * 0.75, go * 1.12).life(0.35, 0.75).size(0.05, 0.22).go();
        Motes.emit(FIRE, 900 * Math.min(1.0, n)).at(at).cone(r * 0.35, 0.30, dir.x, dir.y, dir.z).speed(go * 0.8, go * 1.3).life(0.4, 0.8).size(r * 0.04, r * 0.10).go();
        aftershock = Math.max(aftershock, 2.0F * near);
    }

    /** That shockwave striking: the land goes up and out from under it. */
    private static void slam(ClientLevel level, Vec3 at, double r) {
        float near = ScreenFx.within(at.x, at.y, at.z, r * 1.6, r * 9.0 + 120.0);
        double big = r / 56.0, n = Math.min(3.0, 0.35 + big * big * 0.65);
        fireball(at, r * 0.62, 1.5 + r / 60.0, 0.8F);
        Lumen.flood(HOT, 0.45F * near);
        Lumen.kick(30.0F * near);
        Lumen.front(at, 70.0 + r * 0.8, r * 6.0, 5.0 + r * 0.16, 1.8, 0.8);
        Lumen.front(at, 38.0 + r * 0.45, r * 4.0, 4.0 + r * 0.12, 0.9, 0.3);
        ScreenFx.shake(1.4F * near);
        ScreenFx.chroma(0.8F * near);
        ScreenFx.wave(at.x, at.y, at.z, (float) (r * 5.0), 60, HOT, 1.6F);
        aftershock = Math.max(aftershock, 5.0F * near);
        Motes.emit(SPARK, 40_000 * n).at(at).land(r * 0.8, 0.8).speed(r * 0.4, r * 2.2).life(1.0, 3.6).size(0.06, 0.26).drift(0, r * 0.5, 0).go();
        Motes.emit(FIRE, 2_600 * Math.min(1.0, n)).at(at).land(r * 0.8, 0.7).speed(r * 0.3, r * 1.3).life(1.0, 2.8).size(r * 0.03, r * 0.10).drift(0, r * 0.1, 0).go();
        Motes.emit(DUST, 7_000 * Math.min(1.0, n)).at(at).land(r * 1.15, 0.5).speed(r * 0.3, r * 1.4).life(2.0, 6.0).size(r * 0.04, r * 0.16).drift(0, 1.0, 0).over(0.4, 0.05).go();
        Motes.emit(EMBER, 80_000 * n).at(at.add(0, r * 0.4, 0)).ball(r * 1.3).speed(0, r * 0.25).life(3.0, 8.0).size(0.05, 0.22).drift(0, 5.0, 0).over(2.5, 0.3).go();
        tear(level, at, 0.0, r * 1.05, 16_000 * Math.min(6.0, big * big), 26.0 + r * 0.42, 24.0 + r * 0.55, 7.0, 0.35, 0.9F);
    }

    private static float aftershock;

    private static void ignite(Vec3 at, Vec3 aim, double r, double size) {
        float near = ScreenFx.within(at.x, at.y, at.z, 110.0 * size, 420.0 * size);
        Lumen.flood(HOT, 0.75F * near);
        Lumen.kick(17.0F * near);
        Lumen.front(at, 120.0 * Math.sqrt(size), 330.0 * size, 5.0 * size, 1.1, 0.8);
        ScreenFx.shake(1.1F * near);
        ScreenFx.chroma(0.8F * near);
        ScreenFx.shock(at.x, at.y, at.z, 0.8F * near, 22);
        Motes.emit(SPARK, 60_000).at(at).ring(8.0 * size, 0.4, aim.x, aim.y, aim.z).speed(30.0 * size, 130.0 * size).life(0.6, 2.0).size(0.12, 0.5).go();
    }

    private static void bore(ClientLevel level, Vec3 at, Vec3 dir, double r) {
        float near = ScreenFx.within(at.x, at.y, at.z, r * 2.0, r * 14.0 + 60.0);
        ScreenFx.shake(0.55F * near);
        tear(level, at, 0.0, r * 1.15, 700.0 * Math.min(40.0, r * r / 196.0), 14.0 + r * 0.6, 30.0 + r * 0.7, 10.0, 0.0, 1.0F);
        Motes.emit(FIRE, 170).at(at).ball(r * 0.8).speed(4.0, r * 2.0).life(0.8, 2.2).size(r * 0.10, r * 0.4).drift(0, r * 0.9, 0).go();
        Motes.emit(DUST, 900).at(at).land(r * 1.6, 0.4).speed(r * 0.6, r * 2.2).life(2.5, 6.5).size(r * 0.12, r * 0.38).drift(0, 3.0, 0).go();
        Lumen.front(at, 55.0, r * 5.0, 2.5, 0.35, 0.25);
    }

    // ------------------------------------------------------------------ each tick, each frame

    static void tick(Minecraft mc) {
        if (mc.level == null) return;
        rips = 0;
        // outside the drawing of the world the sky still shows its true hour
        Rubble.day = 0.35F + 0.65F * mc.level.getSkyDarken(1.0F);
        aftershock = Math.max(0.0F, aftershock - 0.05F);
        if (aftershock > 0.0F) ScreenFx.shake(Math.min(0.55F, aftershock * 0.14F));
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof MarvelEntity m) switch (m.kind()) {
            case MarvelEntity.QUASAR -> quasarTick(m);
            case MarvelEntity.STAR -> starTick(m);
            case MarvelEntity.END -> endTick(m);
            default -> { }
        }
    }

    /** Called by {@link Lumen} as it begins a frame. */
    static void frame(Minecraft mc, float pt) {
        float dt = Lumen.gone();
        tearOn();
        novas();
        meteors(dt);
        ClientHoles.frame(pt, dt);
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof MarvelEntity m) switch (m.kind()) {
            case MarvelEntity.QUASAR -> quasar(mc, m, pt, dt);
            case MarvelEntity.STAR -> star(mc, m, pt, dt);
            case MarvelEntity.END -> ending(mc, m, pt, dt);
            default -> { }
        }
        Mantle.frame(mc, pt, dt);
    }

    static void reset() {
        TEARS.clear();
        NOVAS.clear();
        METEORS.clear();
        Mantle.reset();
        aftershock = 0.0F;
    }

    private static float smooth(double x) {
        float k = (float) Mth.clamp(x, 0.0, 1.0);
        return k * k * (3.0F - 2.0F * k);
    }

    // ------------------------------------------------------------------ the quasar

    /** The draught into a hole: louder the harder it pulls, and higher as it falls in on itself. */
    private static final class Draught extends AbstractTickableSoundInstance {
        private final Entity of;
        private final DoubleSupplier pulls;

        Draught(Entity of, DoubleSupplier pulls) {
            super(AstralSounds.HOLE_PULL, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.of = of;
            this.pulls = pulls;
            looping = true;
            delay = 0;
            volume = 0.0F;
            pitch = 0.8F;
            tick();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (of.level() != Minecraft.getInstance().level || of.isRemoved() && volume < 0.02F) {
                stop();
                return;
            }
            float to = of.isRemoved() ? 0.0F : (float) pulls.getAsDouble();
            volume += (Math.min(1.0F, to * (float) Math.min(1.0, Tune.VOLUME.get())) - volume) * (of.isRemoved() ? 0.4F : 0.12F);
            pitch += (0.72F + 0.42F * Math.min(1.5F, to) - pitch) * 0.08F;
            x = of.getX();
            y = of.getY();
            z = of.getZ();
        }
    }

    private static final Map<Entity, Draught> DRAUGHTS = new WeakHashMap<>();

    /** One gathering between the hands: a whoosh that climbs in pitch and loudness with the charge, stays at the top once it is full, and falls away as it is let go. */
    private static final class Riser extends AbstractTickableSoundInstance {
        private final BlackHoleEntity of;

        Riser(BlackHoleEntity of) {
            super(AstralSounds.HOLE_CHARGE, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.of = of;
            looping = true;
            delay = 0;
            volume = 0.0F;
            pitch = 0.6F;
            tick();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            boolean held = !of.isRemoved() && of.phase() == BlackHoleEntity.HELD;
            if (of.level() != Minecraft.getInstance().level || !held && volume < 0.02F) {
                stop();
                return;
            }
            float c = of.chargeNow;
            volume += ((held ? (0.28F + 0.62F * c) * (float) Math.min(1.0, Tune.VOLUME.get()) : 0.0F) - volume) * (held ? 0.15F : 0.3F);
            if (held) pitch += (0.6F + 1.25F * c - pitch) * 0.2F;
            x = of.getX();
            y = of.getY();
            z = of.getZ();
        }
    }

    private static final Map<Entity, Riser> RISERS = new WeakHashMap<>();

    private static void rising(BlackHoleEntity h) {
        Riser r = RISERS.get(h);
        if (r != null && !r.isStopped() && (h.tickCount % 20 != 0 || Minecraft.getInstance().getSoundManager().isActive(r))) return;
        r = new Riser(h);
        RISERS.put(h, r);
        Minecraft.getInstance().getSoundManager().play(r);
    }

    /** Keeps the draught of this hole sounding; {@code pulls} 0..1.5. */
    static void draught(Entity of, DoubleSupplier pulls) {
        Draught d = DRAUGHTS.get(of);
        // (sounds are dropped when the game reloads them, or when too many play at once)
        if (d != null && !d.isStopped() && (of.tickCount % 20 != 0 || Minecraft.getInstance().getSoundManager().isActive(d))) return;
        d = new Draught(of, pulls);
        DRAUGHTS.put(of, d);
        Minecraft.getInstance().getSoundManager().play(d);
    }

    private static int rips;

    /** Land torn loose round {@code at} within {@code r} and going up into a hole at {@code into}: heard piece by piece, {@code often} a second. */
    static void ripping(ClientLevel level, Vec3 at, double r, Vec3 into, double often, double loud) {
        double v = loud * Tune.VOLUME.get();
        // never so many at once that other sounds are pushed out
        for (double k = Math.min(14.0, often) / 20.0; k > 0.0 && rips < 3; k--) {
            if (RND.nextDouble() < k) {
                rips++;
                double a = RND.nextDouble() * Mth.TWO_PI, d = r * Math.sqrt(RND.nextDouble()), x = at.x + Math.cos(a) * d, z = at.z + Math.sin(a) * d;
                level.playLocalSound(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)), z, AstralSounds.BLOCK_RIP, SoundSource.PLAYERS, (float) (v * (0.55 + 0.45 * RND.nextDouble())), 0.72F + RND.nextFloat() * 0.5F, false);
            }
            if (RND.nextDouble() < k * 0.6) level.playLocalSound(into.x, into.y, into.z, AstralSounds.BLOCK_SWALLOW, SoundSource.PLAYERS, (float) (v * (0.35 + 0.4 * RND.nextDouble())), 0.7F + RND.nextFloat() * 0.6F, false);
        }
    }

    private static void quasarTick(MarvelEntity m) {
        if (m.phase() == 3) return;
        draught(m, () -> m.phase() == 3 ? 0.0 : m.phase() == 0 ? smooth((m.inPhase() - 10.0) / 40.0) * 0.8 : m.phase() == 1 ? 0.62 : 0.8 + 0.7 * smooth(m.inPhase() / (double) Marvels.Q_COLLAPSE));
        if (m.phase() > 0 || m.inPhase() > 20)
            ripping((ClientLevel) m.level(), m.position().add(m.aimNow), 46.0 * m.sizeNow, m.position(), m.phase() == 2 ? 13.0 : m.phase() == 0 ? 8.0 : 5.0, 1.0);
        double s = m.sizeNow;
        Vec3 at = m.position(), hit = at.add(m.aimNow);
        float near = ScreenFx.within(at.x, at.y, at.z, 170.0 * s, 700.0 * s), k = m.phase() == 0 ? smooth(m.inPhase() / (double) Marvels.Q_GATHER) : 1.0F;
        ScreenFx.night(near * smooth(m.inPhase() / 20.0 + (m.phase() > 0 ? 1.0 : 0.0)), near * 0.55F * k);
        ScreenFx.lamp(m, at.x, at.y, at.z, (float) (120.0 * s), HOT, (0.3F + 2.2F * k) * (m.phase() == 2 ? 1.6F : 1.0F), 0.25F);
        float on = ScreenFx.within(hit.x, hit.y, hit.z, m.chargeNow * 2.5, m.chargeNow * 14.0 + 80.0);
        if (m.phase() == 0) ScreenFx.shake(0.32F * k * near);
        else if (m.phase() == 1) {
            ScreenFx.shake(0.34F * near + 0.32F * on);
            ScreenFx.lamp(HOT, hit.x, hit.y + 6.0, hit.z, m.chargeNow * 6.0F, WARM, 2.4F, 0.8F);
        } else ScreenFx.shake(0.25F + 0.45F * smooth(m.inPhase() / (double) Marvels.Q_COLLAPSE) * near);
    }

    private static void quasar(Minecraft mc, MarvelEntity m, float pt, float dt) {
        if (m.phase() == 3) return; // gone; only its shockwave is still on the way
        double s = Mth.lerp(pt, m.sizeO, m.sizeNow);
        float t = m.inPhase() + pt, width = Mth.lerp(pt, m.chargeO, m.chargeNow);
        Vec3 at = m.getPosition(pt), aim = m.aimO.lerp(m.aimNow, pt), dir = aim.normalize(), axis = dir.scale(-1.0), hit = at.add(aim);
        float near = ScreenFx.within(at.x, at.y, at.z, 170.0 * s, 700.0 * s);
        int phase = m.phase();
        float grow, disc, outer = 13.0F, jet = 0.0F, len = 0.0F, shine = 1.0F;
        if (phase == 0) {
            float k = t / Marvels.Q_GATHER;
            grow = 0.03F + 0.97F * smooth((k - 0.12) / 0.85);
            disc = 1.05F * k * k;
            outer = 4.0F + 9.0F * smooth(k);
            shine = 3.5F - 2.5F * smooth(k);
            Lumen.hold(-11.0F * smooth(k) * near);
        } else if (phase == 1) {
            grow = 1.0F;
            float lit = (float) Math.exp(-t * 0.12);
            disc = 1.05F + 1.4F * lit;
            jet = 0.75F + 1.8F * lit + 0.12F * Mth.sin(t * 1.9F) + 0.08F * Mth.sin(t * 3.7F);
            len = smooth(t / 5.0);
            Lumen.hold(5.0F * near);
            Lumen.expose(1.0F - 0.26F * near);
        } else {
            float k = Mth.clamp(t / Marvels.Q_COLLAPSE, 0.0F, 1.0F);
            grow = 1.0F - 0.75F * k * k;
            disc = 1.05F + 5.0F * k * k;
            outer = 13.0F - 9.6F * smooth(k);
            jet = Math.max(0.0F, 1.0F - k * 3.0F);
            len = 1.0F;
            shine = 1.0F + 9.0F * k * k;
            Lumen.hold(-20.0F * smooth(k) * near);
            Lumen.expose(1.0F - 0.72F * smooth(k) * near);
        }
        float r = (float) (Marvels.Q_HORIZON * s * grow), reach = (float) (aim.length() / Math.max(r, 0.01F));
        float half = width / Math.max(r, 0.01F), down = (reach + 90.0F / Math.max(r, 0.01F)) * len, bright = disc, light = jet, wide = outer, ring = shine;
        double spin = Lumen.clock() * (phase == 2 ? 2.6 : 1.0);
        hole(at, axis, r, bright, wide, light, half, 34.0F * Math.min(1.0F, down / 20.0F), down, ring, spin);
        Lumen.sun(at, (phase == 0 ? 0.25F : phase == 1 ? 0.34F : 0.9F) * near * smooth(grow * 2.0F), HOT);
        Lumen.tint(WARM, 0.5F * near);
        Lumen.split((phase == 1 ? 0.2F : 0.35F * grow) * near);
        double big = Marvels.Q_HORIZON * s;
        Motes.well(at, big * 26.0, (phase == 2 ? 190.0 : 46.0) * s, 26.0 * s, r * SHADOW, axis);
        // what falls in, from all round
        double rate = phase == 0 ? 1.0 : phase == 1 ? 0.7 : 1.8;
        // most of it winds in along the disc, some comes from all round, and between them drifts a haze of glittering grains
        Motes.emit(INFALL, 9_000 * rate * dt).at(at).ring(big * 17.0, 0.45, axis.x, axis.y, axis.z).speed(-14.0 * s, -30.0 * s).whirl(0.0, 34.0 * s).life(1.0, 2.6).size(0.05 * s, 0.20 * s).go();
        Motes.emit(INFALL, 2_600 * rate * dt).at(at).shell(big * (phase == 2 ? 22.0 : 17.0)).speed(-14.0 * s, -34.0 * s).whirl(0.0, 12.0 * s).life(1.0, 2.6).size(0.05 * s, 0.18 * s).go();
        Motes.emit(GRAIN, 90_000 * rate * dt).at(at).ring(big * 16.0, 0.85, axis.x, axis.y, axis.z).speed(-4.0 * s, -16.0 * s).whirl(0.0, 30.0 * s).life(1.6, 3.6).size(0.03 * s, 0.13 * s).go();
        Motes.emit(STARDUST, 5_000 * dt).at(at).ring(big * 14.0, 0.6, axis.x, axis.y, axis.z).speed(0, 0).whirl(-6.0 * s, 24.0 * s).life(1.5, 3.5).size(0.15 * s, 0.5 * s).go();
        // and up from the land under it
        Motes.emit(RISE, (phase == 2 ? 26_000 : 11_000) * dt).at(hit).land(46.0 * s, 1.0).speed(-2.0, 2.0).life(1.6, 4.0).size(0.05, 0.22).drift(0, phase == 2 ? 26.0 : 10.0, 0).go();
        if (phase > 0 || t > 20.0F) {
            loose += dt * (phase == 2 ? 520.0 : phase == 1 ? 110.0 : 170.0) * Tune.DEBRIS_DENSITY.get();
            lift(mc.level, hit, (phase == 1 ? 60.0 : 46.0) * s, phase == 2 ? 44.0 : 24.0);
        }
        // the jets: fine strands of light wound about each, streaming out both ways, with stars strung along them
        if (light > 0.02F && len > 0.05F) {
            double much = Math.min(1.6, light) * dt, root = r * 1.25, below = Math.max(1.0, (reach * r - root) * len), above = 30.0 * r * Math.min(1.0F, down / 20.0F);
            Vec3 lo = at.add(dir.scale(root)), hi = at.add(axis.scale(root));
            jetSpecks(lo, dir, width * 0.92, below, much, s);
            jetSpecks(hi, axis, Math.min(width * 0.92, r * 0.9), above, much * 0.8, s);
        }
        if (phase == 1 && len > 0.9F) {
            Motes.emit(SPARK, 26_000 * dt).at(hit).cone(width * 0.7, 0.9, 0, 1, 0).speed(18.0, 70.0 + width * 2.5).life(0.8, 2.8).size(0.08, 0.32).go();
            Motes.emit(FIRE, 110 * dt).at(hit).ball(width * 0.9).speed(3.0, 16.0).life(0.8, 2.0).size(width * 0.12, width * 0.4).drift(0, width * 1.4, 0).go();
            Motes.emit(DUST, 420 * dt).at(hit).land(width * 1.7, 0.4).speed(width * 0.5, width * 1.8).life(2.0, 6.0).size(width * 0.12, width * 0.36).drift(0, 3.0, 0).go();
            Motes.emit(EMBER, 9_000 * dt).at(hit).ball(width * 2.0).speed(2.0, 14.0).life(2.5, 7.0).size(0.05, 0.2).drift(0, 16.0, 0).go();
            float on = ScreenFx.within(hit.x, hit.y, hit.z, width * 2.0, width * 9.0 + 40.0);
            Lumen.haze(on);
            Lumen.split(0.5F * on);
        }
    }

    private static void jetSpecks(Vec3 at, Vec3 dir, double wide, double length, double much, double s) {
        double go = 95.0 * Math.sqrt(Math.max(0.2, s)), last = length / go, n = Math.min(4.0, Math.max(0.3, length / 60.0));
        Motes.emit(BRAID, 95_000 * n * much).at(at).braid(wide, length, 0.075, dir.x, dir.y, dir.z).speed(go, go).life(0.25 * last, 0.6 * last).size(0.018, 0.060 + 0.012 * s).go();
        Motes.emit(BRAID, 34_000 * n * much).at(at).braid(wide * 0.38, length, 0.12, dir.x, dir.y, dir.z).speed(go * 1.7, go * 1.7).life(0.15 * last, 0.4 * last).size(0.014, 0.045 + 0.010 * s).go();
        Motes.emit(PEARL, 2_600 * n * much).at(at).braid(wide * 1.05, length, 0.22, dir.x, dir.y, dir.z).speed(go, go).life(0.3 * last, 0.7 * last).size(0.10, 0.34).go();
    }

    /** A hole in space with its disc and its jets, this frame. */
    static void hole(Vec3 at, Vec3 axis, float r, float disc, float outer, float jet, float half, float up, float down, float shine, double spin) {
        hole(at, axis, r, disc, outer, jet, half, up, down, shine, spin, false, false);
    }

    /** {@code out}: light pours out of it instead of winding in. {@code plume}: its jets flare off the edge of its shadow, inside a wide cone, instead of being a weapon's beam. */
    static void hole(Vec3 at, Vec3 axis, float r, float disc, float outer, float jet, float half, float up, float down, float shine, double spin, boolean plume, boolean out) {
        Lumen.plain();
        // sizes are given for a shadow nearly four horizons wide; light bends so that it is two and a half
        float q = 1.5F;
        float r1 = r * q, outer1 = outer / q, half1 = half / q, up1 = plume ? up : up / q, down1 = plume ? down : down / q;
        Motes.dark(at, r1, axis, plume);
        Swarm.hole(at, axis, r1, outer1, Math.min(1.6F, disc), out);
        Lumen.body("quasar", at, p -> p.f("R", r1).f("Axis", (float) axis.x, (float) axis.y, (float) axis.z).f("Disc", 2.9F, outer1, disc, 0.055F)
                .f("Jet", jet, half1, up1, down1).f("Hot", HOT[0], HOT[1], HOT[2]).f("Warm", WARM[0], WARM[1], WARM[2]).f("Cold", COLD[0], COLD[1], COLD[2])
                .f("Spin", (float) (spin % 5000.0)).f("Pull", 1.0F).f("Shine", shine).f("Flare", plume ? 1.0F : 0.0F).f("Border", AstralFx.border(1.0F)));
    }

    static void sunBody(Vec3 at, float r, float power, float seed) {
        Lumen.body("star", at, p -> p.f("R", r).f("Power", power).f("Seed", seed).f("Hot", HOT[0], HOT[1], HOT[2]).f("Warm", WARM[0], WARM[1], WARM[2]).f("Cold", COLD[0], COLD[1], COLD[2]));
    }

    /** What pours out of a hole of this size: off the edge of its shadow along the disc, all round it, and down both jets as a quasar's does. */
    static void feed(Vec3 at, Vec3 axis, double s, double dt) {
        double q = Math.sqrt(s), rim = s * SHADOW;
        Motes.emit(OUTFLOW, 11_000 * q * dt).at(at).ring(rim * 1.08, 0.10, axis.x, axis.y, axis.z).speed(3.0 + 3.0 * s, 9.0 + 11.0 * s).whirl(0.0, 7.0 + 6.0 * s).life(0.8, 2.4).size(0.03 + 0.012 * s, 0.07 + 0.03 * s).go();
        Motes.emit(OUTFLOW, 4_000 * q * dt).at(at).shell(rim * 1.02).speed(4.0 + 3.0 * s, 10.0 + 12.0 * s).life(0.8, 2.4).size(0.03 + 0.010 * s, 0.06 + 0.025 * s).go();
        Motes.emit(GRAIN, 34_000 * q * dt).at(at).ring(rim * 1.5, 0.35, axis.x, axis.y, axis.z).speed(1.0 + s, 4.0 + 6.0 * s).whirl(0.0, 6.0 + 4.5 * s).life(1.0, 3.2).size(0.015 + 0.006 * s, 0.05 + 0.02 * s).go();
        Motes.emit(STARDUST, 2_500 * q * dt).at(at).shell(rim * 1.1).speed(2.0 + s, 6.0 + 6.0 * s).life(1.5, 3.5).size(0.06 + 0.02 * s, 0.14 + 0.06 * s).go();
        for (int side = -1; side <= 1; side += 2) {
            Vec3 dir = axis.scale(side);
            Motes.emit(STREAM, 9_000 * q * dt).at(at).cone(s * 0.5, 0.05, dir.x, dir.y, dir.z).speed(20.0 + 12.0 * s, 44.0 + 24.0 * s).life(0.3, 1.1).size(0.04, 0.05 + 0.03 * s).go();
            // the spray about it
            Motes.emit(STREAM, 6_000 * q * dt).at(at).cone(s * 1.4, 0.22, dir.x, dir.y, dir.z).speed(14.0 + 9.0 * s, 34.0 + 20.0 * s).life(0.4, 1.4).size(0.03, 0.05 + 0.025 * s).go();
            jetSpecks(at.add(dir.scale(rim * 0.9)), dir, rim * 0.42, 10.0 + 26.0 * s, 0.35 * dt * Math.min(1.0, q), s);
        }
    }

    // ------------------------------------------------------------------ a hole in the hands

    /** The sound of a black hole, from when it leaves the hands to its last. */
    static void drag(BlackHoleEntity h) {
        draught(h, () -> h.phase() == BlackHoleEntity.THROWN ? 0.9 : 0.5 + 0.5 * h.size() / h.fullSize());
    }

    /** Each tick while one is charged: the day goes, the ground trembles, and it is heard to grow. */
    static void gathering(Minecraft mc, BlackHoleEntity h) {
        Vec3 at = HoleHands.place(h, 1.0F);
        float c = h.chargeNow, near = ScreenFx.within(at.x, at.y, at.z, 40.0 + 60.0 * c, 120.0 + 180.0 * c);
        rising(h);
        ScreenFx.night(near * smooth(c * 2.2F), near * 0.75F * c);
        ScreenFx.shake((0.02F + 0.22F * c * c) * near);
        ScreenFx.lamp(h, at.x, at.y, at.z, 7.0F + 26.0F * c, HOT, 1.0F + 2.2F * c, 0.12F);
        ScreenFx.chroma(0.10F * c * near);
        // each third of it goes out through the land, and the last sets everything loose
        for (int i = 1; i <= 3; i++) {
            float mark = i / 3.0F - 0.004F;
            if (h.chargeO >= mark || c < mark) continue;
            Lumen.front(at, 26.0 + 22.0 * i, 24.0 * i * i, 0.8 + 0.7 * i, 0.5 + 0.25 * i, 0.5);
            Lumen.kick(-2.5F * i * near);
            ScreenFx.shake((0.2F + 0.14F * i) * near);
            Motes.emit(GRAIN, 14_000 * i).at(at).ring(1.0, 0.3, 0, 1, 0).speed(8.0, 16.0 + 16.0 * i).life(0.5, 1.6).size(0.02, 0.10).go();
        }
    }

    /** Each frame while one is charged: the hole itself, light flowing into it out of the air, and all round its caster the land coming up to it. */
    static void gather(BlackHoleEntity h, Vec3 at, Vec3 axis, float s, float c, float pt, float dt) {
        float near = ScreenFx.within(at.x, at.y, at.z, 40.0 + 60.0 * c, 120.0 + 180.0 * c);
        hole(at, axis, s, 1.0F, 5.0F + 3.0F * c, 0.35F + 0.5F * c, 0.42F, 9.0F + 9.0F * c, 9.0F + 9.0F * c, 1.1F, Lumen.clock() * (1.4 + 1.6 * c), true, false);
        Lumen.sun(at, (0.05F + 0.16F * c) * near, HOT);
        Lumen.tint(Lumen.VIOLET, (0.12F + 0.3F * c) * near);
        Lumen.expose(1.0F - 0.30F * c * near);
        Lumen.split((0.05F + 0.25F * c) * near);
        Lumen.hold(-7.0F * c * near);
        double r = s * SHADOW;
        Motes.well(at, 2.5 + 7.0 * c, 9.0 + 26.0 * c, 0.45, r, axis);
        // nothing comes off the hands: fine light gathers out of the air close about it and winds in, more and faster the more it has
        double close = r * 5.0 + 0.5 + 0.5 * c;
        Motes.emit(INFALL, (2_200 + 6_000 * c) * dt).at(at).ring(close, 0.45, axis.x, axis.y, axis.z).speed(-close * 0.7, -close * 1.5).whirl(close * 0.1, close * 0.55).life(0.4, 1.0).size(0.005, 0.012 + 0.014 * c).go();
        Motes.emit(INFALL, (1_200 + 3_500 * c) * dt).at(at).shell(close * 1.1).speed(-close * 0.9, -close * 1.9).whirl(0.0, close * 0.2).life(0.4, 1.0).size(0.005, 0.011 + 0.012 * c).go();
        Motes.emit(GRAIN, (3_000 + 9_000 * c) * dt).at(at).ring(close * 1.2, 0.7, axis.x, axis.y, axis.z).speed(-close * 0.3, -close * 0.9).whirl(0.0, close * 0.5).life(0.5, 1.3).size(0.004, 0.012 + 0.010 * c).go();
        // out of the air about the caster, and from further off the more it has
        double wide = 3.0 + 13.0 * c;
        Motes.emit(INFALL, (900 + 5_200 * c) * dt).at(at).shell(wide).speed(-wide * 0.6, -wide * 1.5).whirl(0.0, wide * 0.12).life(0.6, 1.6).size(0.012 + 0.02 * c, 0.03 + 0.06 * c).go();
        Motes.emit(GRAIN, (4_000 + 46_000 * c) * dt).at(at.add(0, -1.3 - 2.2 * c, 0)).ring(wide * 1.3, 0.35, 0, 1, 0).speed(-wide * 0.2, -wide * 0.8).whirl(0.0, 1.0 + wide * 0.35).life(0.9, 2.6).size(0.012, 0.04 + 0.04 * c).go();
        Motes.emit(RISE, (600 + 8_000 * c) * dt).at(at).land(5.0 + 22.0 * c, 0.6).speed(-0.5, 0.5).life(0.9, 2.6).size(0.02, 0.06 + 0.08 * c).drift(0, 3.0 + 10.0 * c, 0).go();
        Motes.emit(DUST, 60 * c * dt).at(at).land(6.0 + 20.0 * c, 0.5).speed(-4.0, 1.0).life(1.0, 2.6).size(0.4, 1.0 + 1.2 * c).drift(0, 2.0 + 3.0 * c, 0).over(0.5, 0.0).go();
        if (c > 0.15F && h.level() instanceof ClientLevel level) {
            loose += dt * 90.0 * c * Tune.DEBRIS_DENSITY.get();
            lift(level, at, 6.0 + 20.0 * c, 7.0 + 12.0 * c);
        }
    }

    /** It leaves the hands. */
    static void pushed(BlackHoleEntity h) {
        Vec3 at = HoleHands.place(h, 0.0F);
        Entity o = h.level().getEntity(h.holder());
        Vec3 dir = o == null ? new Vec3(0, 1, 0) : o.getViewVector(1.0F);
        float c = h.charge(), near = ScreenFx.within(at.x, at.y, at.z, 60.0, 240.0);
        Lumen.flood(WARM, (0.05F + 0.13F * c) * near);
        Lumen.kick((7.0F + 15.0F * c) * near);
        Lumen.front(at, 70.0 + 50.0 * c, 40.0 + 200.0 * c, 1.5 + 3.5 * c, 0.8 + 0.6 * c, 0.6);
        ScreenFx.shake((0.35F + 0.75F * c) * near);
        aftershock = Math.max(aftershock, 1.5F * c * near);
        Vec3 off = at.add(dir.scale(3.5 + 2.0 * c));
        for (int i = 0; i < 3; i++)
            Motes.emit(SPARK, 3_000 + 11_000 * c).at(off.add(dir.scale(i * (3.0 + 7.0 * c)))).ring(0.7 + 1.8 * c, 0.2, dir.x, dir.y, dir.z).speed(6.0 + 6.0 * i, 20.0 + 42.0 * c - 5.0 * i).life(0.3, 1.1).size(0.02, 0.08 + 0.12 * c).go();
        Motes.emit(STREAM, 6_000 + 16_000 * c).at(off).line(0.9 + 1.6 * c, 14.0 + 40.0 * c, dir.x, dir.y, dir.z).speed(20.0, 90.0).life(0.2, 0.8).size(0.03, 0.10 + 0.08 * c).go();
    }

    /** Each frame on its way: the hole with all it drags behind it. */
    static void flung(BlackHoleEntity h, Vec3 at, Vec3 axis, float s, float c, float dt) {
        float near = ScreenFx.within(at.x, at.y, at.z, 60.0 + 80.0 * c, 220.0 + 200.0 * c);
        hole(at, axis, s, 1.5F, 7.0F, 0.8F, 0.42F, 22.0F, 22.0F, 1.8F, Lumen.clock() * 3.0, true, true);
        Lumen.sun(at, (0.16F + 0.2F * c) * near, HOT);
        Lumen.tint(Lumen.VIOLET, 0.35F * near);
        Lumen.split(0.3F * near);
        Vec3 v = h.position().subtract(h.xOld, h.yOld, h.zOld);
        if (v.lengthSqr() < 0.01) return;
        Vec3 back = v.normalize().scale(-1.0);
        double r = s * SHADOW, len = 8.0 + r * 9.0;
        Motes.emit(STREAM, (14_000 + 34_000 * c) * dt).at(at).line(r * 1.1, len, back.x, back.y, back.z).speed(2.0, 26.0).life(0.25, 1.0).size(0.04, 0.08 + 0.05 * r).go();
        Motes.emit(GRAIN, (30_000 + 90_000 * c) * dt).at(at).braid(r * 1.6, len * 1.3, 0.25, back.x, back.y, back.z).speed(0.0, 7.0).life(0.6, 2.0).size(0.03, 0.10 + 0.03 * r).go();
        Motes.emit(STARDUST, (6_000 + 16_000 * c) * dt).at(at).line(r * 1.8, len, back.x, back.y, back.z).speed(0.0, 5.0).life(0.9, 2.6).size(0.06, 0.28).go();
    }

    /** It is there: for a blink everything near is drawn to it, and then it opens. */
    static void opened(BlackHoleEntity h) {
        Vec3 at = h.position();
        float c = h.charge(), near = ScreenFx.within(at.x, at.y, at.z, 60.0 + 120.0 * c, 220.0 + 340.0 * c);
        double r = 6.0 + 26.0 * c;
        Lumen.flood(HOT, (0.08F + 0.42F * c) * near);
        Lumen.kick((-6.0F - 12.0F * c) * near);
        Lumen.front(at, 50.0 + 50.0 * c, 60.0 + 320.0 * c, 2.0 + 5.0 * c, 1.0 + 0.5 * c, 0.7);
        ScreenFx.shake((0.4F + 0.8F * c) * near);
        aftershock = Math.max(aftershock, (0.8F + 2.2F * c) * near);
        Vec3 axis = h.axis();
        Motes.emit(SPARK, 8_000 + 60_000 * c).at(at).ring(r * 0.2, 0.2, axis.x, axis.y, axis.z).speed(r, r * 3.4).life(0.5, 1.8).size(0.05, 0.16 + 0.14 * c).go();
        Motes.emit(OUTFLOW, 6_000 + 34_000 * c).at(at).shell(r * 0.25).speed(r, r * 2.6).whirl(0.0, r * 0.7).life(0.8, 2.0).size(0.04, 0.10 + 0.12 * c).go();
        Motes.emit(DUST, 300 + 1_800 * c).at(at).land(r, 0.5).speed(r * 0.2, r).life(1.2, 3.6).size(0.8, 1.6 + 3.0 * c).drift(0, 2.0, 0).go();
    }

    // ------------------------------------------------------------------ craters

    /** A burst of any size: {@code land} if it takes a piece of the ground with it. */
    static void crater(ClientLevel level, Vec3 at, double r, boolean land) {
        float near = ScreenFx.within(at.x, at.y, at.z, r * 2.5 + 8.0, r * 12.0 + 60.0), size = (float) Math.min(1.0, r / 26.0);
        fireball(at, r * 1.15, 0.8 + r / 18.0, 0.55F + 0.45F * size);
        Lumen.flood(HOT, (0.10F + 0.55F * size) * near);
        Lumen.kick((3.0F + 15.0F * size) * near);
        Lumen.front(at, 34.0 + r * 1.2, r * 5.0 + 10.0, 1.4 + r * 0.14, 0.5 + 0.8 * size, 0.4);
        ScreenFx.shake((0.30F + 0.8F * size) * near);
        aftershock = Math.max(aftershock, 2.0F * size * near);
        double n = Math.pow(r / 10.0, 1.5);
        Motes.emit(SPARK, 9_000 * n).at(at).ball(r * 0.2).speed(r * 0.5, 12.0 + r * 3.2).life(0.7, 2.4).size(0.06, 0.16 + r * 0.006).drift(0, 4.0 + r * 0.4, 0).go();
        Motes.emit(STARDUST, 6_000 * n).at(at).ball(r * 0.5).speed(r * 0.2, r * 1.6).life(1.0, 3.2).size(0.10, 0.36).go();
        Motes.emit(FIRE, 420 * Math.min(3.0, n)).at(at).ball(r * 0.4).speed(r * 0.2, r).life(0.6, 1.8).size(r * 0.06, r * 0.22).go();
        if (!land) return;
        Motes.emit(DUST, 700 * Math.min(3.0, n)).at(at).land(r * 1.2, 0.6).speed(r * 0.3, r * 1.6).life(1.6, 4.5).size(r * 0.08, r * 0.25).drift(0, 1.5, 0).go();
        Motes.emit(EMBER, 5_000 * n).at(at).ball(r * 1.1).speed(0, r * 0.4).life(1.5, 5.0).size(0.04, 0.16).drift(0, 4.0, 0).over(0.6, 0.1).go();
        tear(level, at, 0.0, r * 1.05, 26.0 * r * r, 9.0 + r * 0.8, 12.0 + r * 0.9, 4.0, 0.12, 0.8F);
    }

    /** Another bite of the land goes up into a black hole. */
    private static void bite(ClientLevel level, Vec3 at, double r) {
        float near = ScreenFx.within(at.x, at.y, at.z, r * 1.5 + 10.0, r * 6.0 + 60.0);
        ScreenFx.shake((0.25F + (float) Math.min(0.6, r / 90.0)) * near);
        rips = 0;
        ripping(level, at, r, at.add(0, r * 0.4, 0), 14.0, 1.0);
        ripping(level, at, r, at.add(0, r * 0.4, 0), 14.0, 1.0);
        Lumen.kick(-2.5F * near);
        // torn up slowly enough for the hole to catch it
        tear(level, at, r * 0.6, r * 1.12, 26.0 * r + 200.0, -6.0 - r * 0.12, 13.0 + r * 0.5, Math.max(4.0, r * 0.3), 0.9, 0.35F);
        Motes.emit(DUST, 60 + 2.0 * r).at(at).land(r * 1.2, 0.35).speed(-r * 0.5, 1.0).life(1.5, 4.0).size(0.6 + r * 0.02, 1.4 + r * 0.05).drift(0, 5.0 + r * 0.2, 0).over(0.8, 0.0).go();
        Motes.emit(RISE, 9_000).at(at).land(r * 1.25, 0.4).speed(-3.0, 1.0).life(1.2, 3.0).size(0.05, 0.2).drift(0, 12.0, 0).over(0.8, 0.0).go();
    }

    // ------------------------------------------------------------------ stars that fall

    private record Meteor(Vec3 from, Vec3 to, double begun, double r, float seed) {}

    private static final List<Meteor> METEORS = new ArrayList<>();

    private static void meteor(Vec3 from, Vec3 to, double r) {
        METEORS.add(new Meteor(from, to, Lumen.clock(), r, RND.nextFloat() * 30.0F));
    }

    private static void meteors(float dt) {
        for (int i = METEORS.size() - 1; i >= 0; i--) {
            Meteor m = METEORS.get(i);
            double k = (Lumen.clock() - m.begun) / (Marvels.E_DROP / 20.0);
            if (k >= 1.0) {
                METEORS.remove(i);
                continue;
            }
            Vec3 way = m.to.subtract(m.from), at = m.from.add(way.scale(k * k * 0.35 + k * 0.65)), back = way.normalize().scale(-1.0);
            // with a sky full of them only the nearest few are suns; the rest are the light they shed
            if (i < 6) sunBody(at, (float) (m.r * 0.32), 1.0F, m.seed);
            comet(at, back, m.r * 0.32, dt, 0.5);
        }
    }

    /** The tail of a star on its way. */
    private static void comet(Vec3 at, Vec3 back, double r, float dt, double much) {
        double len = r * 5.0 + 14.0;
        Motes.emit(STREAM, 16_000 * dt * much).at(at).line(r * 0.9, len, back.x, back.y, back.z).speed(2.0, 24.0).life(0.25, 1.0).size(0.08, 0.10 + r * 0.05).go();
        Motes.emit(FIRE, 260 * dt * much).at(at).line(r * 0.7, len * 0.6, back.x, back.y, back.z).speed(1.0, 9.0).life(0.4, 1.3).size(r * 0.3, r * 0.75).go();
        Motes.emit(STARDUST, 9_000 * dt * much).at(at).line(r * 1.3, len, back.x, back.y, back.z).speed(0.0, 6.0).life(0.8, 2.6).size(0.08, 0.34).go();
    }

    private static void hurled(Vec3 at, Vec3 dir, double r, float charge) {
        float near = ScreenFx.within(at.x, at.y, at.z, 60.0, 260.0);
        Lumen.flood(HOT, (0.2F + 0.45F * charge) * near);
        Lumen.kick((9.0F + 12.0F * charge) * near);
        Lumen.front(at, 90.0, 90.0 + 160.0 * charge, 2.5 + r * 0.5, 1.1, 0.7);
        ScreenFx.shake((0.6F + 0.5F * charge) * near);
        Motes.emit(SPARK, 14_000 + 36_000 * charge).at(at).ring(r * 1.1, 0.4, dir.x, dir.y, dir.z).speed(10.0, 50.0 + r * 8.0).life(0.4, 1.4).size(0.06, 0.26).go();
    }

    private static void starTick(MarvelEntity m) {
        Vec3 at = m.position();
        float near = ScreenFx.within(at.x, at.y, at.z, 90.0, 420.0), c = m.chargeNow;
        double r = Marvels.starRadius(m.sizeNow, c);
        ScreenFx.night(near, (0.30F + 0.35F * c) * near);
        ScreenFx.lamp(m, at.x, at.y, at.z, (float) (40.0 + r * 12.0), HOT, m.phase() == 3 ? 0.4F : 1.1F + 1.3F * c, 0.35F);
        ScreenFx.shake((m.phase() == 2 ? 0.35F : 0.05F + 0.24F * c) * near);
    }

    private static void star(Minecraft mc, MarvelEntity m, float pt, float dt) {
        Vec3 at = m.getPosition(pt);
        float t = m.inPhase() + pt, c = Mth.lerp(pt, m.chargeO, m.chargeNow), seed = m.getId() % 97;
        double s = m.sizeNow, r = Marvels.starRadius(s, c);
        float near = ScreenFx.within(at.x, at.y, at.z, 120.0, 420.0), power = m.phase() == 3 ? Mth.clamp(1.0F - t / 24.0F, 0.0F, 1.0F) : 1.0F;
        sunBody(at, (float) r, power, seed); // it only grows with what it holds: no beat, the fire on it moves enough
        Lumen.sun(at, (0.16F + 0.26F * c) * near * power, HOT);
        Lumen.tint(WARM, 0.35F * near);
        if (m.phase() == 0) {
            Vec3 back = m.aimNow.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : m.aimNow.normalize().scale(-1.0);
            comet(at, back, r, dt, 1.3);
        } else if (m.phase() == 1) {
            Lumen.hold(-7.0F * c * near);
            Lumen.expose(1.0F - 0.34F * c * near);
            Lumen.split(0.35F * c * near);
            Motes.well(at, 26.0 + r * 8.0, 40.0 + 50.0 * c, 0.9, r * 0.9, new Vec3(0.2, 0.95, 0.1).normalize());
            // it drinks light: from all round, and out of the ground
            Motes.emit(INFALL, (2_500 + 6_000 * c) * dt).at(at).shell(9.0 + r * 3.0).speed(-6.0, -16.0).whirl(0.0, 10.0).life(0.8, 2.2).size(0.04, 0.10 + 0.08 * c).go();
            Motes.emit(GRAIN, (24_000 + 70_000 * c) * dt).at(at).ring(12.0 + r * 4.5, 0.8, 0.2, 0.95, 0.1).speed(-2.0, -8.0).whirl(0.0, 15.0).life(0.9, 2.4).size(0.02, 0.09).go();
            Motes.emit(RISE, (2_500 + 9_000 * c) * dt).at(at).land(16.0 + 22.0 * c, 1.0).speed(-1.0, 1.0).life(1.0, 2.8).size(0.04, 0.16).drift(0, 8.0 + 12.0 * c, 0).go();
            Motes.emit(SPARK, 5_000 * c * dt).at(at).shell(r).speed(6.0, 20.0 + 26.0 * c).life(0.3, 1.0).size(0.04, 0.16).go();
            if (c > 0.25F) {
                loose += dt * 120.0 * c * Tune.DEBRIS_DENSITY.get();
                lift(mc.level, at, 12.0 + 20.0 * c, 13.0 + 13.0 * c);
            }
        } else if (m.phase() == 2) {
            Vec3 back = m.aimNow.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : m.aimNow.normalize().scale(-1.0);
            comet(at, back, r, dt, 3.0 + 4.0 * c);
            Lumen.hold(6.0F * near);
        } else Motes.emit(STARDUST, 9_000 * dt).at(at).ball(r).speed(0.5, 5.0).life(1.0, 3.0).size(0.08, 0.3).go();
    }

    // ------------------------------------------------------------------ the end of the world

    private static void end(ClientLevel level, Vec3 at, float s, Vec3 up) {
        Lumen.flood(Lumen.WHITE, 1.0F);
        Lumen.kick(42.0F);
        fireball(at, 105.0 * s, 5.0, 0.9F);
        fireball(at.add(up), 60.0 * s, 4.0, 1.0F);
        for (int i = 0; i < 3; i++) Lumen.front(at, 60.0 + 70.0 * i, 900.0, 9.0 + 7.0 * i, 2.2 - 0.5 * i, 0.8);
        ScreenFx.shake(2.0F);
        ScreenFx.chroma(1.0F);
        ScreenFx.flare(at.x, at.y + 60.0, at.z, 700.0F, HOT, 4.0F, 90);
        aftershock = 14.0F;
        Motes.emit(SPARK, 220_000).at(at).ball(20.0 * s).speed(30.0, 260.0).life(1.5, 6.0).size(0.15, 0.9).drift(0, 40.0, 0).go();
        Motes.emit(STARDUST, 200_000).at(at).shell(40.0 * s).speed(20.0, 170.0).life(4.0, 10.0).size(0.2, 0.9).go();
        Motes.emit(EMBER, 160_000).at(at.add(0, 40, 0)).ball(150.0).speed(0, 30.0).life(6.0, 16.0).size(0.08, 0.3).drift(0, 6.0, 0).over(7.0, 0.5).go();
        tear(level, at, 0.0, 130.0 * s, 26_000, 60.0, 80.0, 12.0, 1.4, 1.0F);
    }

    private static double outrun;

    private static void endTick(MarvelEntity m) {
        int t = m.inPhase(), phase = m.phase();
        Vec3 at = m.position(), foot = at.add(m.aimNow);
        float here = phase == 3 ? still(t) : 1.0F;
        ScreenFx.night(phase == 0 ? smooth(t / 60.0) : here, phase == 0 ? 0.65F * smooth(t / 120.0) : phase == 3 ? 0.45F * here : 0.75F);
        ScreenFx.lamp(m, at.x, at.y, at.z, 420.0F, phase == 0 ? WARM : HOT, phase == 2 ? 3.4F * (1.0F - smooth(t / (double) Marvels.E_HUSH)) : 1.2F + 1.6F * smooth(t / 160.0), 0.2F);
        if (phase == 0) ScreenFx.shake(0.10F + 0.25F * smooth(t / (double) Marvels.E_OMEN));
        else if (phase == 1) ScreenFx.shake(0.45F + 0.25F * smooth(t / (double) Marvels.E_HOLE));
        else if (phase == 2) ScreenFx.shake(0.7F * (1.0F - smooth(t / 30.0))); // and then nothing moves at all
        else {
            ScreenFx.shake(0.05F + 0.45F * here);
            Minecraft mc = Minecraft.getInstance();
            double r = m.chargeNow;
            if (mc.level != null && r > 6.0 && r < outrun + 400.0) tear(mc.level, foot, r + 3.0, r + 20.0, Math.min(900.0, 60.0 + r * 3.0), 22.0, 46.0, 14.0, 0.1, 1.0F);
        }
    }

    /** The front can take minutes to reach the end of the world: day comes back over the waste it leaves behind, from 20 seconds on. */
    private static float still(double t) {
        return 1.0F - smooth((t - 400.0) / 200.0);
    }

    private static void ending(Minecraft mc, MarvelEntity m, float pt, float dt) {
        Vec3 at = m.getPosition(pt), foot = at.add(m.aimO.lerp(m.aimNow, pt)), axis = new Vec3(0.10, 0.985, 0.14).normalize();
        float t = m.inPhase() + pt, s = m.sizeNow;
        outrun = m.chargeNow;
        Lumen.tint(WARM, m.phase() == 3 ? 0.7F * still(t) : 0.7F);
        if (m.phase() == 0) {
            float k = Mth.clamp(t / Marvels.E_OMEN, 0.0F, 1.0F);
            // the sky's own heart comes near: a point, a star, a sun
            float last = smooth((k - 0.9) / 0.1);
            float r = (float) (Marvels.E_STAR * 2.0 * s) * (0.05F + 0.95F * smooth(k * 1.1)) * (1.0F - 0.9F * last);
            sunBody(at, r, 1.0F + 1.5F * last, 5.0F);
            Lumen.sun(at, 0.3F + 0.5F * k, HOT);
            Lumen.expose(1.0F - 0.25F * k - 0.3F * last);
            Lumen.hold(-9.0F * smooth(k));
            Lumen.split(0.3F * k);
            Motes.emit(GRAIN, 60_000 * k * dt).at(at).ring(120.0 * s, 0.8, axis.x, axis.y, axis.z).speed(-5.0, -20.0).whirl(0.0, 30.0).life(1.5, 4.0).size(0.08, 0.4).go();
            Motes.emit(RISE, 9_000 * k * dt).at(foot).land(110.0 * s, 1.0).speed(-1.0, 1.0).life(1.5, 4.5).size(0.06, 0.26).drift(0, 10.0, 0).go();
            return;
        }
        if (m.phase() == 1 || m.phase() == 2) {
            boolean hush = m.phase() == 2;
            float k = hush ? Mth.clamp(t / Marvels.E_HUSH, 0.0F, 1.0F) : Mth.clamp(t / Marvels.E_HOLE, 0.0F, 1.0F);
            float shut = hush ? smooth(k * 1.25) : 0.0F, born = hush ? 1.0F : smooth(t / 16.0);
            float r = (float) (Marvels.E_HORIZON * s) * born * (1.0F - 0.985F * shut), reach = (float) (at.distanceTo(foot) / Math.max(r, 0.05F));
            float jet = hush ? Math.max(0.0F, 1.0F - k * 5.0F) : smooth(t / 8.0) * (1.0F + 1.4F * (float) Math.exp(-t * 0.08) + 0.12F * Mth.sin(t * 2.1F));
            double wide = 22.0 * s;
            hole(at, axis, r, (1.15F + (hush ? 7.0F * k * k : 0.0F)) * born, 13.0F - 9.0F * shut, jet, (float) (wide / Math.max(r, 0.05F)), 30.0F, reach + 40.0F, 1.0F + 12.0F * shut, Lumen.clock() * (1.0 + 2.5 * shut));
            Lumen.sun(at, hush ? 1.2F * (1.0F - shut) : 0.42F, HOT);
            Lumen.expose(hush ? 1.0F - 0.92F * smooth(k * 1.4) : 0.66F);
            Lumen.hold(hush ? -34.0F * smooth(k) : 5.0F + 4.0F * k);
            Lumen.split(0.35F + 0.4F * k);
            double big = Marvels.E_HORIZON * s;
            Motes.well(at, big * 24.0, (hush ? 700.0 : 60.0 + 80.0 * k) * s, hush ? 4.0 : 1.2, r * SHADOW, axis);
            double rate = (hush ? 2.2 * (1.0 - k) : 1.0);
            Motes.emit(INFALL, 14_000 * rate * dt).at(at).ring(big * 14.0, 0.5, axis.x, axis.y, axis.z).speed(-20.0 * s, -50.0 * s).whirl(0.0, 70.0 * s).life(1.2, 3.4).size(0.10 * s, 0.45 * s).go();
            Motes.emit(GRAIN, 90_000 * rate * dt).at(at).ring(big * 14.0, 0.85, axis.x, axis.y, axis.z).speed(-6.0, -26.0).whirl(0.0, 60.0).life(1.6, 4.0).size(0.08, 0.32).go();
            Motes.emit(RISE, 30_000 * rate * dt).at(foot).land(130.0 * s, 1.0).speed(-3.0, 2.0).life(1.6, 4.5).size(0.06, 0.3).drift(0, hush ? 60.0 : 20.0, 0).go();
            loose += dt * (hush ? 1500.0 : 700.0) * Tune.DEBRIS_DENSITY.get();
            lift(mc.level, foot, 120.0 * s, hush ? 70.0 : 36.0);
            if (!hush && t > 8.0F) {
                Vec3 dir = foot.subtract(at).normalize();
                Motes.emit(STREAM, 20_000 * dt).at(at).line(wide * 0.75, at.distanceTo(foot), dir.x, dir.y, dir.z).speed(180.0, 420.0).life(0.1, 0.5).size(0.14, 0.5).go();
                Motes.emit(SPARK, 34_000 * dt).at(foot).cone(wide * 0.7, 0.9, 0, 1, 0).speed(30.0, 150.0).life(1.0, 3.6).size(0.12, 0.5).go();
                Motes.emit(FIRE, 420 * dt).at(foot).ball(wide).speed(6.0, 30.0).life(0.9, 2.4).size(wide * 0.14, wide * 0.42).drift(0, 30.0, 0).go();
                Motes.emit(DUST, 460 * dt).at(foot).land(wide * 2.2, 0.4).speed(wide * 0.6, wide * 2.0).life(2.0, 5.5).size(wide * 0.14, wide * 0.4).drift(0, 4.0, 0).go();
            }
            return;
        }
        // the front
        float r = Mth.lerp(pt, m.chargeO, m.chargeNow), full = Math.max(1.0F, Tune.END_RADIUS.f());
        float over = 1.0F - smooth((r / full - 0.94) / 0.06), high = 150.0F + 40.0F * s;
        Lumen.body("wall", foot, p -> p.f("R", Math.max(1.0F, r)).f("High", high).f("Power", over).f("Core", (float) Math.exp(-t * 0.012) * 1.2F * over).f("Thick", 16.0F + 0.06F * r)
                .f("Hot", HOT[0], HOT[1], HOT[2]).f("Warm", WARM[0], WARM[1], WARM[2]).f("Cold", COLD[0], COLD[1], COLD[2]));
        Lumen.sun(foot.add(0, 70, 0), 0.45F * over * (float) Math.exp(-t * 0.01), HOT);
        float close = (float) Math.exp(-Math.abs(foot.multiply(1, 0, 1).distanceTo(mc.gameRenderer.getMainCamera().getPosition().multiply(1, 0, 1)) - r) / 22.0);
        float here = still(t);
        Lumen.haze(Math.max(0.5F * here, 0.08F) + 0.5F * close);
        Lumen.split(0.4F * here + 0.8F * close);
        Lumen.expose(1.0F - 0.28F * here - 0.25F * close);
        Lumen.hold(16.0F * close);
        if (close > 0.7F) Lumen.flood(HOT, 0.75F * close * over);
        double n = Math.min(3.0, 0.3 + r / 120.0) * over;
        Motes.emit(SPARK, 34_000 * n * dt).at(foot).land(r + 6.0, 0.05).speed(10.0, 60.0).life(0.8, 3.0).size(0.12, 0.5).drift(0, 34.0, 0).go();
        Motes.emit(FIRE, 700 * n * dt).at(foot).land(r + 2.0, 0.08).speed(6.0, 26.0).life(0.8, 2.2).size(4.0, 13.0).drift(0, 22.0, 0).go();
        Motes.emit(DUST, 700 * n * dt).at(foot).land(r + 14.0, 0.08).speed(18.0, 40.0).life(1.5, 4.0).size(4.0, 14.0).drift(0, 6.0, 0).go();
    }

    private static double loose;

    /** Blocks that come loose here and there and go up. */
    private static void lift(ClientLevel level, Vec3 at, double r, double up) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (; loose >= 1.0; loose--) {
            double a = RND.nextDouble() * Mth.TWO_PI, d = r * Math.sqrt(RND.nextDouble());
            int x = Mth.floor(at.x + Math.cos(a) * d), z = Mth.floor(at.z + Math.sin(a) * d), y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
            BlockState st = level.getBlockState(p.set(x, y, z));
            if (st.isAir() || st.getRenderShape() != RenderShape.MODEL) continue;
            Rubble.toss(level, st, p, RND.nextGaussian() * 2.0, up * (0.6 + RND.nextDouble() * 0.7), RND.nextGaussian() * 2.0, 5.0 + RND.nextDouble() * 5.0, 0.3 + RND.nextDouble() * 0.6, 0.2F, 0.0);
        }
    }
}

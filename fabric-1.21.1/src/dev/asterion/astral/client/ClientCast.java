package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.AstralRegistry;
import dev.asterion.astral.Teleport;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.neoforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The teleport cast, as everyone sees it. It starts as soon as the caster begins choosing where to go: they rise half a
 * block and hover, breathing, while threads spun from specks of light (the cast_thread shader) wind up around them and
 * gather into one tether reaching into the sky, brighter and denser as the cast builds. Once a spot is picked the cast
 * surges for 400 ms, the threads tightening and streaming faster, the caster blazing with light, arms flung wide; then
 * they vanish in a burst. At the far end the threads unwind outward and the glow fades back into the body.
 */
public final class ClientCast {
    private static final int ARRIVE_TICKS = 16, BURST_TICKS = 18, FADE_TICKS = 8;
    /** How high the caster floats while casting, in blocks. */
    private static final float LIFT = 0.5F;

    private static final class Cast {
        long start = Long.MIN_VALUE, release = -1, depart = -1, arrive = -1, cancel = -1;
        Vec3 departPos;
        boolean burst;
    }

    private record Burst(Vec3 pos, long t0, float spin) {}

    /** Where a cast stands at one moment: gathered (0..1), surging after the pick (0..1), leaving, arriving, fading out. */
    private record State(float charge, float surge, float depart, float arrive, float fade, float glow, float visible) {}

    private static final Map<Integer, Cast> CASTS = new HashMap<>();
    private static final List<Burst> BURSTS = new ArrayList<>();

    // ------------------------------------------------------------------ network

    public static void handle(AstralNetwork.CastPayload p) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        long now = level.getGameTime();
        Cast c = CASTS.computeIfAbsent(p.entity(), k -> new Cast());
        switch (p.phase()) {
            case Teleport.CAST_START -> {
                c.start = now;
                c.release = c.depart = c.arrive = c.cancel = -1;
                c.burst = false;
                level.playLocalSound(p.x(), p.y(), p.z(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.7F, 1.4F, false);
                level.playLocalSound(p.x(), p.y(), p.z(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.35F, 1.9F, false);
            }
            case Teleport.CAST_RELEASE -> {
                if (c.start == Long.MIN_VALUE) c.start = now - Teleport.CHARGE_TICKS / 2;
                c.release = now;
                c.cancel = -1;
                level.playLocalSound(p.x(), p.y(), p.z(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.5F, 1.6F, false);
            }
            case Teleport.CAST_DEPART -> {
                if (c.start == Long.MIN_VALUE) c.start = now - Teleport.CHARGE_TICKS - Teleport.SELECT_TICKS;
                if (c.release < 0) c.release = now - Teleport.SELECT_TICKS;
                c.depart = now;
                c.cancel = -1;
                c.departPos = new Vec3(p.x(), p.y(), p.z());
                level.playLocalSound(p.x(), p.y(), p.z(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 0.6F, false);
            }
            case Teleport.CAST_ARRIVE -> {
                if (c.depart < 0) {
                    // we only see this end of it: the caster just walked into view
                    c.start = now - Teleport.CHARGE_TICKS - Teleport.SELECT_TICKS - Teleport.WARP_TICKS;
                    c.release = now - Teleport.SELECT_TICKS - Teleport.WARP_TICKS;
                    c.depart = now - Teleport.WARP_TICKS;
                    c.burst = true;
                }
                c.arrive = now;
            }
            case Teleport.CAST_CANCEL -> {
                if (c.depart < 0) c.cancel = now;
            }
            default -> { }
        }
        if (mc.player != null && p.entity() == mc.player.getId()) ClientTeleport.onOwnCast(p.phase());
    }

    // ------------------------------------------------------------------ timeline

    private static float clamp01(double v) {
        return (float) Mth.clamp(v, 0.0, 1.0);
    }

    private static float smooth(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3.0F - 2.0F * t);
    }

    private static State state(Cast c, double now) {
        float charge = c.start == Long.MIN_VALUE ? 0.0F : clamp01((now - c.start) / Teleport.CHARGE_TICKS);
        float surge = c.depart >= 0 ? 1.0F : c.release < 0 ? 0.0F : clamp01((now - c.release) / Teleport.SELECT_TICKS);
        float dep = c.depart < 0 ? 0.0F : clamp01((now - c.depart) / Teleport.WARP_TICKS);
        float arr = c.arrive < 0 ? 0.0F : clamp01((now - c.arrive) / ARRIVE_TICKS);
        float fade = c.cancel < 0 ? 1.0F : 1.0F - clamp01((now - c.cancel) / FADE_TICKS);
        float base = 0.12F + 0.3F * charge + 0.58F * surge * surge;
        float glow, visible;
        if (c.arrive >= 0) {
            glow = (1.0F - arr) * (1.0F - arr);
            visible = smooth(0.05F, 0.6F, arr);
        } else if (c.depart >= 0) {
            glow = Mth.lerp(smooth(0.0F, 0.6F, dep), base, 1.0F);
            visible = 1.0F - smooth(0.35F, 1.0F, dep);
        } else {
            glow = base * fade;
            visible = 1.0F;
        }
        return new State(charge, surge, dep, arr, fade, glow, visible);
    }

    /** 0..1: how far your own cast has gathered, -1 when you are not casting. */
    static float charging(float pt) {
        Minecraft mc = Minecraft.getInstance();
        Cast c = mc.player == null || CASTS.isEmpty() ? null : CASTS.get(mc.player.getId());
        if (c == null || c.start == Long.MIN_VALUE || c.depart >= 0 || c.arrive >= 0 || c.cancel >= 0) return -1.0F;
        return state(c, now(pt)).charge;
    }

    /** How far into the hover a caster is, 0..1: rising as the cast starts, sinking back as they arrive or give up. */
    private static float hover(Cast c, State s) {
        if (c.arrive >= 0) return 1.0F - smooth(0.1F, 0.8F, s.arrive);
        if (c.depart >= 0) return 1.0F;
        return smooth(0.0F, 0.5F, s.charge) * s.fade;
    }

    /** The hover's height in blocks, with a slow breathing bob. */
    private static float lift(float k, double time) {
        return k * (LIFT + 0.06F * Mth.sin((float) time * 0.16F));
    }

    /** Your own view floats up with you while you cast. */
    public static double cameraLift(Entity e, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (CASTS.isEmpty() || e != mc.player) return 0.0;
        Cast c = CASTS.get(e.getId());
        if (c == null) return 0.0;
        double now = now(pt);
        return lift(hover(c, state(c, now)), now);
    }

    private static double now(float pt) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0.0 : level.getGameTime() + pt;
    }

    // ------------------------------------------------------------------ ticking

    static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null || (CASTS.isEmpty() && BURSTS.isEmpty())) {
            AstralRegistry.CLIENT_CASTING.clear();
            return;
        }
        long now = level.getGameTime();
        RandomSource rnd = level.random;
        for (Iterator<Map.Entry<Integer, Cast>> it = CASTS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Cast> en = it.next();
            Cast c = en.getValue();
            if ((c.arrive >= 0 && now - c.arrive > ARRIVE_TICKS)
                    || (c.cancel >= 0 && now - c.cancel > FADE_TICKS)
                    || (c.depart >= 0 && c.arrive < 0 && now - c.depart > 60)
                    || (c.depart < 0 && c.start != Long.MIN_VALUE && now - c.start > 20 * 130)) {
                it.remove();
                continue;
            }
            if (c.depart >= 0 && !c.burst && now >= c.depart + Teleport.WARP_TICKS && c.departPos != null) {
                c.burst = true;
                BURSTS.add(new Burst(c.departPos, now, rnd.nextFloat() * Mth.TWO_PI));
                burstGlitter(c.departPos, rnd);
            }
            Entity e = level.getEntity(en.getKey());
            if (e == null) continue;
            State s = state(c, now);
            boolean selfFirstPerson = e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson() && !ClientTeleport.viewRaised();
            if (c.arrive >= 0) {
                if (s.arrive < 0.6F) {
                    for (int i = 0; i < 3; i++) {
                        double a = rnd.nextDouble() * Math.PI * 2, r = 0.3 + rnd.nextDouble() * 0.9;
                        mote(e.getX() + Math.cos(a) * r, e.getY() + rnd.nextDouble() * 2.1, e.getZ() + Math.sin(a) * r,
                                Math.cos(a) * 0.03, -0.01, Math.sin(a) * 0.03, rnd);
                    }
                }
            } else if (c.depart < 0 && c.cancel < 0) {
                // specks drift up off the hovering caster, thicker as the cast builds and in a rush once it surges
                int n = 1 + (int) (s.charge * 2.0F + s.surge * 4.0F);
                double lifted = lift(hover(c, s), now);
                for (int i = 0; i < n; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, r = 0.35 + rnd.nextDouble() * (0.5 + 0.5 * s.charge);
                    double y = lifted + rnd.nextDouble() * 1.9;
                    if (selfFirstPerson && y > 1.1 && r < 0.8) continue; // keep them out of the caster's own eyes
                    double sw = 0.02 + 0.03 * s.charge + 0.05 * s.surge;
                    mote(e.getX() + Math.cos(a) * r, e.getY() + y, e.getZ() + Math.sin(a) * r,
                            -Math.sin(a) * sw, 0.02 + rnd.nextDouble() * 0.03 + 0.05 * s.surge, Math.cos(a) * sw, rnd);
                }
            }
        }
        BURSTS.removeIf(b -> now - b.t0 > BURST_TICKS);
        // casters wear the same electric outline as telekinesis users until they vanish
        AstralRegistry.CLIENT_CASTING.clear();
        for (Map.Entry<Integer, Cast> en : CASTS.entrySet()) {
            Cast c = en.getValue();
            if (c.cancel >= 0 || c.arrive >= 0 || (c.depart >= 0 && now - c.depart >= Teleport.WARP_TICKS)) continue;
            Entity e = level.getEntity(en.getKey());
            if (e instanceof Player) AstralRegistry.CLIENT_CASTING.add(e.getUUID());
        }
    }

    /** One speck of the cast's glitter: cyan-white, a few in three flaring into stars. */
    private static void mote(double x, double y, double z, double vx, double vy, double vz, RandomSource rnd) {
        float w = rnd.nextFloat();
        GlitterFx.spawn(x, y, z, vx, vy, vz, 0.035F + rnd.nextFloat() * 0.04F, 30 + rnd.nextInt(30),
                0.55F + 0.45F * w, 0.88F + 0.12F * w, 1.0F, rnd.nextFloat() < 0.35F ? 1.0F : 0.15F);
    }

    private static void burstGlitter(Vec3 at, RandomSource rnd) {
        for (int i = 0; i < 70; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, el = (rnd.nextDouble() - 0.4) * 1.6, sp = 0.06 + rnd.nextDouble() * 0.2;
            double cx = Math.cos(a) * Math.cos(el), cz = Math.sin(a) * Math.cos(el), cy = Math.sin(el);
            GlitterFx.spawn(at.x + cx * 0.3, at.y + 1.0 + cy * 0.3, at.z + cz * 0.3, cx * sp - cz * 0.05, cy * sp * 0.7 + 0.02, cz * sp + cx * 0.05,
                    0.04F + rnd.nextFloat() * 0.05F, 25 + rnd.nextInt(35), 0.6F + 0.4F * rnd.nextFloat(), 0.92F, 1.0F, rnd.nextFloat() < 0.5F ? 1.0F : 0.3F);
        }
    }

    static void reset() {
        CASTS.clear();
        BURSTS.clear();
        AstralRegistry.CLIENT_CASTING.clear();
    }

    // ------------------------------------------------------------------ the caster's pose

    /**
     * The cast's stance: floating half a block up with a slow bob, arms held a little out and down, palms open, feet
     * hanging; when the spot is picked the arms fling wide and the head lifts. Everything is raised in the model itself,
     * so armour, held items and every glow pass rise with it.
     */
    /** True while this player is casting a teleport, so its pose outranks a model pack's. */
    public static boolean posing(Player p) {
        return !CASTS.isEmpty() && CASTS.containsKey(p.getId());
    }

    public static void pose(PlayerModel<?> model, Player p, float age) {
        if (ClientAstral.renderingHand || CASTS.isEmpty()) return;
        Cast c = CASTS.get(p.getId());
        if (c == null) return;
        double now = now(age - p.tickCount);
        State s = state(c, now);
        float k = hover(c, s);
        if (k <= 0.0F) return;
        float wide = s.surge;
        float breathe = Mth.sin(age * 0.12F) * 0.04F;
        float flutter = Mth.sin(age * 0.9F) * 0.04F * wide;
        if (model.attackTime <= 0.0F) {
            model.rightArm.xRot = Mth.lerp(k, model.rightArm.xRot, Mth.lerp(wide, -0.3F + breathe, -0.45F + flutter));
            model.rightArm.yRot = Mth.lerp(k, model.rightArm.yRot, Mth.lerp(wide, -0.1F, 0.0F));
            model.rightArm.zRot = Mth.lerp(k, model.rightArm.zRot, Mth.lerp(wide, 0.5F + breathe, 1.35F + flutter));
            model.leftArm.xRot = Mth.lerp(k, model.leftArm.xRot, Mth.lerp(wide, -0.3F + breathe, -0.45F - flutter));
            model.leftArm.yRot = Mth.lerp(k, model.leftArm.yRot, Mth.lerp(wide, 0.1F, 0.0F));
            model.leftArm.zRot = Mth.lerp(k, model.leftArm.zRot, Mth.lerp(wide, -0.5F - breathe, -1.35F - flutter));
        }
        model.head.xRot = Mth.lerp(k, model.head.xRot, Mth.lerp(wide, 0.12F, -0.3F));
        // feet hang loose below the hovering body
        float sway = Mth.sin(age * 0.08F) * 0.04F;
        model.rightLeg.xRot = Mth.lerp(k, model.rightLeg.xRot, 0.1F + sway);
        model.rightLeg.zRot = Mth.lerp(k, model.rightLeg.zRot, 0.06F + wide * 0.08F);
        model.leftLeg.xRot = Mth.lerp(k, model.leftLeg.xRot, -0.06F - sway);
        model.leftLeg.zRot = Mth.lerp(k, model.leftLeg.zRot, -0.06F - wide * 0.08F);
        // rise: model space points down
        float dy = -lift(k, now) * 16.0F;
        model.head.y += dy;
        model.body.y += dy;
        model.rightArm.y += dy;
        model.leftArm.y += dy;
        model.rightLeg.y += dy;
        model.leftLeg.y += dy;
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
    }

    // ------------------------------------------------------------------ the body: glowing, then gone

    /** While the caster fades out (or back in), draws them see-through instead of the normal render. True if it took over. */
    static boolean renderPre(RenderPlayerEvent.Pre e) {
        if (ClientAstral.renderingGhost || CASTS.isEmpty()) return false;
        Player player = e.getEntity();
        Cast c = CASTS.get(player.getId());
        if (c == null || !(player instanceof AbstractClientPlayer acp)) return false;
        float pt = e.getPartialTick();
        State s = state(c, now(pt));
        if (s.visible >= 0.999F) return false;
        e.setCanceled(true);
        ClientAstral.Info info = ClientAstral.info(player.getUUID());
        if (info != null && !ClientAstral.canSee(info, player == Minecraft.getInstance().player)) return true;
        ResourceLocation skin = acp.getSkin().texture();
        float yaw = Mth.lerp(pt, player.yRotO, player.getYRot());
        PlayerRenderer renderer = e.getRenderer();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource src = e.getMultiBufferSource();
        float alpha = s.visible * (info != null ? 0.6F : 1.0F);
        ClientAstral.renderingGhost = true;
        try {
            if (s.visible > 0.5F) renderer.render(acp, yaw, pt, ps, GhostBuffers.textOnly(src), e.getPackedLight());
            if (alpha > 0.004F || s.glow > 0.01F) {
                renderer.render(acp, yaw, pt, ps, GhostBuffers.spirit(src, skin, 0.92F, 0.97F, 1.0F, alpha,
                        BodyAura.CAST_R * s.glow, BodyAura.CAST_G * s.glow, BodyAura.CAST_B * s.glow), LightTexture.FULL_BRIGHT);
                BodyAura.settle(src);
            }
        } finally {
            ClientAstral.renderingGhost = false;
        }
        return true;
    }

    /**
     * 0..1: how far someone takes on the astral look, the whole figure steeped in blue and violet (skin and armour, not
     * what is held), because they wield a power or cast. The aura shader does it, on the finished picture.
     */
    static float steeped(Entity e, float pt) {
        if (!(e instanceof Player player)) return 0.0F;
        if (ClientAstral.info(player.getUUID()) != null) return ClientAstral.spiritLight(player); // a projected self wears it always
        if (player.isInvisible()) return 0.0F;
        Cast c = CASTS.get(player.getId());
        return EyeGlow.strength(player.getUUID(), pt) * (c == null ? 1.0F : state(c, now(pt)).visible);
    }

    /** The light filling the body of someone who casts, while they are all there (renderPre and the spirits light their own). */
    static float bodyLight(Entity e, float pt) {
        Cast c = CASTS.isEmpty() ? null : CASTS.get(e.getId());
        if (c == null || !(e instanceof Player player) || ClientAstral.info(player.getUUID()) != null) return 0.0F;
        State s = state(c, now(pt));
        return s.visible < 0.999F ? 0.0F : s.glow;
    }

    /** The same for a spirit that casts. */
    static float spiritLight(Player player, float pt) {
        Cast c = CASTS.isEmpty() ? null : CASTS.get(player.getId());
        return c == null ? 0.0F : state(c, now(pt)).glow;
    }

    // ------------------------------------------------------------------ the light show

    private static final int THREADS = 4, THREAD_POINTS = 34;

    static void render(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || (CASTS.isEmpty() && BURSTS.isEmpty())) return;
        double now = now(pt);
        float time = (float) now;
        Vec3 camPos = cam.getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f m = ps.last().pose();
        // the threads, spun from specks of light by their own shader (plain ribbons if it could not load)
        boolean shader = AstralRenderTypes.threadShader != null;
        VertexConsumer tv = buffers.getBuffer(shader ? AstralRenderTypes.THREAD : AstralRenderTypes.CORD);
        for (Map.Entry<Integer, Cast> en : CASTS.entrySet()) {
            Entity e = visible(level, mc, en.getKey());
            if (e == null) continue;
            if (e == cam.getEntity() && !cam.isDetached()) continue; // they would wind right across your own eyes
            Cast c = en.getValue();
            threads(tv, shader, m, camPos, e, c, state(c, now), now, pt);
        }
        buffers.endBatch(shader ? AstralRenderTypes.THREAD : AstralRenderTypes.CORD);
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);
        for (Map.Entry<Integer, Cast> en : CASTS.entrySet()) {
            Entity e = visible(level, mc, en.getKey());
            if (e == null) continue;
            Cast c = en.getValue();
            State s = state(c, now);
            if (e == cam.getEntity() && !cam.isDetached()) continue;
            Vec3 heart = e.getPosition(pt).add(0, 1.0 + lift(hover(c, s), now), 0);
            if (c.arrive >= 0) {
                float k = 1.0F - s.arrive;
                flare(vc, m, camPos, heart, 2.4 * k, 0.16 * k, 0.8F * k * k * k);
                continue;
            }
            // the surge: light gathers at the heart and flares as the caster leaves
            float orb = s.surge * s.fade;
            if (orb > 0.003F) {
                disc(vc, m, camPos, heart, 1.3 * (1.0 - 0.6 * s.depart), 0.35F, 0.8F, 1.0F, 0.16F * orb + 0.3F * s.depart);
                disc(vc, m, camPos, heart, 0.5 * (1.0 - 0.4 * s.depart), 0.85F, 0.97F, 1.0F, 0.14F * orb + 0.5F * s.depart);
                if (s.depart > 0.0F) flare(vc, m, camPos, heart, 0.5 + 3.0 * s.depart, 0.05 + 0.2 * s.depart, 0.9F * s.depart);
            }
        }
        for (Burst b : BURSTS) drawBurst(vc, m, camPos, b, now);
        buffers.endBatch(AstralRenderTypes.CORD);
    }

    private static Entity visible(ClientLevel level, Minecraft mc, int id) {
        Entity e = level.getEntity(id);
        if (e instanceof Player pl) {
            ClientAstral.Info info = ClientAstral.info(pl.getUUID());
            if (info != null && !ClientAstral.canSee(info, pl == mc.player)) return null;
        }
        return e;
    }

    /**
     * Threads of light wind up around the hovering caster from below the feet, closing in over the head into a single
     * tether that reaches up into the sky. They climb in as the cast gathers; the surge tightens them, speeds their
     * flow and throws the tether far higher; leaving pulls them in to nothing; arriving, they unwind outward and fade.
     */
    private static void threads(VertexConsumer vc, boolean shader, Matrix4f m, Vec3 cam, Entity e, Cast c, State s, double now, float pt) {
        float grow, alpha, spread;
        if (c.arrive >= 0) {
            grow = 1.0F;
            alpha = (float) Math.pow(1.0F - s.arrive, 1.5);
            spread = 1.0F + 1.6F * s.arrive;
        } else {
            grow = smooth(0.0F, 0.7F, s.charge);
            alpha = s.fade * (1.0F - smooth(0.3F, 1.0F, s.depart));
            spread = 1.0F - 0.75F * s.depart;
        }
        if (alpha <= 0.003F || grow <= 0.003F) return;
        float surge = s.surge;
        Vec3 feet = e.getPosition(pt).add(0, lift(hover(c, s), now) - 0.15, 0);
        double seconds = now / 20.0;
        double flow = seconds * (0.8 + 2.6 * surge);
        float bright = (0.35F + 0.35F * s.charge + 0.6F * surge) * alpha;
        float width = shader ? 0.085F : 0.03F;
        double height = (2.55 + 0.6 * surge) * grow;
        double radius = Mth.lerp(surge, 0.78F, 0.5F) * spread;
        double spin = seconds * (0.9 + 3.5 * surge);
        Vec3 apex = feet.add(0, height, 0);
        for (int j = 0; j < THREADS; j++) {
            Vec3[] pts = new Vec3[THREAD_POINTS];
            for (int i = 0; i < THREAD_POINTS; i++) {
                double u = i / (double) (THREAD_POINTS - 1);
                // wound round the body, drawn in to the axis over the head
                double r = radius * (1.0 - 0.15 * u) * (1.0 - smooth(0.62F, 1.0F, (float) u));
                double ang = j * (Math.PI * 2 / THREADS) + spin + u * 5.2;
                pts[i] = feet.add(Math.cos(ang) * r, u * height, Math.sin(ang) * r);
            }
            CastThread.draw(vc, m, cam, pts, width, flow + j * 3.7, 0.55F, 0.88F, 1.0F, bright, 0.12F, 0.0F);
        }
        // the tether: one thread rising straight up from where they meet, much longer once the cast surges
        double tether = (1.6 + 7.0 * surge) * grow * spread;
        Vec3[] up = new Vec3[16];
        for (int i = 0; i < up.length; i++) {
            double u = i / (double) (up.length - 1);
            double wob = 0.04 * Math.sin(u * 9.0 + seconds * 3.0) * (1.0 - u);
            up[i] = apex.add(wob, u * tether, wob * 0.6);
        }
        CastThread.draw(vc, m, cam, up, width * 1.25F, flow * 1.4, 0.62F, 0.9F, 1.0F, bright * 1.1F, 0.0F, 0.55F);
    }

    /** The vanishing: the orb's light bursting into cyan streaks that spiral out and fade, with a flash. */
    private static void drawBurst(VertexConsumer vc, Matrix4f m, Vec3 cam, Burst b, double now) {
        float t = clamp01((now - b.t0) / BURST_TICKS);
        float k = 1.0F - t;
        float eased = 1.0F - k * k;
        float time = (float) now;
        flare(vc, m, cam, b.pos.add(0, 1.0, 0), 3.6 * (0.4 + 0.6 * k), 0.28 * k, k * k * k);
        disc(vc, m, cam, b.pos.add(0, 1.0, 0), 0.6 + 2.2 * eased, 0.4F, 0.85F, 1.0F, 0.35F * k * k);
        float a = 0.8F * (float) Math.pow(k, 1.5);
        for (int r = 0; r < 8; r++) {
            float ang0 = b.spin + r * Mth.PI / 4.0F;
            double el = ((r * 0.618) % 1.0 - 0.5) * 1.4;
            Vec3[] pts = new Vec3[15];
            for (int i = 0; i <= 14; i++) {
                double u = i / 14.0;
                double rad = (0.2 + 2.8 * eased) * (0.2 + 0.8 * u);
                double ang = ang0 + u * 1.8 + t * 1.4;
                pts[i] = b.pos.add(Math.cos(ang) * rad * Math.cos(el), 1.0 + Math.sin(el) * rad, Math.sin(ang) * rad * Math.cos(el));
            }
            CordRenderer.strip(vc, m, cam, pts, 0.05F, 0.35F, 0.85F, 1.0F, a * 0.45F, time, false, false);
            CordRenderer.strip(vc, m, cam, pts, 0.015F, 1.0F, 1.0F, 1.0F, a, time, false, false);
        }
    }

    // ------------------------------------------------------------------ shapes (additive, so dim edges simply vanish)

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p, float r, float g, float b, float a) {
        vc.addVertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).setColor(r, g, b, a);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p0, float a0, Vec3 p1, float a1, Vec3 p2, float a2, Vec3 p3, float a3,
                             float r, float g, float b) {
        vertex(vc, m, cam, p0, r, g, b, a0);
        vertex(vc, m, cam, p1, r, g, b, a1);
        vertex(vc, m, cam, p2, r, g, b, a2);
        vertex(vc, m, cam, p3, r, g, b, a3);
    }

    /** Horizontal, at right angles to the view: the way the camera looks across something standing upright. */
    private static Vec3 across(Vec3 cam, Vec3 at) {
        Vec3 to = cam.subtract(at);
        Vec3 side = new Vec3(-to.z, 0.0, to.x);
        double l = side.length();
        return l < 1.0E-4 ? new Vec3(1, 0, 0) : side.scale(1.0 / l);
    }

    /** A column of light rising from the feet, soft at its sides and fading toward the top. */
    private static void beam(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 base, double height, double halfWidth, float r, float g, float b, float a) {
        if (a <= 0.003F || height <= 0.0) return;
        Vec3 side = across(cam, base).scale(halfWidth);
        int n = 10;
        for (int i = 0; i < n; i++) {
            double t0 = (double) i / n, t1 = (double) (i + 1) / n;
            float a0 = a * profile(t0), a1 = a * profile(t1);
            Vec3 c0 = base.add(0, height * t0, 0), c1 = base.add(0, height * t1, 0);
            quad(vc, m, cam, c0.subtract(side), 0.0F, c0, a0, c1, a1, c1.subtract(side), 0.0F, r, g, b);
            quad(vc, m, cam, c0, a0, c0.add(side), 0.0F, c1.add(side), 0.0F, c1, a1, r, g, b);
        }
    }

    /** A soft round glow facing the camera: bright at the centre, nothing at the rim. */
    private static void disc(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 c, double radius, float r, float g, float b, float a) {
        if (a <= 0.003F || radius <= 0.0) return;
        Vec3 side = across(cam, c);
        Vec3 to = cam.subtract(c);
        Vec3 up = side.cross(to);
        double ul = up.length();
        up = ul < 1.0E-4 ? new Vec3(0, 1, 0) : up.scale(1.0 / ul);
        int n = 20;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            Vec3 p0 = c.add(side.scale(Math.cos(a0) * radius)).add(up.scale(Math.sin(a0) * radius));
            Vec3 p1 = c.add(side.scale(Math.cos(a1) * radius)).add(up.scale(Math.sin(a1) * radius));
            Vec3 h0 = c.add(p0.subtract(c).scale(0.45)), h1 = c.add(p1.subtract(c).scale(0.45));
            quad(vc, m, cam, c, a, c, a, h1, a * 0.35F, h0, a * 0.35F, r, g, b);
            quad(vc, m, cam, h0, a * 0.35F, h1, a * 0.35F, p1, 0.0F, p0, 0.0F, r, g, b);
        }
    }

    private static float profile(double t) {
        double rise = Math.min(1.0, t / 0.06);
        return (float) (rise * Math.pow(1.0 - t, 1.3));
    }

    /** A lens-like flare fanning out sideways: white at the heart, cyan toward the tips, thin and soft at the edges. */
    private static void flare(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 c, double halfWidth, double halfHeight, float a) {
        if (a <= 0.003F || halfWidth <= 0.0) return;
        Vec3 side = across(cam, c);
        int n = 8;
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < n; i++) {
                double t0 = (double) i / n, t1 = (double) (i + 1) / n;
                double h0 = halfHeight * Math.pow(1.0 - t0, 1.6) + 0.004, h1 = halfHeight * Math.pow(1.0 - t1, 1.6) + 0.004;
                float a0 = a * (float) Math.pow(1.0 - t0, 1.3), a1 = a * (float) Math.pow(1.0 - t1, 1.3);
                float g = Mth.lerp((float) t0, 1.0F, 0.86F), r = Mth.lerp((float) t0, 1.0F, 0.6F);
                Vec3 p0 = c.add(side.scale(s * halfWidth * t0)), p1 = c.add(side.scale(s * halfWidth * t1));
                quad(vc, m, cam, p0, a0, p1, a1, p1.add(0, h1, 0), 0.0F, p0.add(0, h0, 0), 0.0F, r, g, 1.0F);
                quad(vc, m, cam, p0.add(0, -h0, 0), 0.0F, p1.add(0, -h1, 0), 0.0F, p1, a1, p0, a0, r, g, 1.0F);
            }
        }
    }

    private ClientCast() {}
}

package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.BlackHoleEntity;
import dev.asterion.astral.Telekinesis;
import net.minecraft.client.Camera;
import dev.asterion.astral.fabric.neoforge.client.settings.AstralKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.neoforge.client.settings.KeyModifier;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Client side of the hole key (a black hole; sneaking, a constellation called down), the light that spirals into a
 * black hole, its jets, arms and lightning, and which hole the screen shader bends the view around.
 */
public final class ClientHoles {
    public static final AstralKey KEY_HOLE = ClientPowers.key("hole", KeyModifier.NONE, GLFW.GLFW_KEY_F4);
    /** Whether your black holes take blocks; the power wheel changes it too. Unset until chosen. */
    public static final AstralKey KEY_BLOCKS = ClientPowers.key("hole_blocks", KeyModifier.NONE, GLFW.GLFW_KEY_UNKNOWN);

    /** The way a hole's disc faces: its jets run along this. */
    private static final java.util.List<BlackHoleEntity> SEEN = new java.util.ArrayList<>();
    private static final float[] GLOW = {0.66F, 0.42F, 1.0F};
    private static BlackHoleEntity lensed;
    private static float seen, seenO;

    private ClientHoles() {}

    static void tick(Minecraft mc, LocalPlayer pl) {
        while (KEY_BLOCKS.consumeClick()) toggleBlocks();
        // below zero: a black hole that leaves blocks alone
        while (Pad.clicked(KEY_HOLE)) {
            if (ClientPowers.sneaks(pl, KEY_HOLE) && !holding) ClientPowers.send(Telekinesis.HOLE, 1.0F);
            else ready(!ready);
        }
        boolean button = mc.options.keyAttack.isDown();
        if (!button) up = true;
        // out of the body the game tells nobody of a click
        else if (up && mc.screen == null && (ready || holding)) press();
        // one that a slow server brought only after we had stopped waiting for it is still yours to let go of
        if (freed > 0) freed--;
        else if (!holding && mine() != null) holding = true;
        if (holding) {
            holdAge++;
            // the button up: off it goes. A screen in the way takes the button from you, so then you take hold of it again first
            if (mc.screen != null) sticky = true;
            else if (!sticky && !button) letGo(true);
            if (holdAge > 30 && mine() == null) holding = false; // not enough focus, or it is gone
        }

        seenO = seen;
        SEEN.clear();
        mine = null;
        BlackHoleEntity best = null;
        double bestScore = 0.0;
        Vec3 eye = pl.getEyePosition();
        for (BlackHoleEntity h : mc.level.getEntitiesOfClass(BlackHoleEntity.class, pl.getBoundingBox().inflate(420.0))) {
            if (h.phase() != h.seenPhase) changed(mc, h);
            if (h.phase() != BlackHoleEntity.HELD) h.sinceThrown++;
            else {
                SEEN.add(h);
                if (h.holder() == pl.getId()) mine = h;
                if (!mc.isPaused()) Spectacle.gathering(mc, h);
                continue; // it winds up no sky yet
            }
            double d = Math.max(1.0, h.position().distanceTo(eye));
            double score = h.size() / d;
            if (score > bestScore) {
                bestScore = score;
                best = h;
            }
            SEEN.add(h);
            if (!mc.isPaused()) dust(mc, h);
        }
        HoleHands.tick(mc, SEEN);
        if (best != lensed) {
            lensed = best;
            seen = seenO = 0.0F;
        }
        if (lensed != null) {
            // bend the view only while the hole is in plain sight
            HitResult hit = mc.level.clip(new ClipContext(eye, lensed.position(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, pl));
            boolean clear = hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(lensed.position()) < lensed.size() * 1.5;
            seen = Mth.clamp(seen + (clear ? 0.15F : -0.15F), 0.0F, 1.0F);
        }
    }

    /** Switched on with its key or the wheel: the attack button then charges one for as long as it is held, and throws it. */
    private static boolean ready;
    /** You are holding one, or have just asked for one; a screen came between; and the button has been up since it last did something. */
    private static boolean holding, sticky, up;
    private static int holdAge;
    /** Ticks left for the server to hear that you let go. */
    private static int freed;
    private static BlackHoleEntity mine;

    static boolean isReady() {
        return ready;
    }

    /** On or off; off, one you still hold goes out. */
    static void ready(boolean on) {
        if (holding && !on) letGo(false);
        ready = on;
        up = false;
        Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("message.asterian_astral.hole." + (on ? "ready" : "away")).withStyle(st -> st.withColor(0xC9B6FF)), false);
    }

    /** The one between your own hands, or null. */
    static BlackHoleEntity mine() {
        return mine == null || mine.isRemoved() || mine.phase() != BlackHoleEntity.HELD ? null : mine;
    }

    private static void letGo(boolean thrown) {
        holding = sticky = false;
        freed = 20;
        ClientPowers.send(Telekinesis.HOLE_THROW, thrown ? 0.0F : -1.0F);
    }

    /** The attack button went down: one begins, one a screen came before is taken hold of again, or one that is open collapses. */
    private static void press() {
        if (!up) return; // still the same press
        up = false;
        sticky = false;
        if (holding) return;
        holding = SEEN.stream().noneMatch(h -> h.holder() == Minecraft.getInstance().player.getId() && !h.isRemoved() && h.phase() != BlackHoleEntity.HELD);
        holdAge = 0;
        ClientPowers.send(Telekinesis.HOLE, AstralConfig.HOLE_BLOCKS.get() ? 0.0F : -1.0F);
    }

    /** The attack button is the hole's while it is switched on; the other lets one you hold go out. */
    static boolean onClick(dev.asterion.astral.fabric.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered e) {
        boolean full = holding || mine() != null;
        if (!full && !(ready && e.isAttack())) return false;
        e.setSwingHand(false);
        e.setCanceled(true);
        if (e.isAttack()) {
            press();
        } else if (holding && e.isUseItem()) letGo(false);
        return true;
    }

    /** It has begun, left the hands, or opened. */
    private static void changed(Minecraft mc, BlackHoleEntity h) {
        int was = h.seenPhase;
        h.seenPhase = h.phase();
        if (h.phase() == BlackHoleEntity.THROWN) {
            h.sinceThrown = 0;
            if (was == BlackHoleEntity.HELD) Spectacle.pushed(h);
        } else if (h.phase() == BlackHoleEntity.OPEN && was == BlackHoleEntity.THROWN) Spectacle.opened(h);
    }

    /** Changes whether your black holes take blocks, for the one that is out now as well, and keeps it for next time. */
    static void toggleBlocks() {
        boolean on = !AstralConfig.HOLE_BLOCKS.get();
        AstralConfig.HOLE_BLOCKS.set(on);
        AstralConfig.HOLE_BLOCKS.save();
        ClientPowers.send(Telekinesis.HOLE_BLOCKS, on ? 1.0F : 0.0F);
        String key = !on ? "off" : AstralConfig.BH_TEAR_BLOCKS.get() ? "on" : "server";
        Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("message.asterian_astral.hole.blocks." + key).withStyle(st -> st.withColor(0xC9B6FF)), false);
    }

    private static void specks(BlackHoleEntity h, float s, RandomSource r) {
        Vec3 axis = h.axis();
        Vec3[] uv = Vfx.basis(axis.x, axis.y, axis.z);
        for (int i = Vfx.n(22); i > 0; i--) {
            float th = r.nextFloat() * Mth.TWO_PI;
            double rad = s * (1.3 + r.nextDouble() * 4.0), lift = (r.nextDouble() - 0.5) * s * 0.9;
            Vec3 out = uv[0].scale(Math.cos(th)).add(uv[1].scale(Math.sin(th))), round = uv[0].scale(-Math.sin(th)).add(uv[1].scale(Math.cos(th)));
            Vec3 at = h.position().add(out.scale(rad)).add(axis.scale(lift));
            double in = 0.07 + r.nextDouble() * 0.07, turn = 0.16 + r.nextDouble() * 0.08;
            Vec3 v = out.scale(in * 1.6).add(round.scale(turn)).add(axis.scale(lift * 0.05));
            boolean hot = r.nextInt(4) == 0;
            GlitterFx.Glint g = GlitterFx.emit(at.x, at.y, at.z, v.x, v.y, v.z, 0.04F + r.nextFloat() * 0.05F, 16 + r.nextInt(16),
                    hot ? 1.0F : 0.8F, hot ? 0.9F : 0.55F, 1.0F, 0.5F).fly(0.985F, 0.0F).wander(0.0F);
            if (i % 2 == 0) g.streak(2.2F).cool(0.45F, 0.25F, 0.9F);
        }
        for (int i = Vfx.n(6); i > 0; i--) {
            double side = r.nextBoolean() ? 1.0 : -1.0, sp = 0.5 + r.nextDouble() * 0.5;
            Vec3 at = h.position().add(axis.scale(side * s * 1.2)).add(r.nextGaussian() * s * 0.15, r.nextGaussian() * s * 0.15, r.nextGaussian() * s * 0.15);
            GlitterFx.emit(at.x, at.y, at.z, axis.x * side * sp, axis.y * side * sp, axis.z * side * sp, 0.04F + r.nextFloat() * 0.04F, 10 + r.nextInt(10), 1.0F, 1.0F, 1.0F, 0.2F)
                    .fly(0.95F, 0.0F).streak(1.6F).cool(0.6F, 0.4F, 1.0F).wander(0.004F);
        }
    }

    /** What happens to blocks now, in a word or two. */
    static Component blocksName() {
        return Component.translatable("wheel.asterian_astral.blocks." + (AstralConfig.HOLE_BLOCKS.get() ? "on" : "off"));
    }

    /** Light pouring round out of a black hole in streaks, glitter caught in its disc, and matter thrown out along its jets. */
    private static void dust(Minecraft mc, BlackHoleEntity h) {
        RandomSource r = mc.level.random;
        float s = h.size();
        if (s < 0.1F) return;
        if (!Lumen.works()) specks(h, s, r);
        Spectacle.drag(h);
        float k = h.phase() == BlackHoleEntity.THROWN ? 0.6F : Mth.clamp(s / h.fullSize(), 0.0F, 1.0F);
        // night falls for it, deeper than any other: it takes the light, and throws back only its own violet
        float dark = Math.min(1.0F, k * 5.0F) * ScreenFx.within(h.getX(), h.getY(), h.getZ(), 110.0 + s * 20.0, 170.0 + s * 60.0);
        ScreenFx.night(dark, dark);
        float flicker = 0.85F + 0.15F * Mth.sin(h.tickCount * 0.9F) + 0.12F * (r.nextFloat() - 0.5F);
        ScreenFx.lamp(h, h.getX(), h.getY(), h.getZ(), s * 16.0F, GLOW, 1.25F * k * flicker, 0.4F);
        ScreenFx.chroma(0.14F * k * ScreenFx.near(h.getX(), h.getY(), h.getZ(), 28.0 + s * 8.0));
        ScreenFx.shake((0.1F + 0.05F * (s - 1.4F)) * k * ScreenFx.near(h.getX(), h.getY(), h.getZ(), 14.0 + s * 9.0));
    }

    /** A hole's jets, the arms of light spiralling out of it, and the lightning at its edge. */
    static void render(com.mojang.blaze3d.vertex.PoseStack ps, Camera cam, float pt) {
        if (SEEN.isEmpty() || Lumen.works()) return;
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vfx.Pen p = new Vfx.Pen(buffers.getBuffer(AstralRenderTypes.CORD), ps.last().pose(), cam);
        for (BlackHoleEntity h : SEEN) {
            if (h.isRemoved()) continue;
            Vec3 axis = HoleHands.axis(h, pt);
            Vec3[] uv = Vfx.basis(axis.x, axis.y, axis.z);
            float s = Mth.lerp(pt, h.sizeO, h.sizeNow);
            if (s < 0.01F) continue;
            float t = h.tickCount + pt, k = h.phase() == BlackHoleEntity.OPEN ? Mth.clamp(s / h.fullSize(), 0.0F, 1.0F) : 1.0F;
            Vec3 c = HoleHands.place(h, pt);
            for (int side = -1; side <= 1; side += 2) {
                double len = s * (8.0 + 1.5 * Math.sin(t * 0.21 + side));
                Vec3 tip = c.add(axis.scale(side * len)), root = c.add(axis.scale(side * s * 0.9));
                Vfx.line(p, root.x, root.y, root.z, tip.x, tip.y, tip.z, s * 0.55F, 0.6F, 0.42F, 1.0F, 0.45F * k, 0.0F);
                Vfx.line(p, root.x, root.y, root.z, tip.x, tip.y, tip.z, s * 0.2F, 0.85F, 0.78F, 1.0F, 0.8F * k, 0.0F);
                Vfx.line(p, root.x, root.y, root.z, tip.x, tip.y, tip.z, s * 0.06F, 1.0F, 1.0F, 1.0F, k, 0.0F);
            }
            for (int arm = 0; arm < 5; arm++) {
                double px = 0, py = 0, pz = 0;
                for (int j = 0; j <= 26; j++) {
                    float f = j / 26.0F;
                    double rad = Mth.lerp(f, s * 7.0F, s * 1.35F), ang = Mth.TWO_PI * arm / 5 - Math.log(rad / s) * 3.2 + t * 0.07;
                    double qx = c.x + (uv[0].x * Math.cos(ang) + uv[1].x * Math.sin(ang)) * rad, qy = c.y + (uv[0].y * Math.cos(ang) + uv[1].y * Math.sin(ang)) * rad,
                            qz = c.z + (uv[0].z * Math.cos(ang) + uv[1].z * Math.sin(ang)) * rad;
                    if (j > 0) {
                        float a = k * Mth.sin(f * Mth.PI) * 0.55F;
                        Vfx.line(p, px, py, pz, qx, qy, qz, s * 0.13F, 0.7F, 0.45F, 1.0F, a * 0.6F, a * 0.6F);
                        Vfx.line(p, px, py, pz, qx, qy, qz, s * 0.035F, 1.0F, 0.95F, 1.0F, a, a);
                    }
                    px = qx;
                    py = qy;
                    pz = qz;
                }
            }
            int beat = (int) (t / 2.0F);
            for (int i = 0; i < 3; i++) {
                float a0 = Vfx.h(beat * 31 + i * 7 + h.getId()) * Mth.TWO_PI, a1 = a0 + 0.6F + Vfx.h(beat * 37 + i) * 1.2F;
                double r0 = s * 1.5, r1 = s * (1.6 + Vfx.h(beat * 41 + i) * 1.8);
                Vfx.lightning(p, c.x + (uv[0].x * Math.cos(a0) + uv[1].x * Math.sin(a0)) * r0, c.y + (uv[0].y * Math.cos(a0) + uv[1].y * Math.sin(a0)) * r0, c.z + (uv[0].z * Math.cos(a0) + uv[1].z * Math.sin(a0)) * r0,
                        c.x + (uv[0].x * Math.cos(a1) + uv[1].x * Math.sin(a1)) * r1, c.y + (uv[0].y * Math.cos(a1) + uv[1].y * Math.sin(a1)) * r1, c.z + (uv[0].z * Math.cos(a1) + uv[1].z * Math.sin(a1)) * r1,
                        s * 0.03F, 0.75F, 0.58F, 1.0F, 0.75F * k, beat * 53 + i, 1);
            }
        }
        buffers.endBatch(AstralRenderTypes.CORD);
    }

    /** Where the hole that winds up the sky is, if there is one. */
    static Vec3 wellAt(float pt) {
        return lensWanted() ? HoleHands.place(lensed, pt) : null;
    }

    static boolean lensWanted() {
        return lensed != null && !lensed.isRemoved();
    }

    /**
     * For the screen shader: where the hole is on screen (0..1), its horizon's radius in screen heights, and how
     * strongly to bend (0 for none).
     */
    static float[] lens(Camera cam, float pt) {
        float[] none = {0.5F, 0.5F, 0.0F, 0.0F};
        if (!lensWanted() || StarTreeScreen.showing() || Lumen.works()) return none;
        Minecraft mc = Minecraft.getInstance();
        Vec3 rel = lensed.getPosition(pt).subtract(cam.getPosition());
        Vector3f f = cam.getLookVector(), u = cam.getUpVector(), l = cam.getLeftVector();
        double z = rel.x * f.x() + rel.y * f.y() + rel.z * f.z();
        if (z < 0.3) return none;
        double x = -(rel.x * l.x() + rel.y * l.y() + rel.z * l.z());
        double y = rel.x * u.x() + rel.y * u.y() + rel.z * u.z();
        double fov = Math.toRadians(mc.options.fov().get()) * AstralFx.fovScale();
        double th = Math.tan(fov * 0.5);
        double aspect = mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight());
        float sx = (float) (0.5 + 0.5 * x / (z * th * aspect));
        float sy = (float) (0.5 + 0.5 * y / (z * th));
        float size = Mth.lerp(pt, lensed.sizeO, lensed.sizeNow);
        float rs = (float) (0.5 * size / (z * th));
        float k = Mth.clamp(size / lensed.fullSize(), 0.0F, 1.0F) * Mth.lerp(pt, seenO, seen);
        return new float[] {sx, sy, rs, k};
    }

    /** The holes there are, this frame: the shadow, its disc and the light that pours out, as large as they have fed. */
    static void frame(float pt, float dt) {
        for (BlackHoleEntity h : SEEN) {
            float s = Mth.lerp(pt, h.sizeO, h.sizeNow);
            if (h.isRemoved() || s < 0.01F) continue;
            Vec3 at = HoleHands.place(h, pt), axis = HoleHands.axis(h, pt);
            if (h.phase() == BlackHoleEntity.HELD) {
                Spectacle.gather(h, at, axis, s, Mth.lerp(pt, h.chargeO, h.chargeNow), pt, dt);
                continue;
            }
            if (h.phase() == BlackHoleEntity.THROWN) {
                Spectacle.flung(h, at, axis, s, Mth.lerp(pt, h.chargeO, h.chargeNow), dt);
                continue;
            }
            float k = Mth.clamp(s / h.fullSize(), 0.0F, 1.0F), near = ScreenFx.within(at.x, at.y, at.z, 30.0 + s * 12.0, 90.0 + s * 50.0);
            Spectacle.hole(at, axis, s, 1.05F * k + 2.5F * (1.0F - k), 6.0F + 6.0F * k, 1.0F * k, 0.42F, 46.0F * k, 46.0F * k, 1.0F + 3.0F * (1.0F - k), Lumen.clock() * 1.3, true, true);
            Lumen.sun(at, 0.30F * k * near, Lumen.HOT);
            Lumen.tint(Lumen.VIOLET, 0.35F * near);
            Lumen.split(0.22F * k * near);
            Motes.spring(at, 16.0 + s * 22.0, 34.0 + s * 16.0, 0.9, Math.max(s, h.widest) * Spectacle.SHADOW, axis);
            Spectacle.feed(at, axis, s, dt * k);
        }
    }

    static void reset() {
        SEEN.clear();
        lensed = mine = null;
        seen = seenO = 0.0F;
        holding = sticky = ready = false;
        HoleHands.reset();
    }
}

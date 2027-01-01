package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.AstralRegistry;
import dev.asterion.astral.Telekinesis;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Camera;
import dev.asterion.astral.fabric.neoforge.client.settings.AstralKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.neoforge.client.event.InputEvent;
import dev.asterion.astral.fabric.neoforge.client.settings.KeyModifier;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * Client side of telekinesis. Every key is a toggle: R turns telekinesis mode on and off (sneak + R charges a burst),
 * N the shield, J flight, U meditation. While the mode is on, the right mouse button grabs and lets go, the scroll wheel pushes
 * and pulls what you hold, the left button throws, and a sneaking right click places a block.
 */
public final class ClientTelekinesis {
    public static final AstralKey KEY_TK = ClientPowers.key("telekinesis", KeyModifier.NONE, GLFW.GLFW_KEY_T);
    public static final AstralKey KEY_SHIELD = ClientPowers.key("shield", KeyModifier.SHIFT, GLFW.GLFW_KEY_F);
    public static final AstralKey KEY_FLIGHT = ClientPowers.key("flight", KeyModifier.SHIFT, GLFW.GLFW_KEY_T);
    public static final AstralKey KEY_TAKE = ClientPowers.key("take", KeyModifier.ALT, GLFW.GLFW_KEY_T);
    public static final AstralKey KEY_MEDITATE = ClientPowers.key("meditate", KeyModifier.NONE, GLFW.GLFW_KEY_U);

    /** A power is being used right now: the screen rim flares fully. */
    private static final int BUSY = Telekinesis.F_SHIELD | Telekinesis.F_GRAB | Telekinesis.F_CHARGING | Telekinesis.F_CAST;
    /** Anything that makes a player crackle with an electric outline. */
    private static final int SHOWN = BUSY | Telekinesis.F_ACTIVE | Telekinesis.F_FLIGHT | Telekinesis.F_GLIDE | Telekinesis.F_ESP;
    private static final Map<UUID, Integer> FLAGS = new ConcurrentHashMap<>();

    private static float focus = Telekinesis.MAX_FOCUS, cap = Telekinesis.MAX_FOCUS, progress;
    private static int level = 1;
    private static int localFlags;
    /** The first word from the server since joining: it still knows which powers were on when you left. */
    private static boolean joined;
    private static int blocks;
    private static float bodyThreat;
    private static boolean fireQueued, lastUseDown, lastAttackDown;
    /** The hotbar slot from before, while something is held with a controller; -1 otherwise. */
    private static int heldSlot = -1;
    private static int fireCooldown, chargeTicks;

    // ------------------------------------------------------------------ state

    public static void handleState(AstralNetwork.TkStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.flags() == 0) FLAGS.remove(p.player());
        else FLAGS.put(p.player(), p.flags());
        if ((p.flags() & (Telekinesis.F_FLIGHT | Telekinesis.F_GLIDE)) != 0) ModelCompat.installPoses();
        if ((p.flags() & SHOWN) != 0) AstralRegistry.CLIENT_POWER.add(p.player());
        else AstralRegistry.CLIENT_POWER.remove(p.player());
        if ((p.flags() & Telekinesis.F_GLIDE) != 0) AstralRegistry.CLIENT_GLIDING.add(p.player());
        else AstralRegistry.CLIENT_GLIDING.remove(p.player());
        if (mc.player != null && p.player().equals(mc.player.getUUID())) {
            focus = p.focus();
            if (p.level() > 0) {
                cap = Math.max(1, p.cap());
                level = p.level();
                progress = p.progress();
            }
            localFlags = p.flags();
            if (!joined) {
                joined = true;
                if ((localFlags & Telekinesis.F_ESP) != 0) ClientEsp.resume();
            }
            blocks = p.blocks();
            bodyThreat = p.threat();
        }
    }

    static int flags(UUID id) {
        Integer f = FLAGS.get(id);
        return f == null ? 0 : f;
    }

    static int localFlags() {
        return localFlags;
    }

    static boolean active() {
        return (localFlags & Telekinesis.F_ACTIVE) != 0;
    }

    /** The attack button throws right now, instead of hitting. */
    static boolean takesAttack() {
        return active() && (blocks > 0 || (localFlags & Telekinesis.F_GRAB) != 0);
    }

    static float focus() {
        return focus;
    }

    static float cap() {
        return cap;
    }

    /** The local player's astral skill level (from the server). */
    public static int level() {
        return level;
    }

    static float progress() {
        return progress;
    }

    static boolean meditating() {
        return (localFlags & Telekinesis.F_MEDITATE) != 0;
    }

    static int blocks() {
        return blocks;
    }

    static float bodyThreat() {
        return bodyThreat;
    }

    static boolean showFocus() {
        return focus < cap - 0.5F || (localFlags & (BUSY | Telekinesis.F_ACTIVE | Telekinesis.F_MEDITATE)) != 0 || blocks > 0;
    }

    static float chargeProgress(float pt) {
        return (localFlags & Telekinesis.F_CHARGING) != 0 ? Math.min(1.0F, (chargeTicks + pt) / Telekinesis.CHARGE_TICKS) : 0.0F;
    }

    /** How strongly the local player is using a power: full while one is busy, a faint rim while the mode is merely on. */
    static float powerLevel() {
        if ((localFlags & BUSY) != 0) return 1.0F;
        if ((localFlags & Telekinesis.F_ACTIVE) != 0) return 0.45F;
        if ((localFlags & (Telekinesis.F_FLIGHT | Telekinesis.F_GLIDE)) != 0) return 0.3F;
        return 0.0F;
    }

    static void reset() {
        FLAGS.clear();
        AstralRegistry.CLIENT_POWER.clear();
        AstralRegistry.CLIENT_GLIDING.clear();
        focus = cap = Telekinesis.MAX_FOCUS;
        level = 1;
        progress = 0;
        localFlags = blocks = 0;
        bodyThreat = 0;
        fireQueued = lastUseDown = lastAttackDown = joined = false;
        fireCooldown = chargeTicks = 0;
        TkFlight.reset();
    }

    private static void send(int action, float value) {
        AstralNetwork.sendToServer(new AstralNetwork.TkPayload(action, value));
    }

    // ------------------------------------------------------------------ keys

    static void tick(Minecraft mc, LocalPlayer pl) {
        boolean inGame = mc.screen == null;
        while (Pad.clicked(KEY_TK)) {
            if (inGame) send(ClientPowers.sneaks(pl, KEY_TK) ? Telekinesis.CHARGE : Telekinesis.MODE, 0);
        }
        while (Pad.clicked(KEY_SHIELD)) {
            if (inGame) send(Telekinesis.SHIELD, 0);
        }
        while (Pad.clicked(KEY_TAKE)) {
            if (inGame) send(Telekinesis.TAKE, 0);
        }
        while (Pad.clicked(KEY_MEDITATE)) {
            if (inGame) send(Telekinesis.MEDITATE, 0);
        }
        while (Pad.clicked(KEY_FLIGHT)) {
            if (!inGame) continue;
            if ((localFlags & Telekinesis.F_FLIGHT) == 0) TkFlight.requestLift();
            send(Telekinesis.FLIGHT, 0);
        }
        if ((localFlags & Telekinesis.F_CHARGING) != 0) chargeTicks++;
        else chargeTicks = 0;

        // a click throws at once; holding the attack button keeps throwing while blocks orbit
        if (fireCooldown > 0) fireCooldown--;
        boolean holding = (localFlags & Telekinesis.F_GRAB) != 0;
        boolean wantFire = fireQueued || (active() && blocks > 0 && !holding && inGame && !Pad.triggersTaken() && mc.options.keyAttack.isDown());
        if (wantFire && (blocks > 0 || holding) && fireCooldown == 0) {
            send(Telekinesis.THROW, 0);
            fireCooldown = 5;
            pl.swing(InteractionHand.MAIN_HAND);
        }
        fireQueued = false;
        shoulders(pl, holding && inGame && Pad.active());
        effects(mc);
    }

    /** A controller has no wheel: while something is held, the buttons that change the slot push it away or draw it closer. */
    private static void shoulders(LocalPlayer pl, boolean on) {
        int now = pl.getInventory().selected;
        if (!on || Pad.shouldersTaken()) {
            heldSlot = -1;
            return;
        }
        if (heldSlot >= 0 && now != heldSlot) {
            int step = Math.floorMod(now - heldSlot, 9);
            if (step == 1 || step == 8) {
                send(Telekinesis.DISTANCE, step == 1 ? 1.0F : -1.0F);
                pl.getInventory().selected = heldSlot;
                return;
            }
        }
        heldSlot = now;
    }

    /** End of the client tick: remember the mouse buttons, so a button held down counts as one press. */
    static void endTick(Minecraft mc) {
        lastUseDown = mc.options.keyUse.isDown();
        lastAttackDown = mc.options.keyAttack.isDown();
    }

    /** While telekinesis mode is on, the mouse buttons are the mind's. Answers whether it took the click. */
    static boolean onClick(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        if (pl == null || !active()) return false;
        boolean holding = (localFlags & Telekinesis.F_GRAB) != 0;
        if (e.isAttack()) {
            if (blocks == 0 && !holding) return false; // nothing to throw: punch and mine as usual
            if (!lastAttackDown) {
                fireQueued = true;
                lastAttackDown = true;
            }
            e.setSwingHand(false);
            e.setCanceled(true);
            return true;
        }
        if (e.isUseItem()) {
            e.setSwingHand(false);
            e.setCanceled(true);
            if (lastUseDown) return true; // the button is still down from the last press
            lastUseDown = true;
            if (pl.isShiftKeyDown()) {
                if ((localFlags & Telekinesis.F_HOLD_BLOCK) != 0 || blocks > 0) send(Telekinesis.PLACE, 0);
            } else {
                send(Telekinesis.GRAB, 0);
            }
            pl.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        return false;
    }

    /** While holding something, the scroll wheel pushes it away or draws it closer. */
    static void onScroll(InputEvent.MouseScrollingEvent e) {
        if ((localFlags & Telekinesis.F_GRAB) == 0 || Minecraft.getInstance().screen != null) return;
        double d = e.getScrollDeltaY();
        if (d == 0) return;
        send(Telekinesis.DISTANCE, d > 0 ? 1.0F : -1.0F);
        e.setCanceled(true);
    }

    // ------------------------------------------------------------------ effects

    private static void effects(Minecraft mc) {
        if (mc.level == null || mc.isPaused() || FLAGS.isEmpty()) return;
        RandomSource r = mc.level.random;
        for (Map.Entry<UUID, Integer> en : FLAGS.entrySet()) {
            Player p = mc.level.getPlayerByUUID(en.getKey());
            if (p == null) continue;
            int f = en.getValue();
            boolean firstPerson = p == mc.player && mc.options.getCameraType().isFirstPerson();
            if (TkFlight.isFlying(p) && r.nextInt(2) == 0) {
                GlitterFx.spawn(p.getX() + (r.nextDouble() - 0.5) * 0.6, p.getY() + 0.1, p.getZ() + (r.nextDouble() - 0.5) * 0.6, 0, -0.04, 0,
                        0.035F, 20 + r.nextInt(12), 0.75F, 0.6F, 1.0F, 0.3F);
            }
            if ((f & Telekinesis.F_MEDITATE) != 0 && r.nextInt(3) == 0) {
                // meditating: motes of light drift up and in around the seated body
                double a = r.nextDouble() * Math.PI * 2, rad = 0.7 + r.nextDouble() * 0.9;
                GlitterFx.spawn(p.getX() + Math.cos(a) * rad, p.getY() + 0.05 + r.nextDouble() * 0.3, p.getZ() + Math.sin(a) * rad,
                        -Math.cos(a) * 0.012, 0.025 + r.nextDouble() * 0.02, -Math.sin(a) * 0.012, 0.035F, 30 + r.nextInt(16), 0.72F, 0.62F, 1.0F, 0.5F);
            }
            if ((f & Telekinesis.F_CHARGING) != 0 && !firstPerson) {
                double a = r.nextDouble() * Math.PI * 2;
                // charging: glitter streams in from all around toward the caster
                GlitterFx.spawn(p.getX() + Math.cos(a) * 2.5, p.getY() + 0.2, p.getZ() + Math.sin(a) * 2.5,
                        -Math.cos(a) * 0.11 - Math.sin(a) * 0.04, 0.05, -Math.sin(a) * 0.11 + Math.cos(a) * 0.04, 0.04F, 24, 0.7F, 0.6F, 1.0F, 0.6F);
            }
        }
    }

    /** A rippling, fresnel-lit bubble around every player holding up a shield. */
    static void renderShields(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || FLAGS.isEmpty() || Lumen.works()) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = null;
        Matrix4f m = ps.last().pose();
        Vec3 camPos = cam.getPosition();
        float time = (mc.level.getGameTime() % 24000L) + pt;
        for (Map.Entry<UUID, Integer> en : FLAGS.entrySet()) {
            if ((en.getValue() & Telekinesis.F_SHIELD) == 0) continue;
            Player p = mc.level.getPlayerByUUID(en.getKey());
            if (p == null) continue;
            if (vc == null) vc = buffers.getBuffer(AstralRenderTypes.CORD);
            Vec3 c = p.getPosition(pt).add(0, p.getBbHeight() * 0.5, 0);
            sphere(vc, m, c, camPos, 1.45F, time);
        }
        if (vc != null) buffers.endBatch(AstralRenderTypes.CORD);
    }

    /** What a player's mind is doing (bits of {@link Telekinesis}). */
    static int flags(Player p) {
        return FLAGS.getOrDefault(p.getUUID(), 0);
    }

    private static void sphere(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 cam, float radius, float time) {
        final int lat = 12, lon = 24;
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI * i / lat, t1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = Math.PI * 2 * j / lon, p1 = Math.PI * 2 * (j + 1) / lon;
                shieldVertex(vc, m, c, cam, radius, t0, p0, time);
                shieldVertex(vc, m, c, cam, radius, t1, p0, time);
                shieldVertex(vc, m, c, cam, radius, t1, p1, time);
                shieldVertex(vc, m, c, cam, radius, t0, p1, time);
            }
        }
    }

    private static void shieldVertex(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 cam, float radius, double theta, double phi, float time) {
        double nx = Math.sin(theta) * Math.cos(phi), ny = Math.cos(theta), nz = Math.sin(theta) * Math.sin(phi);
        double x = c.x + nx * radius, y = c.y + ny * radius, z = c.z + nz * radius;
        double tx = cam.x - x, ty = cam.y - y, tz = cam.z - z;
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        float facing = tl < 1.0E-4 ? 1.0F : (float) Math.abs((nx * tx + ny * ty + nz * tz) / tl);
        float fres = 1.0F - facing;
        float bands = (float) Math.pow(Math.max(0.0, Math.sin(ny * 9.0 - time * 0.15)), 6.0);
        float hex = (float) Math.pow(Math.max(0.0, Math.sin(phi * 12.0 + time * 0.05) * Math.sin(theta * 10.0)), 10.0);
        float a = Mth.clamp(0.03F + 0.35F * fres * fres * fres + 0.07F * bands + 0.08F * hex, 0.0F, 0.6F);
        vertex(vc, m, new Vec3(x - cam.x, y - cam.y, z - cam.z), 0.55F, 0.72F, 1.0F, a);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 p, float r, float g, float b, float a) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);
    }

    private ClientTelekinesis() {}
}

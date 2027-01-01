package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.Pocket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The astral pocket as its owner sees it: a realm drawn over the world on this screen only, while the spirit stays
 * where it is. The keys that would walk fly the eye about the realm instead; kept items drift in it, weightless, and
 * knock against each other and the wall. Left click pushes the item you look at, right click draws it home.
 */
public final class ClientPocket {
    private static final double SIZE = 0.55, HIT = 0.5, DRAG = 0.992;
    private static final int FADE = 10;

    private static final class Entry {
        int id, count;
        ItemStack stack = ItemStack.EMPTY;
        Vec3 pos = Vec3.ZERO, posO = Vec3.ZERO, vel = Vec3.ZERO;
        float spin, spinO, spinRate = 1.0F, yaw;
    }

    /** A stack on its way home: only a picture, the server has already moved the item. */
    private static final class Ghost {
        ItemStack stack;
        Vec3 pos, posO;
        int age;
    }

    private static final Map<Integer, Entry> ENTRIES = new HashMap<>();
    private static final List<Ghost> GHOSTS = new ArrayList<>();
    private static boolean inside, wantInside;
    private static int cover, coverO;
    private static Vec3 cam = Vec3.ZERO, camO = Vec3.ZERO, camVel = Vec3.ZERO, sentCam = Vec3.ZERO;
    /** How fast the eye flies in here, in blocks a tick; there is no boost. */
    private static final float PACE = 0.3F;
    private static int camBrake;
    /** The view's lean: sideways drift (+ left), rise, both -1 to 1, and how fast the view turns. */
    private static float lean, leanO, rise, riseO, turn, turnO;
    private static Entry aimed;
    private static int ticks;
    private static CameraType savedView;

    /** The realm is someone's dream, not your own pocket: shared, and empty but for the dreamers. */
    private static boolean dream;

    private static final class Dreamer {
        String name = "";
        Vec3 pos, posO, to;
        float yaw, yawO, yawTo, pitch, pitchO, pitchTo;
        net.minecraft.client.player.RemotePlayer figure;
    }

    private static final Map<java.util.UUID, Dreamer> DREAMERS = new HashMap<>();

    private ClientPocket() {}

    /** Sharing a dream, the sleeper's own or as their visitor. */
    static boolean dreaming() {
        return dream && inside;
    }

    /** Who is in the dream with you, and where they float; or that it is over. */
    public static void handleDream(AstralNetwork.DreamPayload msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (!msg.inside()) {
            if (dream) wantInside = false;
            return;
        }
        boolean fresh = !dream || !wantInside;
        if (fresh) {
            dream = true;
            open(mc);
            if (mc.screen instanceof net.minecraft.client.gui.screens.InBedChatScreen) mc.setScreen(null);
        }
        java.util.Set<java.util.UUID> here = new java.util.HashSet<>();
        for (AstralNetwork.Dreamer d : msg.who()) {
            Vec3 at = new Vec3(d.x(), d.y(), d.z());
            if (d.id().equals(mc.player.getUUID())) {
                if (fresh) {
                    cam = camO = sentCam = at;
                    mc.player.setYRot(d.yaw());
                    mc.player.setXRot(d.pitch());
                    mc.player.yRotO = d.yaw();
                    mc.player.xRotO = d.pitch();
                }
                continue;
            }
            here.add(d.id());
            Dreamer o = DREAMERS.get(d.id());
            if (o == null) {
                o = new Dreamer();
                o.pos = o.posO = at;
                o.yaw = o.yawO = d.yaw();
                o.pitch = o.pitchO = d.pitch();
                net.minecraft.client.multiplayer.PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(d.id());
                o.figure = new net.minecraft.client.player.RemotePlayer(mc.level, info != null ? info.getProfile() : new com.mojang.authlib.GameProfile(d.id(), d.name()));
                DREAMERS.put(d.id(), o);
            }
            o.name = d.name();
            o.to = at;
            o.yawTo = d.yaw();
            o.pitchTo = d.pitch();
        }
        DREAMERS.keySet().retainAll(here);
    }

    /** Into the realm, whichever it is: the view closes over the world. */
    private static void open(Minecraft mc) {
        if (!inside) {
            savedView = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        inside = wantInside = true;
        cam = camO = camVel = sentCam = Vec3.ZERO;
        camBrake = 0;
        lean = leanO = rise = riseO = turn = turnO = 0.0F;
        ENTRIES.clear();
        GHOSTS.clear();
        DREAMERS.clear();
    }

    /** In the realm (or still fading out of it): the world's controls belong to the realm. */
    public static boolean inside() {
        return inside;
    }

    /** 0..1: how far the realm has closed over the world. */
    static float presence() {
        return inside ? cover / (float) FADE : 0.0F;
    }

    // ------------------------------------------------------------------ from the server

    public static void handleSync(AstralNetwork.PocketSyncPayload msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        boolean fresh = msg.inside() && (!wantInside || dream);
        if (!msg.inside()) {
            if (!dream) wantInside = false; // the fade out (tick) clears the rest
            return;
        }
        if (fresh) {
            dream = false;
            open(mc);
        }
        Map<Integer, Entry> seen = new HashMap<>();
        for (CompoundTag t : msg.entries()) {
            int id = t.getInt("id");
            Entry e = ENTRIES.get(id);
            if (e == null) {
                e = new Entry();
                e.id = id;
                e.pos = e.posO = new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z"));
                e.yaw = (id * 137.5F) % 360.0F;
                // a new arrival (not one of those already here when you came in) is thrown out ahead of you
                if (!fresh) e.vel = mc.player.getLookAngle().scale(0.3);
            }
            e.stack = Pocket.loadStack(mc.level.registryAccess(), t.getCompound("Item"));
            e.count = t.getInt("Count");
            seen.put(id, e);
        }
        ENTRIES.clear();
        ENTRIES.putAll(seen);
        if (aimed != null && !ENTRIES.containsKey(aimed.id)) aimed = null;
    }

    /** The pocket key while projected: in, or (leaving everything where it now floats) back out. */
    static void pressKey() {
        if (wantInside) {
            for (Entry e : ENTRIES.values()) AstralNetwork.sendToServer(new AstralNetwork.PocketPayload(Pocket.LAYOUT, e.id, e.pos.x, e.pos.y, e.pos.z));
        }
        ClientAstral.send(AstralNetwork.POCKET);
    }

    // ------------------------------------------------------------------ every tick

    static void tick(Minecraft mc, LocalPlayer pl) {
        coverO = cover;
        if (!inside) return;
        if (wantInside && !ClientAstral.isLocalAstral() && !(dream && pl.isSleeping())) wantInside = false; // projection ended (or the sleeper woke): the server lets go too
        cover = Mth.clamp(cover + (wantInside ? 1 : -1), 0, FADE);
        if (!wantInside && cover == 0) {
            leaveNow(mc);
            return;
        }
        ticks++;
        pl.setDeltaMovement(Vec3.ZERO);
        pl.setSprinting(false);
        // other powers wait until you are back in the world
        swallow(ClientAstral.KEY_PLANE);
        swallow(ClientTelekinesis.KEY_TK);
        swallow(ClientTelekinesis.KEY_SHIELD);
        swallow(ClientTelekinesis.KEY_FLIGHT);
        swallow(ClientTeleport.KEY_TELEPORT);
        swallow(ClientTeleport.KEY_MODE);
        swallow(ClientEsp.KEY_ESP);
        swallow(ClientHoles.KEY_HOLE);
        swallow(ClientHoles.KEY_BLOCKS);
        swallow(TkFlight.KEY_EFFECTS);
        for (net.minecraft.client.KeyMapping k : ClientPowers.KEYS) swallow(k);

        // the eye flies as you do by telekinesis, with the same momentum, but slowly and without the boost
        camO = cam;
        Options o = mc.options;
        boolean in = mc.screen == null && wantInside;
        float fwd = in ? Steering.forward(pl, o) : 0;
        float strafe = in ? Steering.strafe(pl, o) : 0;
        float up = in ? Steering.rise(pl, o) : 0;
        float yaw = pl.getYRot() * Mth.DEG_TO_RAD;
        Vec3 want = pl.getLookAngle().scale(fwd).add(new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw)).scale(strafe)).add(0, up, 0);
        double len = want.length();
        if (len > 1.0) want = want.scale(1.0 / len);
        want = want.scale(PACE);
        camBrake = want.dot(camVel) < 0.0 ? camBrake + 1 : 0;
        camVel = TkFlight.steer(camVel, want, len < 0.01, false, camBrake);
        if (camVel.lengthSqr() < 1.0E-6) camVel = Vec3.ZERO;
        cam = cam.add(camVel);
        // and the view leans with it
        leanO = lean;
        riseO = rise;
        turnO = turn;
        lean += ((float) (camVel.x * Mth.cos(yaw) + camVel.z * Mth.sin(yaw)) / PACE - lean) * 0.25F;
        rise += ((float) camVel.y / PACE - rise) * 0.25F;
        turn += (Mth.wrapDegrees(pl.getYRot() - pl.yRotO) - turn) * 0.2F;
        double lim = Pocket.ROOM - 1.0;
        if (cam.length() > lim) {
            Vec3 n = cam.normalize();
            cam = n.scale(lim);
            double vn = camVel.dot(n);
            if (vn > 0) camVel = camVel.subtract(n.scale(vn));
        }
        if (dream) {
            if (ticks % 2 == 0) {
                int look = (Math.round(pl.getYRot() * 256.0F / 360.0F) & 255) << 8 | Math.round(pl.getXRot() * 256.0F / 360.0F) & 255;
                AstralNetwork.sendToServer(new AstralNetwork.PocketPayload(Pocket.CAMERA, look, cam.x, cam.y, cam.z));
            }
            for (Dreamer d : DREAMERS.values()) {
                d.posO = d.pos;
                d.yawO = d.yaw;
                d.pitchO = d.pitch;
                d.pos = d.pos.lerp(d.to, 0.4);
                d.yaw += Mth.wrapDegrees(d.yawTo - d.yaw) * 0.4F;
                d.pitch += (d.pitchTo - d.pitch) * 0.4F;
            }
        } else if (ticks % 5 == 0 && cam.distanceToSqr(sentCam) > 0.01) {
            sentCam = cam;
            AstralNetwork.sendToServer(new AstralNetwork.PocketPayload(Pocket.CAMERA, 0, cam.x, cam.y, cam.z));
        }

        drift();
        for (Iterator<Ghost> it = GHOSTS.iterator(); it.hasNext(); ) {
            Ghost g = it.next();
            g.posO = g.pos;
            Vec3 to = cam.add(0, -0.35, 0).subtract(g.pos);
            g.age++;
            if (to.length() < 0.5 || g.age > 40) {
                it.remove();
                continue;
            }
            g.pos = g.pos.add(to.scale(Math.min(1.0, 0.12 + g.age * 0.04)));
        }
        aimed = aim(pl.getLookAngle());
    }

    private static void swallow(net.minecraft.client.KeyMapping k) {
        while (Pad.clicked(k)) { }
    }

    /** Weightless drift: kept momentum, a soft wall, and items that knock each other aside. */
    private static void drift() {
        List<Entry> all = new ArrayList<>(ENTRIES.values());
        for (Entry e : all) {
            e.posO = e.pos;
            for (Entry o : all) {
                if (o == e) continue;
                Vec3 d = e.pos.subtract(o.pos);
                double dist = d.length();
                if (dist >= SIZE) continue;
                Vec3 n = dist < 1.0E-4 ? new Vec3(Math.sin(e.id), Math.cos(e.id * 1.7), Math.sin(e.id * 0.3)).normalize() : d.scale(1.0 / dist);
                e.pos = e.pos.add(n.scale((SIZE - dist) * 0.5));
                double rel = e.vel.subtract(o.vel).dot(n);
                if (rel < 0) e.vel = e.vel.subtract(n.scale(rel * 0.9));
            }
            // the eye, too, nudges what it drifts into
            Vec3 dc = e.pos.subtract(cam);
            double dcl = dc.length();
            if (dcl < 0.7 && dcl > 1.0E-4) e.vel = e.vel.add(dc.scale(0.05 / dcl)).add(camVel.scale(0.3));
        }
        for (Entry e : all) {
            if (e.vel.lengthSqr() > 2.56) e.vel = e.vel.normalize().scale(1.6);
            e.pos = e.pos.add(e.vel);
            double lim = Pocket.ROOM - SIZE, d = e.pos.length();
            if (d > lim) {
                Vec3 n = e.pos.scale(1.0 / d);
                e.pos = n.scale(lim);
                double vn = e.vel.dot(n);
                if (vn > 0) {
                    e.vel = e.vel.subtract(n.scale(vn * 1.7));
                    if (vn > 0.08) Minecraft.getInstance().player.playSound(SoundEvents.AMETHYST_BLOCK_STEP, (float) Math.min(1.0, vn * 2.0), 1.4F);
                }
            }
            e.vel = e.vel.scale(DRAG);
            e.spinO = e.spin;
            e.spinRate += ((float) (1.0 + e.vel.length() * 30.0) - e.spinRate) * 0.08F;
            e.spin += e.spinRate;
        }
    }

    /** The item nearest along the line of sight from the eye, within reach. */
    private static Entry aim(Vec3 look) {
        Entry best = null;
        double bestT = 24.0;
        for (Entry e : ENTRIES.values()) {
            Vec3 d = e.pos.subtract(cam);
            double t = d.dot(look);
            if (t < 0.2 || t > bestT) continue;
            double miss = d.subtract(look.scale(t)).length();
            if (miss < HIT) {
                best = e;
                bestT = t;
            }
        }
        return best;
    }

    private static void leaveNow(Minecraft mc) {
        inside = dream = false;
        DREAMERS.clear();
        cover = coverO = 0;
        ENTRIES.clear();
        GHOSTS.clear();
        aimed = null;
        if (savedView != null) mc.options.setCameraType(savedView);
        savedView = null;
    }

    static void reset() {
        inside = wantInside = dream = false;
        DREAMERS.clear();
        cover = coverO = 0;
        ENTRIES.clear();
        GHOSTS.clear();
        aimed = null;
        savedView = null;
    }

    // ------------------------------------------------------------------ input

    /** Walking keys move the eye in the realm, not the spirit in the world. */
    static void onInput(Input input) {
        if (!inside) return;
        input.forwardImpulse = 0;
        input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    /** Mouse buttons in the realm: left pushes, right draws home; nothing reaches the world. */
    static boolean onClick(dev.asterion.astral.fabric.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered e) {
        if (!inside) return false;
        e.setCanceled(true);
        e.setSwingHand(false);
        Minecraft mc = Minecraft.getInstance();
        if (aimed == null || mc.player == null || !wantInside) return true;
        Vec3 look = mc.player.getLookAngle();
        if (e.isAttack()) {
            aimed.vel = aimed.vel.add(look.scale(0.9));
            aimed.spinRate += 25.0F;
            mc.player.playSound(SoundEvents.AMETHYST_BLOCK_HIT, 0.8F, 1.2F + mc.level.random.nextFloat() * 0.3F);
        } else if (e.isUseItem()) {
            Ghost g = new Ghost();
            g.stack = aimed.stack;
            g.pos = g.posO = aimed.pos;
            GHOSTS.add(g);
            mc.player.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.5F, 1.9F);
            AstralNetwork.sendToServer(new AstralNetwork.PocketPayload(Pocket.WITHDRAW, aimed.id, 0, 0, 0));
        }
        return true;
    }

    /** While in the realm only the crosshair, chat and the kept item's tooltip are drawn. */
    static boolean hidesLayer(String id) {
        if (!inside) return false;
        String path = id.substring(id.indexOf(':') + 1);
        return !(path.equals("crosshair") || path.equals("chat") || path.equals("chat_panel") || path.equals("subtitle_overlay")
                || path.equals("subtitles") || path.equals("pocket_tooltip"));
    }

    // ------------------------------------------------------------------ drawing

    /**
     * Drawn once the world is finished, a shader pack's own passes and grading included: drawn any earlier, a pack takes
     * the realm's stars for part of its scene, swaps their shaders for its own and tones the whole sky down to grey.
     */
    static void renderLast(PoseStack ps, Matrix4f view, Camera camera, float pt) {
        if (!inside) return;
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        org.joml.Matrix4fStack mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(view);
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        try {
            render(ps, camera, pt);
        } finally {
            mv.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
    }

    private static final float[] SWAY = new float[3];

    /** Camera offsets in degrees (yaw, pitch, roll), as in telekinetic flight. */
    static float[] cameraSway(float pt) {
        float side = Mth.clamp(Mth.lerp(pt, leanO, lean), -1.0F, 1.0F), up = Mth.clamp(Mth.lerp(pt, riseO, rise), -1.0F, 1.0F);
        SWAY[0] = -side * 1.5F;
        SWAY[1] = -up * 2.0F;
        SWAY[2] = -side * 4.0F + TkFlight.cameraBank(Mth.lerp(pt, turnO, turn), (float) Math.min(1.0, camVel.length() / PACE));
        return SWAY;
    }

    /** 0..1: how much of the view the realm covers. */
    static float covering(float pt) {
        return inside ? Mth.clamp(Mth.lerp(pt, coverO, cover) / FADE, 0.0F, 1.0F) : 0.0F;
    }

    /** The realm's sky, its wall and the kept items, over all of the world. */
    private static void render(PoseStack ps, Camera camera, float pt) {
        if (!inside) return;
        Minecraft mc = Minecraft.getInstance();
        float a = Mth.clamp(Mth.lerp(pt, coverO, cover) / FADE, 0.0F, 1.0F);
        if (a <= 0.0F || mc.level == null) return;
        a = a * a * (3 - 2 * a);
        Vec3 eye = camO.lerp(cam, pt);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f m = ps.last().pose();
        Vector3f look = camera.getLookVector(), left = camera.getLeftVector(), up = camera.getUpVector();
        if (dream) {
            // a sleeper's camera still lies in the bed: go by where they look
            Vector3f[] axes = axes(mc.player.getViewYRot(pt), mc.player.getViewXRot(pt));
            look = axes[0];
            left = axes[1];
            up = axes[2];
        }
        coverWorld(buffers);
        float time = mc.level.getGameTime() + pt;
        PocketSky.backdrop(ps, time, a);
        VertexConsumer vc;
        PocketSky.render(ps, eye, time, a, left, up);
        if (dream && a > 0.5F) drawDreamers(mc, ps, buffers, eye, look, left, up, time, pt);

        if (a > 0.5F && !dream) {
            // each kept item glows, so you can find it across the realm: a halo about it, and the item lit from within
            List<Vector3f> glowAt = new ArrayList<>();
            List<float[]> glowLook = new ArrayList<>();
            for (Entry e : ENTRIES.values()) {
                Vec3 p = e.posO.lerp(e.pos, pt).subtract(eye);
                glowAt.add(new Vector3f((float) p.x, (float) p.y, (float) p.z));
                glowLook.add(new float[] {e == aimed ? 0.75F : 0.55F, e == aimed ? 1.0F : 0.75F, (e.id * 0.37F) % 1.0F});
            }
            PocketSky.halos(ps, glowAt, glowLook, time, left, up);
            for (Entry e : ENTRIES.values()) {
                Vec3 p = e.posO.lerp(e.pos, pt).subtract(eye);
                float s = e == aimed ? 1.4F : 1.1F;
                float spin = e.yaw + Mth.lerp(pt, e.spinO, e.spin);
                drawItem(mc, ps, buffers, e.stack, p, spin, time + e.id * 31.0F, s, e.id);
                float lit = e == aimed ? 0.75F : 0.45F;
                drawItem(mc, ps, GhostBuffers.itemWash(buffers, 0.45F * lit, 0.5F * lit, 1.0F * lit, 1.0F), e.stack, p, spin, time + e.id * 31.0F, s, e.id);
            }
            for (Ghost g : GHOSTS) {
                Vec3 p = g.posO.lerp(g.pos, pt).subtract(eye);
                drawItem(mc, ps, buffers, g.stack, p, (g.age + pt) * 18.0F, time, 1.1F * Math.max(0.2F, 1.0F - g.age / 12.0F), 0);
            }
            buffers.endBatch();
        }
        if (a >= 0.999F) {
            // nothing of the world (clouds, rain) may draw over the realm after this
            vc = buffers.getBuffer(AstralRenderTypes.DEPTH_CAP);
            Vector3f f = look, l = left, u = up;
            float d = 0.07F, w = 2.0F;
            cap(vc, m, f.x() * d + l.x() * w + u.x() * w, f.y() * d + l.y() * w + u.y() * w, f.z() * d + l.z() * w + u.z() * w);
            cap(vc, m, f.x() * d - l.x() * w + u.x() * w, f.y() * d - l.y() * w + u.y() * w, f.z() * d - l.z() * w + u.z() * w);
            cap(vc, m, f.x() * d - l.x() * w - u.x() * w, f.y() * d - l.y() * w - u.y() * w, f.z() * d - l.z() * w - u.z() * w);
            cap(vc, m, f.x() * d + l.x() * w - u.x() * w, f.y() * d + l.y() * w - u.y() * w, f.z() * d + l.z() * w - u.z() * w);
            buffers.endBatch(AstralRenderTypes.DEPTH_CAP);
        }
    }

    /** Which way is forward, left and up for a view turned this way. */
    static Vector3f[] axes(float yaw, float pitch) {
        float y = yaw * Mth.DEG_TO_RAD, p = pitch * Mth.DEG_TO_RAD;
        Vector3f look = new Vector3f(-Mth.sin(y) * Mth.cos(p), -Mth.sin(p), Mth.cos(y) * Mth.cos(p));
        Vector3f left = new Vector3f(Mth.cos(y), 0.0F, Mth.sin(y));
        Vector3f up = new Vector3f(look).cross(left);
        return new Vector3f[] {look, left, up};
    }

    /**
     * Before a backdrop goes over the world. It covers the world and sets the depth for everything drawn on it; the
     * world's own depth goes first, or the cave walls round your real body would hide the realm's stars and items.
     * (A "no depth test" render type cannot do it: with the test off, OpenGL writes no depth either.)
     */
    static void coverWorld(MultiBufferSource.BufferSource buffers) {
        buffers.endBatch(); // whatever the world still had waiting goes down first, under the realm
        // a shader pack leaves depth writing switched off, and then neither the clear nor the sky would touch the world's
        // depth; off and on again, so it takes even where the game's own note of the setting is out of date
        com.mojang.blaze3d.systems.RenderSystem.depthMask(false);
        com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.colorMask(true, true, true, true);
        com.mojang.blaze3d.systems.RenderSystem.clearDepth(1.0);
        com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    /** The others in the dream: glowing spirits with their names over them. */
    private static void drawDreamers(Minecraft mc, PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 eye, Vector3f look, Vector3f left, Vector3f up, float time, float pt) {
        for (Dreamer d : DREAMERS.values()) {
            Vec3 at = d.posO.lerp(d.pos, pt).subtract(eye);
            float yaw = Mth.rotLerp(pt, d.yawO, d.yaw), pitch = Mth.lerp(pt, d.pitchO, d.pitch);
            float bob = 0.06F * Mth.sin(time * 0.07F + d.name.length());
            net.minecraft.client.player.RemotePlayer p = d.figure;
            p.tickCount = mc.player.tickCount;
            p.setYRot(yaw);
            p.setXRot(pitch);
            p.yRotO = p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = yaw;
            p.xRotO = pitch;
            ps.pushPose();
            ps.translate(at.x, at.y - 1.62 + bob, at.z);
            GhostRenderer.drawFigure(mc, p, yaw, pt, ps, buffers, 0.85F, 0.5F);
            ps.popPose();
            // the name, turned to face you
            Matrix4f m = new Matrix4f(ps.last().pose()).translate((float) at.x, (float) at.y + 0.55F + bob, (float) at.z)
                    .mul(new Matrix4f(-left.x(), -left.y(), -left.z(), 0.0F, -up.x(), -up.y(), -up.z(), 0.0F, look.x(), look.y(), look.z(), 0.0F, 0.0F, 0.0F, 0.0F, 1.0F))
                    .scale(0.025F);
            mc.font.drawInBatch(d.name, -mc.font.width(d.name) / 2.0F, 0.0F, 0xFFD9CCFF, false, m, buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0x40100820, LightTexture.FULL_BRIGHT);
        }
        buffers.endBatch();
    }

    private static void drawItem(Minecraft mc, PoseStack ps, MultiBufferSource buffers, ItemStack stack, Vec3 p, float spin, float t, float s, int seed) {
        if (stack.isEmpty()) return;
        ps.pushPose();
        ps.translate(p.x, p.y, p.z);
        ps.mulPose(Axis.YP.rotationDegrees(spin));
        ps.mulPose(Axis.XP.rotationDegrees(Mth.sin(t * 0.021F) * 35.0F));
        ps.mulPose(Axis.ZP.rotationDegrees(Mth.cos(t * 0.017F) * 25.0F));
        ps.scale(s, s, s);
        ps.translate(0.0F, -0.125F, 0.0F);
        mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, seed);
        ps.popPose();
    }

    private static void cap(VertexConsumer vc, Matrix4f m, float x, float y, float z) {
        vc.addVertex(m, x, y, z).setColor(0.0F, 0.0F, 0.0F, 1.0F);
    }

    /**
     * The realm's HUD: the kept item under the crosshair (its tooltip beside the crosshair, and what the buttons do
     * with it), and a slim strip along the bottom showing hotbar slots 1 to 9 (the vanilla hotbar is hidden in here,
     * but the slots still switch with the number keys and the wheel).
     */
    public static void renderHud(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!inside || mc.options.hideGui || mc.screen != null || mc.player == null) return;
        float a = Mth.clamp(cover / (float) FADE, 0.0F, 1.0F);
        if (a > 0.05F && !dream) renderSlots(g, mc, a);
        if (aimed == null || aimed.stack.isEmpty()) return;
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        // the item's own tooltip to the right of the crosshair (tooltip mods style it as usual), the buttons to the left
        g.renderTooltip(mc.font, aimed.stack, cx - 2, cy + 2);
        Component hint = Component.translatable("hud.asterian_astral.pocket.hint", mc.options.keyAttack.getTranslatedKeyMessage(), mc.options.keyUse.getTranslatedKeyMessage())
                .withStyle(ChatFormatting.ITALIC);
        g.drawString(mc.font, hint, cx - 10 - mc.font.width(hint), cy - 4, 0xC9B6FF);
        if (aimed.count > 1) {
            Component n = Component.literal("\u00d7" + aimed.count);
            g.drawString(mc.font, n, cx - 10 - mc.font.width(n), cy + 7, 0xFFFFFF);
        }
    }

    /** Hotbar slots 1 to 9 as small glassy cells, the selected one lit and raised, each with its number. */
    private static void renderSlots(GuiGraphics g, Minecraft mc, float a) {
        LocalPlayer pl = mc.player;
        int cell = 20, gap = 3, n = 9;
        int w = n * cell + (n - 1) * gap;
        int x0 = (g.guiWidth() - w) / 2, y0 = g.guiHeight() - cell - 8;
        int sel = pl.getInventory().selected;
        int al = (int) (a * 255.0F) << 24;
        for (int i = 0; i < n; i++) {
            int x = x0 + i * (cell + gap), y = y0 - (i == sel ? 3 : 0);
            boolean on = i == sel;
            // body, then a 1px rim: violet when selected, a faint blue otherwise
            g.fill(x, y, x + cell, y + cell, ((int) (a * (on ? 0x90 : 0x60)) << 24) | (on ? 0x2A1C4A : 0x0E0C1E));
            int rim = ((int) (a * (on ? 0xF0 : 0x70)) << 24) | (on ? 0xC9B6FF : 0x6E7FD0);
            g.fill(x, y, x + cell, y + 1, rim);
            g.fill(x, y + cell - 1, x + cell, y + cell, rim);
            g.fill(x, y + 1, x + 1, y + cell - 1, rim);
            g.fill(x + cell - 1, y + 1, x + cell, y + cell - 1, rim);
            ItemStack st = pl.getInventory().getItem(i);
            if (!st.isEmpty()) {
                g.renderItem(st, x + 2, y + 2);
                g.renderItemDecorations(mc.font, st, x + 2, y + 2);
            }
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            g.pose().scale(0.5F, 0.5F, 1.0F);
            g.drawString(mc.font, String.valueOf(i + 1), (x + 2) * 2, (y + 1) * 2, al | (on ? 0xFFFFFF : 0x9AA6E0), false);
            g.pose().popPose();
        }
        // the selected item's name above the strip, as the vanilla hotbar does
        ItemStack st = pl.getInventory().getItem(sel);
        if (!st.isEmpty()) {
            Component name = st.getHoverName();
            g.drawString(mc.font, name, (g.guiWidth() - mc.font.width(name)) / 2, y0 - 15, al | 0xE6DEFF);
        }
    }
}

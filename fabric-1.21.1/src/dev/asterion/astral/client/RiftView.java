package dev.asterion.astral.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.RiftEntity;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * What lies beyond a rift gate, seen through it. Before the world is drawn, it is drawn once more for each gate in
 * view, by a camera that stands to the far gate as yours does to this one, and kept as a picture; the gate then shows
 * the part of that picture it covers on the screen (see {@link RiftRenderer}). Gates seen in the picture itself stay
 * plain, and so does one whose other half is in another world or on ground your game does not have (see {@link FarLand}).
 */
public final class RiftView {
    /** Gates that show the far side at once, the nearest first; and how far off they still do. */
    private static final int LIVE = 2;
    private static final double REACH = 48.0;
    private static final long FADE_NANOS = 350_000_000L, IDLE_NANOS = 60_000_000_000L;

    private static final class Slot {
        RiftEntity gate;
        TextureTarget picture;
        boolean fresh;
        long since, used;
    }

    private static final Slot[] SLOTS = new Slot[LIVE];
    /** Gates the last frame drew: only those can be worth looking through. */
    private static final List<RiftEntity> SEEN = new ArrayList<>();
    private static boolean failed, culling, cullingWas;
    private static Boolean sodium;

    /** The gate being looked through while its picture is drawn; the eye beyond it and how far that is turned. */
    private static RiftEntity through;
    private static Vec3 eye = Vec3.ZERO, farMid = Vec3.ZERO, farNormal = Vec3.ZERO;
    private static float turn;
    /** Your own camera this frame: its angles as the game sets them, and as they stand once every sway is added. */
    private static float baseYaw, basePitch, baseRoll, viewYaw, viewPitch, viewRoll;
    private static final Matrix4f VIEW = new Matrix4f();

    static {
        for (int i = 0; i < LIVE; i++) SLOTS[i] = new Slot();
    }

    // ------------------------------------------------------------------ before the world is drawn

    /** At the start of the world's render; again draws the whole of it once more. */
    public static void before(GameRenderer gr, float pt, Runnable again) {
        if (through != null) return;
        Minecraft mc = Minecraft.getInstance();
        for (Slot s : SLOTS) s.fresh = false;
        FarLand.tidy(mc.level);
        List<RiftEntity> gates = SEEN.isEmpty() ? List.of() : new ArrayList<>(SEEN);
        SEEN.clear();
        boolean pack = BodyAura.shaderPack();
        if (!gates.isEmpty() && wanted(mc, pack)) {
            Entity viewer = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
            Camera cam = gr.getMainCamera(); // it is set up again when the world is really drawn
            cam.setup(mc.level, viewer, !mc.options.getCameraType().isFirstPerson(), mc.options.getCameraType().isMirrored(), pt);
            Vec3 at = cam.getPosition();
            aim(gr, cam, pt);
            for (RiftEntity g : gates) if (g.joined() && g.level() == mc.level && g.distanceToSqr(at) < 64.0 * 64.0) FarLand.ask(mc.level, g);
            gates.removeIf(g -> !visible(mc, g, at));
            gates.sort(Comparator.comparingDouble(g -> g.distanceToSqr(at)));
            for (int i = 0; i < Math.min(LIVE, gates.size()) && !failed; i++) look(mc, gr, gates.get(i), at, pack, again);
        }
        boolean any = false;
        long now = System.nanoTime();
        for (Slot s : SLOTS) {
            any |= s.fresh;
            if (s.picture != null && now - s.used > IDLE_NANOS) {
                s.picture.destroyBuffers();
                s.picture = null;
                s.gate = null;
            }
        }
        if (Packs.held() && now - Packs.used > IDLE_NANOS) Packs.release();
        // the plain renderer works out what is hidden from one spot at a time: with two eyes it has to do without
        if (culling && !any) {
            mc.smartCull = cullingWas;
            culling = false;
        }
    }

    private static void aim(GameRenderer gr, Camera cam, float pt) {
        baseYaw = viewYaw = cam.getYRot();
        basePitch = viewPitch = cam.getXRot();
        baseRoll = viewRoll = dev.asterion.astral.fabric.Turned.roll(cam);
    }

    private static boolean wanted(Minecraft mc, boolean pack) {
        return !failed && mc.level != null && mc.player != null && AstralConfig.RIFT_VIEW.get() && AstralRenderTypes.riftViewShader != null
                && (!pack || AstralConfig.RIFT_VIEW_SHADERS.get() && Packs.available())
                && !ClientPocket.inside() && !StarTreeScreen.showing() && !ClientTeleport.viewRaised();
    }

    private static boolean visible(Minecraft mc, RiftEntity g, Vec3 at) {
        Vec3 far = g.farMiddle();
        if (g.isRemoved() || g.level() != mc.level || far == null || !g.joined() || g.openNow < 0.05F) return false;
        Vec3 mid = g.middle(), n = RiftEntity.normal(g.facing());
        if (mid.distanceToSqr(at) > REACH * REACH || Math.abs(at.subtract(mid).dot(n)) < 0.03) return false;
        if (!mc.level.getChunkSource().hasChunk(Mth.floor(far.x) >> 4, Mth.floor(far.z) >> 4)) return false;
        double reach = (mc.options.getEffectiveRenderDistance() + 1) * 16.0, dx = far.x - mc.player.getX(), dz = far.z - mc.player.getZ();
        // beyond your own land there is what the server sends of it, if it does
        if (dx * dx + dz * dz > reach * reach && !(FarLand.available() && FarLand.ready(mc.level, far))) return false;
        // some of it can be seen from here
        Vec3 side = new Vec3(n.z, 0, -n.x);
        Vec3 off = n.scale(Math.signum(at.subtract(mid).dot(n)) * 0.05);
        for (int i = 0; i < 5; i++) {
            Vec3 p = mid.add(off).add(side.scale(i == 1 ? 0.8 : i == 2 ? -0.8 : 0.0)).add(0, i == 3 ? 1.2 : i == 4 ? -1.2 : 0.0, 0);
            if (clear(mc.level, at, p, mc.player)) return true;
        }
        return false;
    }

    private static boolean clear(ClientLevel level, Vec3 from, Vec3 to, Entity e) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e)).getType() == HitResult.Type.MISS;
    }

    private static void look(Minecraft mc, GameRenderer gr, RiftEntity g, Vec3 at, boolean pack, Runnable again) {
        Slot slot = slot(g);
        RenderTarget main = mc.getMainRenderTarget();
        if (slot.picture == null || slot.picture.width != main.width || slot.picture.height != main.height) {
            if (slot.picture != null) slot.picture.destroyBuffers();
            slot.picture = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            slot.picture.setFilterMode(GL11.GL_LINEAR);
            slot.since = 0L;
        }
        Vec3 rel = at.subtract(g.middle());
        boolean front = rel.dot(RiftEntity.normal(g.facing())) > 0.0;
        turn = g.farFacing() - g.facing() + (front ? 180.0F : 0.0F);
        farMid = g.farMiddle();
        farNormal = RiftEntity.normal(g.farFacing());
        eye = farMid.add(rel.yRot(-turn * Mth.DEG_TO_RAD));
        VIEW.rotationZ(viewRoll * Mth.DEG_TO_RAD).rotateX(viewPitch * Mth.DEG_TO_RAD).rotateY((viewYaw + turn + 180.0F) * Mth.DEG_TO_RAD);
        if (!sodium() && !culling) {
            cullingWas = mc.smartCull;
            culling = true;
            mc.smartCull = false;
        }
        through = g;
        if (pack) Packs.enter();
        gr.setRenderHand(false);
        gr.setRenderBlockOutline(false);
        try {
            again.run();
            keep(main, slot.picture);
            long now = System.nanoTime();
            // it fades in when the gate has not been looked through for a moment
            if (slot.since == 0L || now - slot.used > FADE_NANOS) slot.since = now;
            slot.used = now;
            slot.fresh = true;
        } catch (RuntimeException ex) {
            failed = true;
            AstralProjection.LOG.warn("The far side of a rift could not be drawn; rifts show deep space instead", ex);
        } finally {
            gr.setRenderHand(true);
            gr.setRenderBlockOutline(true);
            if (pack) Packs.leave();
            through = null;
            clean(main);
        }
    }

    /**
     * Hands the main target back as a new frame finds it. The world clears its depth itself, but only if depth may be written,
     * and a shader pack can leave that off: the far side's depth would then hide the ground on this side.
     */
    private static void clean(RenderTarget main) {
        main.bindWrite(true);
        GlStateManager._disableScissorTest();
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._depthMask(true);
        GlStateManager._clearDepth(1.0);
        GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
    }

    private static Slot slot(RiftEntity g) {
        for (Slot s : SLOTS) if (s.gate == g) return s;
        Slot best = null;
        for (Slot s : SLOTS) if (!s.fresh && (best == null || s.used < best.used)) best = s;
        best.gate = g;
        best.since = 0L;
        return best;
    }

    private static void keep(RenderTarget from, RenderTarget to) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
        GL30.glBlitFramebuffer(0, 0, from.width, from.height, 0, 0, to.width, to.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, from.frameBufferId);
    }

    private static boolean sodium() {
        if (sodium == null) {
            sodium = false;
            for (String c : new String[] {"net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer",
                    "org.embeddedt.embeddium.impl.render.EmbeddiumWorldRenderer"}) {
                try {
                    Class.forName(c, false, RiftView.class.getClassLoader());
                    sodium = true;
                } catch (ClassNotFoundException | LinkageError ignored) {
                }
            }
        }
        return sodium;
    }

    // ------------------------------------------------------------------ while a picture is drawn

    /** The far side of a gate is being drawn right now. */
    public static boolean active() {
        return through != null;
    }

    public static Vec3 eye() {
        return eye;
    }

    public static float yaw() {
        return baseYaw + turn;
    }

    public static float pitch() {
        return basePitch;
    }

    public static float roll() {
        return baseRoll;
    }

    /** The gate looked out of is not in its own picture. */
    static boolean hides(RiftEntity e) {
        return through != null && e.middle().distanceToSqr(farMid) < 0.01;
    }

    /**
     * Tilts the projection's near plane into the far gate, so what stands between the eye beyond and that gate (the wall
     * it hangs on, say) is cut away. The rest of the picture stays exactly where it was.
     */
    public static void clip(Matrix4f projection) {
        if (through == null) return;
        // the gate's plane, seen from the eye: points past it are kept
        Vector4f plane = new Vector4f((float) farNormal.x, 0.0F, (float) farNormal.z, (float) eye.subtract(farMid).dot(farNormal) + 0.02F);
        new Matrix4f(VIEW).invert().transpose().transform(plane);
        Matrix4f back = new Matrix4f(projection).invert();
        Vector4f seen = new Matrix4f(back).transpose().transform(new Vector4f(plane));
        Vector4f corner = back.transform(new Vector4f(Math.signum(seen.x), Math.signum(seen.y), 1.0F, 1.0F));
        float d = plane.dot(corner);
        if (Math.abs(d) < 1.0E-6F) return;
        plane.mul(2.0F / d);
        projection.m02(plane.x - projection.m03()).m12(plane.y - projection.m13()).m22(plane.z - projection.m23()).m32(plane.w - projection.m33());
    }

    /** What is looked for in the world need only fill the gate's place on the screen. */
    public static Matrix4f crop(Matrix4f projection) {
        if (through == null) return projection;
        Matrix4f all = new Matrix4f(projection).mul(VIEW);
        Vec3 side = new Vec3(farNormal.z, 0, -farNormal.x);
        float x0 = 1, x1 = -1, y0 = 1, y1 = -1;
        for (int i = 0; i < 4; i++) {
            Vec3 c = farMid.add(side.scale(((i & 1) == 0 ? 1.15 : -1.15) * RiftEntity.HALF_W)).add(0, ((i & 2) == 0 ? 1.15 : -1.15) * RiftEntity.HALF_H, 0).subtract(eye);
            Vector4f p = all.transform(new Vector4f((float) c.x, (float) c.y, (float) c.z, 1.0F));
            if (p.w < 0.1F) return projection; // right in front of it: the gate may be all there is to see
            x0 = Math.min(x0, p.x / p.w);
            x1 = Math.max(x1, p.x / p.w);
            y0 = Math.min(y0, p.y / p.w);
            y1 = Math.max(y1, p.y / p.w);
        }
        // room for the view's bobbing; and the middle of the view is always kept, for the game backs its frustum away along
        // it until the eye's surroundings fit inside, and would never be done if they could not
        x0 = Mth.clamp(Math.min(x0, 0.0F) - 0.15F, -1.2F, -0.15F);
        x1 = Mth.clamp(Math.max(x1, 0.0F) + 0.15F, 0.15F, 1.2F);
        y0 = Mth.clamp(Math.min(y0, 0.0F) - 0.15F, -1.2F, -0.15F);
        y1 = Mth.clamp(Math.max(y1, 0.0F) + 0.15F, 0.15F, 1.2F);
        float cx = (x0 + x1) * 0.5F, cy = (y0 + y1) * 0.5F, hx = (x1 - x0) * 0.5F, hy = (y1 - y0) * 0.5F;
        return new Matrix4f().scaling(1.0F / hx, 1.0F / hy, 1.0F).translate(-cx, -cy, 0.0F).mul(projection);
    }

    // ------------------------------------------------------------------ showing it

    /** A gate was drawn: it may be looked through from the next frame on. */
    static void seen(RiftEntity e) {
        if (through == null && BodyAura.lights() && !SEEN.contains(e)) SEEN.add(e); // casting a shadow is not being seen
    }

    /** 0..1: how clearly a gate shows its far side this frame. */
    static float shown(RiftEntity e) {
        if (through != null) return 0.0F;
        for (Slot s : SLOTS) if (s.fresh && s.gate == e) return Mth.clamp((System.nanoTime() - s.since) / (float) FADE_NANOS, 0.0F, 1.0F);
        return 0.0F;
    }

    static int picture(RiftEntity e) {
        for (Slot s : SLOTS) if (s.fresh && s.gate == e) return s.picture.getColorTextureId();
        return 0;
    }

    /** With a shader pack the picture, finished as it is, goes over the finished world. */
    static void renderLast(PoseStack ps, Matrix4f view, Camera cam, float pt) {
        if (through != null || !BodyAura.shaderPack()) return;
        boolean any = false;
        for (Slot s : SLOTS) any |= s.fresh;
        if (!any) return;
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        org.joml.Matrix4fStack mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(view);
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        try {
            draw(ps, cam, pt);
        } finally {
            mv.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
    }

    private static void draw(PoseStack ps, Camera cam, float pt) {
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        for (Slot s : SLOTS) {
            if (!s.fresh || s.gate == null) continue;
            Vec3 d = s.gate.middle().subtract(cam.getPosition());
            ps.pushPose();
            ps.translate(d.x, d.y, d.z);
            ps.mulPose(Axis.YP.rotationDegrees(-s.gate.facing()));
            float side = d.dot(RiftEntity.normal(s.gate.facing())) < 0.0 ? 1.0F : -1.0F;
            RiftRenderer.window(s.gate, pt, ps.last().pose(), buffers, 0.05F * side, false);
            ps.popPose();
        }
    }

    // ------------------------------------------------------------------ shader packs

    /**
     * A shader pack carries much from one frame to the next (its last picture, shadows, exposure), which two eyes taking
     * turns would smear into each other. So the far side gets a pipeline of its own: Iris keeps one per world, and while
     * the far side is drawn its shelf holds ours in place of the world's.
     */
    private static final class Packs {
        private static final Map<Object, Object> MAIN = new HashMap<>(), OURS = new HashMap<>();
        private static Method manager;
        private static Field shelf;
        private static boolean looked;
        private static Object known;
        private static Map<Object, Object> open;
        static long used;

        static boolean available() {
            if (!looked) {
                looked = true;
                for (String root : new String[] {"net.irisshaders.iris.", "net.coderbot.iris."}) {
                    try {
                        manager = Class.forName(root + "Iris").getMethod("getPipelineManager");
                        shelf = Class.forName(root + "pipeline.PipelineManager").getDeclaredField("pipelinesPerDimension");
                        shelf.setAccessible(true);
                        break;
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                        manager = null;
                        shelf = null;
                    }
                }
            }
            return shelf != null;
        }

        @SuppressWarnings("unchecked")
        static void enter() {
            try {
                Map<Object, Object> map = (Map<Object, Object>) shelf.get(manager.invoke(null));
                // the pack was reloaded or the world changed: ours belongs to what is gone
                if (known != null && !map.containsValue(known)) release();
                known = map.isEmpty() ? null : map.values().iterator().next();
                MAIN.clear();
                MAIN.putAll(map);
                map.clear();
                map.putAll(OURS);
                open = map;
                used = System.nanoTime();
            } catch (ReflectiveOperationException | RuntimeException ex) {
                open = null;
                shelf = null;
                AstralProjection.LOG.warn("Could not give the far side of rifts a shader pipeline of its own", ex);
            }
        }

        static void leave() {
            if (open == null) return;
            OURS.clear();
            OURS.putAll(open);
            open.clear();
            open.putAll(MAIN);
            MAIN.clear();
            open = null;
        }

        static boolean held() {
            return !OURS.isEmpty();
        }

        static void release() {
            for (Object p : OURS.values()) {
                try {
                    for (int i = 0; i < 16; i++) {
                        GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0 + i);
                        GlStateManager._bindTexture(0);
                    }
                    GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
                    for (Class<?> t : p.getClass().getInterfaces()) {
                        Method m;
                        try {
                            m = t.getMethod("destroy");
                        } catch (NoSuchMethodException none) {
                            continue;
                        }
                        m.invoke(p);
                        break;
                    }
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    AstralProjection.LOG.warn("Could not free the far side's shader pipeline", ex);
                }
            }
            OURS.clear();
        }
    }

    private RiftView() {}
}

package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.Powers;
import dev.asterion.astral.SkillTree;
import dev.asterion.astral.SkillTree.Path;
import dev.asterion.astral.SkillTree.Star;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * The constellation tree: the pocket realm's sky, with the four paths hung in it as great constellations, one each way
 * you can turn. Drag, or use WASD or the arrow keys, to look around; click a star to light it. The sky is drawn over the
 * world ({@link #renderSky}); the names and the hints are the screen itself.
 */
final class StarTreeScreen extends Screen {
    /** How high over the horizon each constellation's middle hangs, in degrees. */
    private static final float HEIGHT = 14.0F, FAR = 90.0F;
    /** Each path's colour. */
    private static final float[][] COLOURS = {{1.0F, 0.5F, 0.62F}, {0.55F, 0.75F, 1.0F}, {0.72F, 0.5F, 1.0F}, {0.6F, 1.0F, 0.88F}};

    private static float yaw, pitch;
    private static final float[] FLASH = new float[Star.values().length];
    private static final Vector3f[] AT = new Vector3f[Star.values().length];

    private float yawTo, pitchTo;
    private boolean pressed, dragging;
    private double dragged;
    private Star hover;
    private long resetAsked;
    private long last = System.nanoTime();
    private static long opened;

    StarTreeScreen(LocalPlayer pl) {
        super(Component.translatable("screen.asterian_astral.stars"));
        // open on the path nearest to where you look
        yaw = yawTo = Mth.wrapDegrees(pl.getYRot());
        pitch = Mth.clamp(pl.getXRot(), -60.0F, 60.0F);
        yawTo = Math.round(yaw / 90.0F) * 90.0F;
        pitchTo = -HEIGHT;
        opened = System.nanoTime();
        java.util.Arrays.fill(FLASH, 0.0F);
    }

    static boolean showing() {
        return Minecraft.getInstance().screen instanceof StarTreeScreen;
    }

    static float yaw() {
        return yaw;
    }

    static float pitch() {
        return pitch;
    }

    /** The server's word on which stars are lit: the new ones flash. */
    static void changed(long before, long now) {
        for (Star s : Star.values()) if (!SkillTree.lit(before, s) && SkillTree.lit(now, s)) FLASH[s.ordinal()] = 1.0F;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ the sky

    /** Which way a star lies: its constellation's quarter of the sky, and its own place in it. */
    private static Vector3f dir(Star s) {
        Vector3f v = AT[s.ordinal()];
        if (v == null) {
            Vector3f[] ax = ClientPocket.axes(s.path.ordinal() * 90.0F, -HEIGHT);
            v = new Vector3f(ax[0]).add(new Vector3f(ax[1]).mul(-(float) Math.tan(Math.toRadians(s.x))))
                    .add(new Vector3f(ax[2]).mul((float) Math.tan(Math.toRadians(s.y)))).normalize();
            AT[s.ordinal()] = v;
        }
        return v;
    }

    private static boolean ready(Star s) {
        long lit = SkillTree.clientLit;
        return !SkillTree.lit(lit, s) && (s.parent == null || SkillTree.lit(lit, s.parent)) && SkillTree.points(lit, ClientTelekinesis.level()) >= s.cost;
    }

    /** After all of the world: the sky over it. */
    static void renderSky(PoseStack ps, Matrix4f view, Camera camera, float pt) {
        if (!showing()) return;
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        org.joml.Matrix4fStack mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(view);
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        try {
            draw(ps, pt);
        } finally {
            mv.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
    }

    private static void draw(PoseStack ps, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float time = mc.level.getGameTime() + pt;
        float in = Mth.clamp((System.nanoTime() - opened) / 3.5E8F, 0.0F, 1.0F);
        in = in * in * (3 - 2 * in);
        ClientPocket.coverWorld(buffers);
        PocketSky.backdrop(ps, time, in);
        PocketSky.sky(ps, time, in * 0.75F, 0.12F);
        if (in < 0.3F) return;

        Matrix4f m = ps.last().pose();
        Vector3f[] ax = ClientPocket.axes(yaw, pitch);
        long lit = SkillTree.clientLit;
        Star over = ((StarTreeScreen) mc.screen).hover;
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);
        for (Star s : Star.values()) {
            if (s.parent == null) continue;
            boolean on = SkillTree.lit(lit, s), half = SkillTree.lit(lit, s.parent);
            float[] c = COLOURS[s.path.ordinal()];
            Vector3f a = new Vector3f(dir(s.parent)).mul(FAR), b = new Vector3f(dir(s)).mul(FAR);
            // stop short of the stars themselves
            Vector3f d = new Vector3f(b).sub(a).normalize().mul(2.2F);
            a.add(d);
            b.sub(d);
            float k = in * (on ? 0.95F : half ? 0.4F + 0.12F * Mth.sin(time * 0.1F) : 0.16F);
            PocketSky.line(vc, m, a, b, on ? 0.5F : 0.3F, c[0], c[1], c[2], k * 0.3F);
            PocketSky.line(vc, m, a, b, on ? 0.14F : 0.09F, Mth.lerp(0.4F, c[0], 1.0F), Mth.lerp(0.4F, c[1], 1.0F), Mth.lerp(0.4F, c[2], 1.0F), k);
        }
        buffers.endBatch(AstralRenderTypes.CORD);

        RenderType type = PocketSky.starType();
        vc = buffers.getBuffer(type);
        for (Star s : Star.values()) {
            int i = s.ordinal();
            boolean on = SkillTree.lit(lit, s), can = ready(s);
            float[] c = COLOURS[s.path.ordinal()];
            Vector3f p = new Vector3f(dir(s)).mul(FAR);
            float tw = 0.85F + 0.15F * Mth.sin(time * 0.09F + i * 1.7F), big = (0.85F + 0.18F * s.cost) * (s == over ? 1.25F : 1.0F);
            float flash = FLASH[i];
            if (on) {
                PocketSky.quad(vc, m, p, ax[1], ax[2], 4.6F * big * tw, 0.0F, 0.5F, c[0], c[1], c[2], 0.75F * in);
                PocketSky.quad(vc, m, p, ax[1], ax[2], 1.7F * big, 0.0F, 0.5F, 1.0F, 1.0F, 1.0F, in);
                PocketSky.quad(vc, m, p, ax[1], ax[2], 6.0F * big * tw, 0.5F, 1.0F, Mth.lerp(0.5F, c[0], 1.0F), Mth.lerp(0.5F, c[1], 1.0F), Mth.lerp(0.5F, c[2], 1.0F), in);
            } else {
                float k = can ? 0.55F + 0.3F * Mth.sin(time * 0.14F) : 0.28F;
                PocketSky.quad(vc, m, p, ax[1], ax[2], 2.6F * big, 0.0F, 0.5F, c[0], c[1], c[2], k * in);
                PocketSky.quad(vc, m, p, ax[1], ax[2], 1.0F * big, 0.0F, 0.5F, 0.9F, 0.9F, 1.0F, k * in);
                if (can || s == over) PocketSky.quad(vc, m, p, ax[1], ax[2], 3.4F * big * tw, 0.5F, 1.0F, c[0], c[1], c[2], k * in);
            }
            if (flash > 0.0F) {
                float r = 1.0F - flash;
                PocketSky.quad(vc, m, p, ax[1], ax[2], 6.0F + 26.0F * r, 0.0F, 0.5F, c[0], c[1], c[2], flash * 0.8F);
                PocketSky.quad(vc, m, p, ax[1], ax[2], 10.0F + 20.0F * flash, 0.5F, 1.0F, 1.0F, 1.0F, 1.0F, flash);
            }
        }
        buffers.endBatch(type);
    }

    // ------------------------------------------------------------------ the screen

    /** Where a direction falls on the screen: x, y, or null when it is behind or far off to the side. */
    private float[] project(Vector3f d) {
        Vector3f[] ax = ClientPocket.axes(yaw, pitch);
        float z = d.dot(ax[0]);
        if (z < 0.15F) return null;
        double t = Math.tan(Math.toRadians(ClientTeleport.lastFov()) / 2.0), aspect = width / (double) height;
        float x = (float) (width / 2.0 * (1.0 - d.dot(ax[1]) / z / (t * aspect))), y = (float) (height / 2.0 * (1.0 - d.dot(ax[2]) / z / t));
        return new float[] {x, y};
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - last) / 1.0E9F);
        last = now;
        turn(dt);
        for (int i = 0; i < FLASH.length; i++) FLASH[i] = Math.max(0.0F, FLASH[i] - dt * 0.9F);

        hover = null;
        float best = 15.0F * 15.0F;
        for (Star s : Star.values()) {
            float[] p = project(dir(s));
            if (p == null) continue;
            float d = (p[0] - mx) * (p[0] - mx) + (p[1] - my) * (p[1] - my);
            if (d < best) {
                best = d;
                hover = s;
            }
        }
        for (Star s : Star.values()) {
            float[] p = project(dir(s));
            if (p == null || p[0] < -80 || p[0] > width + 80) continue;
            Component name = Component.translatable("star.asterian_astral." + s.key());
            boolean on = SkillTree.lit(SkillTree.clientLit, s);
            g.drawString(font, name, Math.round(p[0] - font.width(name) / 2.0F), Math.round(p[1]) + 13, on ? 0xFFF2ECFF : ready(s) ? 0xFFC4B4E8 : 0xFF7F749C, true);
        }
        for (Path path : Path.values()) {
            Vector3f[] ax = ClientPocket.axes(path.ordinal() * 90.0F, -HEIGHT - 24.0F);
            float[] p = project(ax[0]);
            if (p == null) continue;
            Component name = Component.translatable("path.asterian_astral." + path.name().toLowerCase(java.util.Locale.ROOT));
            float[] c = COLOURS[path.ordinal()];
            int col = 0xFF000000 | (int) (c[0] * 255) << 16 | (int) (c[1] * 255) << 8 | (int) (c[2] * 255);
            g.pose().pushPose();
            g.pose().translate(p[0], p[1], 0.0F);
            g.pose().scale(1.5F, 1.5F, 1.0F);
            g.drawString(font, name, -font.width(name) / 2, -4, col, true);
            g.pose().popPose();
        }

        int points = SkillTree.points(SkillTree.clientLit, ClientTelekinesis.level());
        centred(g, Component.translatable("screen.asterian_astral.stars.points", ClientTelekinesis.level(), points), 10, 0xFFE8E0FF);
        centred(g, Component.translatable("screen.asterian_astral.stars.hint"), height - 18, 0xFFA898C8);
        if (SkillTree.clientLit != 0L) {
            boolean over = overReset(mx, my);
            Component reset = resetText();
            g.drawString(font, reset, width - font.width(reset) - 10, 10, asked() ? 0xFFFF9FB8 : over ? 0xFFFFFFFF : 0xFFA898C8, true);
        }
        if (hover != null && !dragging) tooltip(g, hover, mx, my, points);
    }

    private boolean asked() {
        return System.nanoTime() - resetAsked < 3_000_000_000L && resetAsked != 0L;
    }

    private Component resetText() {
        return Component.translatable(asked() ? "screen.asterian_astral.stars.reset_sure" : "screen.asterian_astral.stars.reset");
    }

    private boolean overReset(double mx, double my) {
        return SkillTree.clientLit != 0L && mx >= width - font.width(resetText()) - 14 && my <= 24;
    }

    private void tooltip(GuiGraphics g, Star s, int mx, int my, int points) {
        Component name = Component.translatable("star.asterian_astral." + s.key());
        Component state;
        int col;
        if (SkillTree.lit(SkillTree.clientLit, s)) {
            state = Component.translatable("screen.asterian_astral.stars.lit");
            col = 0xFFB8F0D8;
        } else if (s.parent != null && !SkillTree.lit(SkillTree.clientLit, s.parent)) {
            state = Component.translatable("screen.asterian_astral.stars.needs", Component.translatable("star.asterian_astral." + s.parent.key()));
            col = 0xFFFF9FB8;
        } else {
            state = Component.translatable(points >= s.cost ? "screen.asterian_astral.stars.light" : "screen.asterian_astral.stars.poor", s.cost);
            col = points >= s.cost ? 0xFFFFE9A8 : 0xFFFF9FB8;
        }
        var lines = font.split(Component.translatable("star.asterian_astral." + s.key() + ".desc"), 190);
        int w = Math.max(font.width(name), font.width(state));
        for (FormattedCharSequence l : lines) w = Math.max(w, font.width(l));
        int h = 26 + lines.size() * 10;
        int x = mx + 14 + w + 8 > width ? mx - w - 18 : mx + 14, y = Mth.clamp(my - 8, 4, Math.max(4, height - h - 4));
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 200.0F);
        g.fill(x - 5, y - 5, x + w + 5, y + h, 0xE0100820);
        g.fill(x - 5, y - 5, x + w + 5, y - 4, 0xFF8C7CE0);
        g.drawString(font, name, x, y, 0xFFFFFFFF, true);
        int ty = y + 12;
        for (FormattedCharSequence l : lines) {
            g.drawString(font, l, x, ty, 0xFFC4B4E8, true);
            ty += 10;
        }
        g.drawString(font, state, x, ty + 1, col, true);
        g.pose().popPose();
    }

    private void centred(GuiGraphics g, Component text, int y, int color) {
        g.drawString(font, text, (width - font.width(text)) / 2, y, color, true);
    }

    // ------------------------------------------------------------------ looking around

    private void turn(float dt) {
        long w = minecraft.getWindow().getWindow();
        float side = 0, up = 0;
        if (down(w, GLFW.GLFW_KEY_D) || down(w, GLFW.GLFW_KEY_RIGHT)) side += 1;
        if (down(w, GLFW.GLFW_KEY_A) || down(w, GLFW.GLFW_KEY_LEFT)) side -= 1;
        if (down(w, GLFW.GLFW_KEY_S) || down(w, GLFW.GLFW_KEY_DOWN)) up += 1;
        if (down(w, GLFW.GLFW_KEY_W) || down(w, GLFW.GLFW_KEY_UP)) up -= 1;
        side = Mth.clamp(side + Pad.edgeX(), -1.0F, 1.0F);
        up = Mth.clamp(up + Pad.edgeY(), -1.0F, 1.0F);
        yawTo += side * 95.0F * dt;
        pitchTo = Mth.clamp(pitchTo + up * 70.0F * dt, -85.0F, 60.0F);
        float k = 1.0F - (float) Math.exp(-dt * 10.0F);
        yaw += Mth.wrapDegrees(yawTo - yaw) * k;
        pitch += (pitchTo - pitch) * k;
    }

    private static boolean down(long window, int key) {
        return InputConstants.isKeyDown(window, key);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        pressed = true;
        dragging = false;
        dragged = 0.0;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        dragged += Math.abs(dx) + Math.abs(dy);
        if (dragged > 4.0) dragging = true;
        // the sky moves with the hand
        double per = ClientTeleport.lastFov() / height;
        yawTo -= (float) (dx * per);
        pitchTo = Mth.clamp(pitchTo - (float) (dy * per), -85.0F, 60.0F);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        boolean click = pressed && !dragging; // not a press that began before the sky opened
        pressed = dragging = false;
        if (!click || button != 0) return true;
        if (overReset(mx, my)) {
            if (asked()) {
                resetAsked = 0L;
                ClientPowers.send(Powers.CLEAR_STARS, 0.0F);
            } else {
                resetAsked = System.nanoTime();
            }
            return true;
        }
        if (hover != null) {
            if (ready(hover)) ClientPowers.send(Powers.LIGHT_STAR, hover.ordinal());
            else minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_HIT, 0.6F));
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ClientPowers.KEY_STARS.matches(key, scan) || minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}

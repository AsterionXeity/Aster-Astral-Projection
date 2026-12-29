package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.asterion.astral.Teleport;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * The sky view: the world itself seen from high above, with no screen drawn over it. The spot under the mouse is
 * marked on the ground; click it to teleport there. Scroll to rise or sink, WASD (or the arrows) to drift over the land,
 * Tab to switch to the underground map, M for the drawn surface map.
 */
final class TeleportSkyScreen extends Screen {
    private final int radius;
    private boolean chosen;
    private Vec3 hover;
    private boolean inReach;

    TeleportSkyScreen(LocalPlayer pl) {
        super(Component.translatable("screen.asterian_astral.tp_sky"));
        radius = Teleport.mapRadius();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (!chosen) ClientTeleport.mapCancelled();
        ClientTeleport.setPickTarget(null);
        super.onClose();
    }

    @Override
    public void tick() {
        LocalPlayer pl = minecraft.player;
        if (pl == null) return;
        long w = minecraft.getWindow().getWindow();
        double fwd = 0, strafe = 0;
        if (down(w, GLFW.GLFW_KEY_W) || down(w, GLFW.GLFW_KEY_UP)) fwd += 1;
        if (down(w, GLFW.GLFW_KEY_S) || down(w, GLFW.GLFW_KEY_DOWN)) fwd -= 1;
        if (down(w, GLFW.GLFW_KEY_D) || down(w, GLFW.GLFW_KEY_RIGHT)) strafe += 1;
        if (down(w, GLFW.GLFW_KEY_A) || down(w, GLFW.GLFW_KEY_LEFT)) strafe -= 1;
        ClientTeleport.skyMove(pl, Mth.clamp(fwd - Pad.edgeY(), -1.0, 1.0), Mth.clamp(strafe + Pad.edgeX(), -1.0, 1.0));
    }

    private static boolean down(long window, int key) {
        return InputConstants.isKeyDown(window, key);
    }

    // ------------------------------------------------------------------ picking a spot on the world

    /** The ray from the camera through the mouse, as the last frame saw the world. */
    private Vec3 rayDir(double mx, double my) {
        Camera cam = minecraft.gameRenderer.getMainCamera();
        Vector3f look = cam.getLookVector(), up = cam.getUpVector(), left = cam.getLeftVector();
        double t = Math.tan(Math.toRadians(ClientTeleport.lastFov()) / 2.0);
        double aspect = (double) width / height;
        double nx = mx / width * 2.0 - 1.0, ny = 1.0 - my / height * 2.0;
        return new Vec3(look.x(), look.y(), look.z())
                .add(new Vec3(up.x(), up.y(), up.z()).scale(ny * t))
                .add(new Vec3(left.x(), left.y(), left.z()).scale(-nx * t * aspect))
                .normalize();
    }

    private void pick(double mx, double my) {
        LocalPlayer pl = minecraft.player;
        Level level = minecraft.level;
        hover = null;
        if (pl == null || level == null) return;
        Vec3 from = minecraft.gameRenderer.getMainCamera().getPosition();
        Vec3 to = from.add(rayDir(mx, my).scale(600.0));
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pl));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos b = hit.getBlockPos();
        if (level.getBlockState(b).is(BlockTags.LEAVES)) {
            // looking down on a forest: land on the ground under the trees where there is room, not on the canopy
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.getX(), b.getZ());
            BlockPos ground = new BlockPos(b.getX(), y, b.getZ());
            if (ClientTeleport.standable(level, ground)) hover = Vec3.atBottomCenterOf(ground);
        }
        if (hover == null) hover = ClientTeleport.standOn(level, hit, pl);
        inReach = hover != null && Math.max(Math.abs(hover.x - pl.getX()), Math.abs(hover.z - pl.getZ())) <= radius;
    }

    // ------------------------------------------------------------------ screen

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        // no background: the world below is the view
        pick(mx, my);
        ClientTeleport.setPickTarget(hover != null && inReach ? hover : null);
        LocalPlayer pl = minecraft.player;
        if (pl == null) return;

        Component title = Component.translatable("screen.asterian_astral.tp_sky.title");
        panel(g, title, 10, 0xFFE8E0FF);

        Component info;
        int color = 0xFFD9CCFF;
        if (hover == null) {
            info = Component.translatable("screen.asterian_astral.tp_map.no_spot");
            color = 0xFFFF9FB8;
        } else if (!inReach) {
            info = Component.translatable("screen.asterian_astral.tp_sky.too_far");
            color = 0xFFFF9FB8;
        } else {
            double dist = hover.distanceTo(pl.position());
            info = Component.translatable("screen.asterian_astral.tp_map.spot", (int) Math.floor(hover.x), (int) Math.floor(hover.y), (int) Math.floor(hover.z),
                    Math.round(dist), ClientTeleport.costText(pl, dist));
        }
        panel(g, info, height - 46, color);
        panel(g, Component.translatable("screen.asterian_astral.tp_sky.hint"), height - 32, 0xFFA898C8);
    }

    private void panel(GuiGraphics g, Component text, int y, int color) {
        int w = font.width(text);
        int x = (width - w) / 2;
        g.fill(x - 4, y - 2, x + w + 4, y + 10, 0x90100820);
        g.drawString(font, text, x, y, color, true);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 1) {
            onClose();
            return true;
        }
        if (button == 0) {
            pick(mx, my);
            if (hover != null && inReach) {
                chosen = true;
                ClientTeleport.setPickTarget(null);
                ClientTeleport.mapChosen(hover);
                minecraft.setScreen(null);
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_TAB) {
            // the switch: from the sky down to the underground map
            ClientTeleport.setPickTarget(null);
            minecraft.setScreen(new TeleportMapScreen(minecraft.player, true));
            return true;
        }
        if (key == GLFW.GLFW_KEY_M) {
            ClientTeleport.worldView = false;
            ClientTeleport.setPickTarget(null);
            minecraft.setScreen(new TeleportMapScreen(minecraft.player));
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy != 0) ClientTeleport.skyZoom(sy);
        return true;
    }
}

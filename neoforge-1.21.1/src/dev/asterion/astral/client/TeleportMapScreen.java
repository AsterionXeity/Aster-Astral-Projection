package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.Teleport;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * The sky map: the land loaded around you, seen from above, drawn from the client's own chunks.
 * Surface view picks the top of the world (in a dimension with a roof, the first floor beneath it);
 * cave view shows a slice at a chosen height and picks the floor just below it. Click to teleport there.
 */
final class TeleportMapScreen extends Screen {
    private static final ResourceLocation TEX = AstralProjection.id("teleport_map");
    private static final int UNKNOWN = 0xFF180C10, VOID = 0xFF100608, ROCK = 0xFF2C2630;

    private final int radius, size, cx, cz, minY, maxY;
    private final boolean roof;
    private DynamicTexture tex;
    private boolean caves;
    private int sliceY;
    private int row;
    private int[] prevHeight;
    private boolean chosen;
    private int hx = Integer.MIN_VALUE, hz, hy;
    private boolean hOk;

    TeleportMapScreen(LocalPlayer pl) {
        this(pl, null);
    }

    /** {@code underground} true opens straight on the caves, false on the surface, null picks by where you stand. */
    TeleportMapScreen(LocalPlayer pl, Boolean underground) {
        super(Component.translatable("screen.asterian_astral.tp_map"));
        radius = Teleport.mapRadius();
        size = radius * 2;
        cx = pl.getBlockX();
        cz = pl.getBlockZ();
        Level level = pl.level();
        minY = level.getMinBuildHeight();
        maxY = level.getMaxBuildHeight() - 1;
        roof = level.dimensionType().hasCeiling();
        sliceY = pl.getBlockY();
        caves = underground != null ? underground && !roof : !roof && !level.canSeeSky(pl.blockPosition().above());
    }

    @Override
    protected void init() {
        if (tex == null) {
            tex = new DynamicTexture(size, size, true);
            NativeImage img = tex.getPixels();
            if (img != null) img.fillRect(0, 0, size, size, UNKNOWN);
            minecraft.getTextureManager().register(TEX, tex);
            restart();
        }
    }

    @Override
    public void removed() {
        if (tex != null) {
            minecraft.getTextureManager().release(TEX);
            tex = null;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (!chosen) ClientTeleport.mapCancelled();
        super.onClose();
    }

    private void restart() {
        row = 0;
        prevHeight = new int[size];
        hx = Integer.MIN_VALUE;
    }

    // ------------------------------------------------------------------ drawing the land

    private void build() {
        if (tex == null || row >= size || minecraft.level == null) return;
        NativeImage img = tex.getPixels();
        if (img == null) return;
        Level level = minecraft.level;
        int rows = caves || roof ? 10 : 24;
        int end = Math.min(size, row + rows);
        for (; row < end; row++) {
            int z = cz - radius + row;
            for (int i = 0; i < size; i++) {
                int x = cx - radius + i;
                img.setPixelRGBA(i, row, color(level, x, z, i));
            }
        }
        tex.upload();
    }

    private int color(Level level, int x, int z, int i) {
        if (!level.hasChunk(x >> 4, z >> 4)) return UNKNOWN;
        if (caves) {
            int floor = caveFloor(level, x, z);
            if (floor == Integer.MIN_VALUE) {
                return ClientTeleport.empty(level, new BlockPos(x, sliceY, z)) ? VOID : ROCK;
            }
            float depth = (sliceY - floor) / 24.0F;
            return abgr(mapColor(level, new BlockPos(x, floor, z)), 1.0F - 0.55F * depth);
        }
        int top = roof ? roofFloor(level, x, z) : level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        if (top < minY) return VOID;
        BlockPos p = new BlockPos(x, top, z);
        int rgb = mapColor(level, p);
        float k = 1.0F;
        if (!level.getFluidState(p).isEmpty()) {
            int d = 0;
            while (d < 12 && !level.getFluidState(p.below(d + 1)).isEmpty()) d++;
            k = 1.0F - d * 0.04F;
        } else {
            int n = prevHeight[i];
            if (row > 0 && n != 0) k = top > n ? 1.12F : top < n ? 0.8F : 1.0F;
        }
        prevHeight[i] = top;
        return abgr(rgb, k);
    }

    private static int mapColor(Level level, BlockPos p) {
        BlockState st = level.getBlockState(p);
        MapColor c = st.getMapColor(level, p);
        if (c.col == 0) {
            BlockState below = level.getBlockState(p.below());
            c = below.getMapColor(level, p.below());
        }
        return c.col == 0 ? 0x403848 : c.col;
    }

    private static int abgr(int rgb, float k) {
        int r = Mth.clamp((int) (((rgb >> 16) & 255) * k), 0, 255);
        int g = Mth.clamp((int) (((rgb >> 8) & 255) * k), 0, 255);
        int b = Mth.clamp((int) ((rgb & 255) * k), 0, 255);
        return 0xFF000000 | b << 16 | g << 8 | r;
    }

    /** Under a roof (the Nether): the first floor with room to stand beneath it. */
    private int roofFloor(Level level, int x, int z) {
        int top = Math.min(maxY, minY + level.dimensionType().logicalHeight() - 2);
        boolean air = false;
        for (int y = top; y > minY; y--) {
            BlockPos b = new BlockPos(x, y, z);
            if (ClientTeleport.empty(level, b)) air = true;
            else if (air && ClientTeleport.standable(level, b.above())) return y;
        }
        return Integer.MIN_VALUE;
    }

    /** In cave view: the floor at or just below the slice, within 24 blocks. */
    private int caveFloor(Level level, int x, int z) {
        for (int y = sliceY; y > Math.max(minY, sliceY - 24); y--) {
            if (ClientTeleport.standable(level, new BlockPos(x, y, z))) return y - 1;
        }
        return Integer.MIN_VALUE;
    }

    /** Where a click on this column lands: feet height, or MIN_VALUE if there is nowhere to stand. */
    private int spot(Level level, int x, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) return Integer.MIN_VALUE;
        if (caves) {
            int f = caveFloor(level, x, z);
            return f == Integer.MIN_VALUE ? f : f + 1;
        }
        if (roof) {
            int f = roofFloor(level, x, z);
            return f == Integer.MIN_VALUE ? f : f + 1;
        }
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        return y <= minY ? Integer.MIN_VALUE : y;
    }

    // ------------------------------------------------------------------ screen

    private int mapSize() {
        return Math.max(64, Math.min(width - 40, height - 56));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        build();
        LocalPlayer pl = minecraft.player;
        if (pl == null) return;
        int s = mapSize();
        int x0 = (width - s) / 2, y0 = (height - s) / 2 + 4;
        double scale = s / (double) size;

        g.fill(0, 0, width, height, 0x70080412);
        g.fill(x0 - 3, y0 - 3, x0 + s + 3, y0 + s + 3, 0xFF9D8CFF);
        g.fill(x0 - 2, y0 - 2, x0 + s + 2, y0 + s + 2, 0xFF140C24);
        RenderSystem.enableBlend();
        g.blit(TEX, x0, y0, s, s, 0.0F, 0.0F, size, size, size, size);

        // other players on the map
        String dim = pl.level().dimension().location().toString();
        for (AstralNetwork.Soul soul : ClientTeleport.souls()) {
            if (!soul.dim().equals(dim)) continue;
            double dx = soul.x() - (cx - radius), dz = soul.z() - (cz - radius);
            if (dx < 0 || dz < 0 || dx >= size || dz >= size) continue;
            int px = x0 + (int) (dx * scale), pz = y0 + (int) (dz * scale);
            g.fill(px - 5, pz - 5, px + 5, pz + 5, 0xFFFFD36B);
            PlayerFaceRenderer.draw(g, ClientTeleport.skinOf(soul.id()), px - 4, pz - 4, 8);
        }
        // you, at the middle, and which way you face
        int ox = x0 + (int) ((pl.getX() - (cx - radius)) * scale), oz = y0 + (int) ((pl.getZ() - (cz - radius)) * scale);
        float yaw = pl.getYRot() * Mth.DEG_TO_RAD;
        for (int k = 3; k <= 9; k++) {
            int ax = ox + Math.round(-Mth.sin(yaw) * k), az = oz + Math.round(Mth.cos(yaw) * k);
            g.fill(ax, az, ax + 1, az + 1, 0xFFFFFFFF);
        }
        g.fill(ox - 5, oz - 5, ox + 5, oz + 5, 0xFF9D8CFF);
        PlayerFaceRenderer.draw(g, ClientTeleport.skinOf(pl.getUUID()), ox - 4, oz - 4, 8);
        RenderSystem.disableBlend();

        // the hovered spot
        Component info;
        int infoColor = 0xFFD9CCFF;
        if (mx >= x0 && my >= y0 && mx < x0 + s && my < y0 + s) {
            int bx = cx - radius + (int) ((mx - x0) / scale), bz = cz - radius + (int) ((my - y0) / scale);
            if (bx != hx || bz != hz) {
                hx = bx;
                hz = bz;
                hy = spot(minecraft.level, bx, bz);
                hOk = hy != Integer.MIN_VALUE;
            }
            g.fill(mx - 4, my, mx + 5, my + 1, 0xFFFFFFFF);
            g.fill(mx, my - 4, mx + 1, my + 5, 0xFFFFFFFF);
            if (hOk) {
                double dist = new Vec3(hx + 0.5, hy, hz + 0.5).distanceTo(pl.position());
                info = Component.translatable("screen.asterian_astral.tp_map.spot", hx, hy, hz, Math.round(dist), ClientTeleport.costText(pl, dist));
            } else {
                info = Component.translatable("screen.asterian_astral.tp_map.no_spot");
                infoColor = 0xFFFF9FB8;
            }
        } else {
            info = Component.translatable("screen.asterian_astral.tp_map.hint");
            infoColor = 0xFFA898C8;
        }
        g.drawCenteredString(font, info, width / 2, y0 + s + 8, infoColor);

        Component view = caves ? Component.translatable("screen.asterian_astral.tp_map.caves", sliceY)
                : Component.translatable(roof ? "screen.asterian_astral.tp_map.inside" : "screen.asterian_astral.tp_map.surface");
        g.drawCenteredString(font, Component.translatable("screen.asterian_astral.tp_map.title", view), width / 2, y0 - 14, 0xFFE8E0FF);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 1) {
            onClose();
            return true;
        }
        if (button == 0 && hOk && hx != Integer.MIN_VALUE) {
            int s = mapSize();
            int x0 = (width - s) / 2, y0 = (height - s) / 2 + 4;
            if (mx >= x0 && my >= y0 && mx < x0 + s && my < y0 + s) {
                chosen = true;
                ClientTeleport.mapChosen(new Vec3(hx + 0.5, hy, hz + 0.5));
                minecraft.setScreen(null);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_M && !roof && minecraft.player != null) {
            // back to looking at the world itself
            ClientTeleport.worldView = true;
            minecraft.setScreen(new TeleportSkyScreen(minecraft.player));
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB && caves && !roof && minecraft.player != null) {
            // the switch: from underground back up to the sky view
            ClientTeleport.worldView = true;
            minecraft.setScreen(new TeleportSkyScreen(minecraft.player));
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB) {
            caves = !caves;
            restart();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return scroll(sy);
    }

    private boolean scroll(double amount) {
        if (amount == 0) return false;
        if (!caves) {
            if (amount > 0) return true;
            caves = true; // scrolling down from the surface goes underground
        } else {
            sliceY = Mth.clamp(sliceY + (amount > 0 ? 4 : -4), minY + 2, maxY - 2);
        }
        restart();
        return true;
    }
}

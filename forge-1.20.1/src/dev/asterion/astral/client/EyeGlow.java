package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.AstralRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * A player's eyes light up while they wield a power (telekinesis, flight, the shield, sight, a teleport cast). The
 * eyes are found on the skin itself: the face pixels a little above the middle that stand out from the skin around
 * them, preferring pairs that mirror each other, in their own colour (dark pupils glow the power's cyan instead).
 * From them each skin gets a small map, by which the eye_light shader lights those very pixels and their outline.
 */
public final class EyeGlow extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** Per player: how much their eyes glow now and a tick ago. */
    private static final Map<UUID, float[]> GLOW = new HashMap<>();
    private static final Map<ResourceLocation, Look> LOOKS = new HashMap<>();

    public EyeGlow(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    // ------------------------------------------------------------------ ticking

    static void tick(Minecraft mc) {
        if (mc.level == null) {
            GLOW.clear();
            return;
        }
        for (Player p : mc.level.players()) {
            if (wields(p)) GLOW.computeIfAbsent(p.getUUID(), k -> new float[2]);
        }
        for (Iterator<Map.Entry<UUID, float[]>> it = GLOW.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, float[]> en = it.next();
            float[] g = en.getValue();
            Player p = mc.level.getPlayerByUUID(en.getKey());
            boolean on = p != null && wields(p);
            g[1] = g[0];
            g[0] = on ? Math.min(1.0F, g[0] + 0.12F) : Math.max(0.0F, g[0] - 0.08F);
            if (!on && g[0] <= 0.0F && g[1] <= 0.0F) it.remove();
        }
    }

    /** Someone who uses a power, casts, or sits gathering their focus: they wear the astral light. */
    static boolean wields(Player p) {
        return AstralRegistry.CLIENT_POWER.contains(p.getUUID()) || AstralRegistry.CLIENT_CASTING.contains(p.getUUID()) || MeditationAnimator.meditating(p);
    }

    /** 0..1: how far a player's power light has faded in. */
    static float strength(UUID id, float pt) {
        float[] g = GLOW.get(id);
        return g == null ? 0.0F : Mth.lerp(pt, g[1], g[0]);
    }

    static void clear() {
        GLOW.clear();
        LOOKS.clear();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float pt, float age, float headYaw, float headPitch) {
        if (GLOW.isEmpty() || ClientAstral.renderingGhost || ClientAstral.renderingHand || player.isInvisible()) return;
        float[] g = GLOW.get(player.getUUID());
        if (g == null) return;
        float k = Mth.lerp(pt, g[1], g[0]);
        if (k <= 0.01F) return;
        if (!BodyAura.lights()) return;
        Look look = look(player.getSkinTextureLocation());
        if (look.eyes.length == 0) return;
        ps.pushPose();
        getParentModel().head.translateAndRotate(ps);
        Matrix4f m = ps.last().pose();
        VertexConsumer lit = BodyAura.eyes(look.map);
        if (lit != null) {
            // in the world the camera is at the origin: from behind the head there are no eyes to see
            Vector3f at = m.transformPosition(new Vector3f(0.0F, -0.25F, -0.25F)), front = m.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F));
            if (at.dot(front) >= 0.0F) {
                ps.popPose();
                return;
            }
            if (look.onFace) face(lit, m, -4.06F, 0.0F, k);
            if (look.onHat) face(lit, m, -4.56F, 1.0F, k);
            ps.popPose();
            return;
        }
        // a menu, or no shader: plain squares
        VertexConsumer core = buffers.getBuffer(AstralRenderTypes.CORD);
        float a = 0.6F * k * (0.85F + 0.15F * Mth.sin(age * 0.15F));
        for (int[] e : look.eyes) {
            float[] c = colour(e[2]);
            float x0 = (-4 + e[0]) / 16.0F, x1 = (-3 + e[0]) / 16.0F, y0 = (-8 + e[1]) / 16.0F, y1 = (-7 + e[1]) / 16.0F;
            float z = (e[3] == 1 ? -4.56F : -4.06F) / 16.0F;
            vertex(core, m, x0, y0, z, c[0], c[1], c[2], a);
            vertex(core, m, x1, y0, z, c[0], c[1], c[2], a);
            vertex(core, m, x1, y1, z, c[0], c[1], c[2], a);
            vertex(core, m, x0, y1, z, c[0], c[1], c[2], a);
        }
        ps.popPose();
    }

    /** The whole front of the head, for the shader to light the eyes on; hat is 1 for the eyes on the hat layer. */
    private static void face(VertexConsumer vc, Matrix4f m, float z, float hat, float k) {
        z /= 16.0F;
        corner(vc, m, -0.25F, -0.5F, z, 0.0F, 0.0F, hat, k);
        corner(vc, m, 0.25F, -0.5F, z, 1.0F, 0.0F, hat, k);
        corner(vc, m, 0.25F, 0.0F, z, 1.0F, 1.0F, hat, k);
        corner(vc, m, -0.25F, 0.0F, z, 0.0F, 1.0F, hat, k);
    }

    private static void corner(VertexConsumer vc, Matrix4f m, float x, float y, float z, float u, float v, float hat, float k) {
        vc.vertex(m, x, y, z).uv(u, v).color(hat, 0.0F, 0.0F, k).endVertex();
    }

    /** The eye's own colour, brightened; too dark to glow and it takes the power's cyan. */
    private static float[] colour(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255.0F, g = ((rgb >> 8) & 0xFF) / 255.0F, b = (rgb & 0xFF) / 255.0F;
        if (dark(rgb)) return new float[] {0.56F, 0.82F, 1.0F};
        return new float[] {Mth.lerp(0.3F, r, 1.0F), Mth.lerp(0.3F, g, 1.0F), Mth.lerp(0.3F, b, 1.0F)};
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, float z, float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();
    }

    // ------------------------------------------------------------------ finding the eyes

    /** One skin's eyes: each pixel, the map of them the shader reads, and which layers of the head they are on. */
    private record Look(int[][] eyes, ResourceLocation map, boolean onFace, boolean onHat) {}

    /** In place of how far a pixel stands out: it is a brow, and stays dark. */
    private static final int BROW = -1;
    private static final Look NOTHING = new Look(new int[0][], null, false, false);

    private static Look look(ResourceLocation skin) {
        Look known = LOOKS.get(skin);
        if (known != null) return known;
        int[][] found = find(skin);
        if (found == null) return NOTHING; // not there yet: ask again
        Look look = found.length == 0 ? NOTHING : map(skin, found);
        LOOKS.put(skin, look);
        return look;
    }

    /** Paints the map: the face's eight by eight pixels, and the hat's beside them, clear but for the eyes. */
    private static Look map(ResourceLocation skin, int[][] found) {
        int[][] eyes = java.util.Arrays.stream(found).filter(e -> e[4] != BROW).toArray(int[][]::new);
        NativeImage img = new NativeImage(16, 8, true);
        boolean face = false, hat = false;
        for (int[] e : found) {
            if (e[4] == BROW) {
                img.setPixelRGBA(e[0] + e[3] * 8, e[1], 0x40000000); // the shader lets no light onto it
                continue;
            }
            float[] c = colour(e[2]);
            int r = Math.round(c[0] * 255.0F), g = Math.round(c[1] * 255.0F), b = Math.round(c[2] * 255.0F);
            img.setPixelRGBA(e[0] + e[3] * 8, e[1], 0xFF000000 | b << 16 | g << 8 | r);
            if (e[3] == 1) hat = true;
            else face = true;
        }
        ResourceLocation id = AstralProjection.id("eyes/" + skin.getNamespace() + "/" + skin.getPath());
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
        return new Look(eyes, id, face, hat);
    }

    /** Reads the skin back from the GPU and picks out the eyes, and their brows, each as {column, row, rgb, on the hat layer, BROW or not}; null if the skin is not there yet. */
    private static int[][] find(ResourceLocation skin) {
        try {
            AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(skin);
            GlStateManager._bindTexture(tex.getId());
            int w = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int h = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (w < 64 || h < 32) return null;
            int s = w / 64;
            int[] col = new int[64];
            int[][] layer = new int[2][64]; // the face and the hat by themselves; -1 where there is nothing
            boolean[] hat = new boolean[64];
            try (NativeImage img = new NativeImage(w, h, false)) {
                img.downloadTexture(0, false);
                for (int r = 0; r < 8; r++) {
                    for (int c = 0; c < 8; c++) {
                        int y = (8 + r) * s + s / 2;
                        int over = img.getPixelRGBA((40 + c) * s + s / 2, y);
                        boolean onHat = (over >>> 24) >= 128;
                        layer[0][r * 8 + c] = rgb(img.getPixelRGBA((8 + c) * s + s / 2, y));
                        layer[1][r * 8 + c] = onHat ? rgb(over) : -1;
                        col[r * 8 + c] = layer[onHat ? 1 : 0][r * 8 + c];
                        hat[r * 8 + c] = onHat;
                    }
                }
            }
            // the skin around the eyes: the face's most common colour
            Map<Integer, Integer> count = new HashMap<>();
            int skinRgb = col[0], best = 0;
            for (int px : col) {
                int q = (px >> 4) & 0x0F0F0F;
                int n = count.merge(q, 1, Integer::sum);
                if (n > best) {
                    best = n;
                    skinRgb = px;
                }
            }
            boolean[] cand = new boolean[64];
            float[] dist = new float[64];
            for (int r = 3; r <= 5; r++) {
                for (int c = 1; c <= 6; c++) {
                    int i = r * 8 + c;
                    dist[i] = distance(col[i], skinRgb);
                    cand[i] = dist[i] > 0.22F;
                }
            }
            List<int[]> pairs = new ArrayList<>(), singles = new ArrayList<>();
            for (int r = 3; r <= 5; r++) {
                for (int c = 1; c <= 6; c++) {
                    int i = r * 8 + c;
                    if (!cand[i]) continue;
                    int[] e = {c, r, col[i], hat[i] ? 1 : 0, (int) (dist[i] * 1000)};
                    (cand[r * 8 + 7 - c] ? pairs : singles).add(e);
                }
            }
            // dark pixels lying on a coloured eye are its brow or lashes: they stay dark, along with the rest of that stroke
            List<int[]> brows = new ArrayList<>();
            for (int[] e : pairs) {
                if (!dark(e[2]) || pairs.stream().noneMatch(o -> o[0] == e[0] && o[1] == e[1] + 1 && !dark(o[2]))) continue;
                brows.add(e);
                for (int way = -1; way <= 1; way += 2) {
                    for (int c = e[0] + way; c >= 0 && c < 8; c += way) {
                        int px = layer[e[3]][e[1] * 8 + c];
                        if (px < 0 || !dark(px)) break;
                        brows.add(new int[] {c, e[1], px, e[3], 0});
                    }
                }
            }
            pairs.removeIf(e -> brows.stream().anyMatch(b -> b[0] == e[0] && b[1] == e[1]));
            List<int[]> eyes = pairs.isEmpty() ? singles : pairs;
            if (eyes.isEmpty()) {
                // nothing stands out: the usual place for eyes
                for (int c : new int[] {1, 2, 5, 6}) eyes.add(new int[] {c, 4, col[32 + c], hat[32 + c] ? 1 : 0, 0});
            }
            eyes.sort((a, b) -> Integer.compare(b[4], a[4]));
            if (eyes.size() > 8) eyes = new ArrayList<>(eyes.subList(0, 8));
            // tall eyes: the next pixel down, where it goes on in much the same colour on both sides
            for (int[] e : List.copyOf(eyes)) {
                int i = 48 + e[0], j = 48 + 7 - e[0];
                if (e[1] == 5 && distance(col[i], skinRgb) > 0.22F && distance(col[i], e[2]) < 0.3F && distance(col[i], col[j]) < 0.15F) {
                    eyes.add(new int[] {e[0], 6, col[i], hat[i] ? 1 : 0, 0});
                }
            }
            for (int[] b : brows) eyes.add(new int[] {b[0], b[1], b[2], b[3], BROW});
            return eyes.toArray(new int[0][]);
        } catch (RuntimeException ex) {
            return new int[0][];
        }
    }

    /** From the order the picture keeps its colours in to 0xRRGGBB. */
    private static int rgb(int abgr) {
        return ((abgr & 0xFF) << 16) | (abgr & 0xFF00) | ((abgr >> 16) & 0xFF);
    }

    /** Too dark to glow in its own colour. */
    private static boolean dark(int rgb) {
        return 0.299F * ((rgb >> 16) & 0xFF) + 0.587F * ((rgb >> 8) & 0xFF) + 0.114F * (rgb & 0xFF) < 0.28F * 255.0F;
    }

    private static float distance(int a, int b) {
        float dr = (((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) / 255.0F;
        float dg = (((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) / 255.0F;
        float db = ((a & 0xFF) - (b & 0xFF)) / 255.0F;
        return (float) Math.sqrt(dr * dr + dg * dg + db * db);
    }
}

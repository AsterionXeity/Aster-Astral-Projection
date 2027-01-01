package dev.asterion.astral.client;

import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/**
 * How high the land stands round the eye, as a picture the graphics card reads: what flies on it lands on the real ground.
 * {@link #SIZE} blocks across, wrapping round (the texel of block x, z is x and z modulo the size), and gone over strip by strip.
 */
final class Ground {
    static final int SIZE = 512;
    static final float NONE = -4096.0F;
    private static int tex, strip;
    private static FloatBuffer rows;

    private Ground() {}

    static int texture() {
        return tex;
    }

    /** Reads a few strips of chunks anew; all of them every sixteen calls. */
    static void refresh(Minecraft mc, double cx, double cz, int strips) {
        ClientLevel level = mc.level;
        if (level == null) return;
        if (rows == null) rows = MemoryUtil.memAllocFloat(SIZE * 16);
        if (tex == 0) {
            tex = GL11.glGenTextures();
            Gl.bind(0, tex);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R32F, SIZE, SIZE, 0, GL11.GL_RED, GL11.GL_FLOAT, (FloatBuffer) null);
            strips = SIZE / 16;
        }
        Gl.bind(0, tex);
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        int n = SIZE / 16, x0 = (Mth.floor(cx) >> 4) - n / 2, z0 = (Mth.floor(cz) >> 4) - n / 2;
        for (int s = 0; s < strips; s++) {
            strip = (strip + 1) % n;
            // the chunk row within reach whose place in the picture is this strip
            int cz1 = z0 + Math.floorMod(strip - z0, n);
            for (int i = 0; i < n; i++) {
                int cx1 = x0 + i, col = Math.floorMod(cx1, n) * 16;
                LevelChunk c = level.getChunkSource().getChunk(cx1, cz1, ChunkStatus.FULL, false);
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                    rows.put(z * SIZE + col + x, c == null ? NONE : c.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1);
            }
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, strip * 16, SIZE, 16, GL11.GL_RED, GL11.GL_FLOAT, rows);
        }
    }
}

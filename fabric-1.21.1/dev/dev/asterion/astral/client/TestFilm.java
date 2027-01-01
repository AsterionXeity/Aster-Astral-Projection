package dev.asterion.astral.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import dev.asterion.astral.AstralProjection;
import java.io.File;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.api.distmarker.Dist;
import dev.asterion.astral.fabric.bus.api.SubscribeEvent;
import dev.asterion.astral.fabric.fml.common.EventBusSubscriber;
import dev.asterion.astral.fabric.neoforge.client.event.RenderFrameEvent;
import dev.asterion.astral.fabric.neoforge.client.event.ViewportEvent;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Films the test game, for preview videos (tools/TESTING.md): "rec name" writes what the game draws to a video through
 * ffmpeg, thirty pictures a second, and "view ..." puts the camera anywhere around you. Test builds only.
 */
@EventBusSubscriber(modid = "asterian_astral", value = Dist.CLIENT)
final class TestFilm {
    private static final String FFMPEG = "C:/ProgramData/chocolatey/bin/ffmpeg.exe", OUT = "E:/Projects/AsterianAstral/build/t/clips/";
    private static final ByteBuffer END = ByteBuffer.allocate(0);

    // ------------------------------------------------------------------ the recorder
    private static ArrayBlockingQueue<ByteBuffer> queue, free;
    private static final int W = 1280, H = 720;
    private static int w, h, taken, lost;
    private static Gl.Picture small;
    private static long next;
    private static boolean on;

    static void rec(Minecraft mc, String name) {
        if (on) {
            on = false;
            queue.offer(END);
            // let it finish writing before the next one starts
            return;
        }
        if (name.equals("off") || name.isEmpty()) return;
        try {
            RenderTarget t = mc.getMainRenderTarget();
            w = t.width;
            h = t.height;
            new File(OUT).mkdirs();
            ProcessBuilder pb = new ProcessBuilder(FFMPEG, "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-video_size", W + "x" + H, "-use_wallclock_as_timestamps", "1", "-i", "pipe:0",
                    "-vf", "fps=30,vflip,format=nv12", "-c:v", "h264_nvenc", "-preset", "p4", "-cq", "19", "-b:v", "0", "-an", OUT + name + ".mp4");
            pb.redirectErrorStream(true).redirectOutput(new File(OUT + name + ".log"));
            Process p = pb.start();
            ArrayBlockingQueue<ByteBuffer> q = new ArrayBlockingQueue<>(20), f = new ArrayBlockingQueue<>(20);
            for (int i = 0; i < 16; i++) f.add(BufferUtils.createByteBuffer(W * H * 4));
            queue = q;
            free = f;
            taken = lost = 0;
            next = System.nanoTime();
            long began = System.nanoTime();
            Thread th = new Thread(() -> {
                byte[] bytes = new byte[W * H * 4];
                try (OutputStream out = p.getOutputStream()) {
                    while (true) {
                        ByteBuffer b = q.take();
                        if (b == END) break;
                        b.get(bytes).clear();
                        out.write(bytes);
                        f.offer(b);
                    }
                } catch (Exception ex) {
                    AstralProjection.LOG.warn("DBG rec failed", ex);
                }
                try {
                    p.waitFor();
                } catch (InterruptedException ignored) {
                }
                AstralProjection.LOG.info("DBG rec done {} frames={} lost={} seconds={}", name, taken, lost, String.format(java.util.Locale.ROOT, "%.1f", (System.nanoTime() - began) / 1e9));
            }, "astral-film");
            th.setDaemon(true);
            th.start();
            on = true;
            AstralProjection.LOG.info("DBG rec start {}", System.currentTimeMillis());
        } catch (Exception ex) {
            AstralProjection.LOG.warn("DBG rec could not start", ex);
        }
    }

    @SubscribeEvent
    public static void after(RenderFrameEvent.Post e) {
        if (!on) return;
        long now = System.nanoTime();
        if (now < next) return;
        next += 33_333_333L;
        if (next < now - 100_000_000L) next = now;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget t = mc.getMainRenderTarget();
        if (t.width != w || t.height != h) return;
        ByteBuffer b = free.poll();
        if (b == null) {
            lost++;
            return;
        }
        // made small on the graphics card: less to carry over, and the game runs on unhindered
        if (small == null) {
            small = new Gl.Picture(W, H, GL11.GL_RGBA8, GL11.GL_LINEAR);
            GlStateManager._bindTexture(0);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, t.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, small.fbo);
        GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, W, H, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, small.fbo);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
        b.clear();
        GL11.glReadPixels(0, 0, W, H, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, t.frameBufferId);
        b.position(0).limit(W * H * 4);
        taken++;
        if (!queue.offer(b)) {
            free.offer(b);
            lost++;
        }
    }

    // ------------------------------------------------------------------ the camera
    /** 0 none, 1 a fixed spot, 2 circling you, 3 beside you as you go. All of them look at you. */
    private static int mode;
    private static double ax, ay, az, radius, speed, start, aim = 1.0;
    private static long since;
    private static CameraType before;
    private static java.lang.reflect.Method setPosition;

    /** view off | fix x y z | orbit radius height degreesASecond startDegrees | rel dx dy dz | aim height */
    static void view(Minecraft mc, String rest) {
        String[] v = rest.split(" ");
        if (v[0].equals("aim")) {
            aim = Double.parseDouble(v[1]);
            return;
        }
        if (v[0].equals("off")) {
            if (mode != 0) {
                mode = 0;
                if (before != null) mc.options.setCameraType(before);
            }
            return;
        }
        if (mode == 0) before = mc.options.getCameraType();
        ax = Double.parseDouble(v[1]);
        ay = Double.parseDouble(v[2]);
        az = Double.parseDouble(v[3]);
        if (v[0].equals("orbit")) {
            radius = ax;
            speed = az;
            start = v.length > 4 ? Double.parseDouble(v[4]) : 0.0;
        }
        mode = v[0].equals("fix") ? 1 : v[0].equals("orbit") ? 2 : 3;
        since = System.nanoTime();
        // seen from outside, so that you are drawn; you stay the one the game follows, so the keys still move you
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    /** The game has just placed its camera behind you: this puts it where the shot wants it. */
    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        if (mode == 0 || mc.player == null) return;
        Vec3 p = mc.player.getPosition((float) e.getPartialTick());
        double cx, cy, cz;
        if (mode == 1) {
            cx = ax;
            cy = ay;
            cz = az;
        } else if (mode == 2) {
            double a = Math.toRadians(start + speed * (System.nanoTime() - since) / 1e9);
            cx = p.x + Math.cos(a) * radius;
            cy = p.y + ay;
            cz = p.z + Math.sin(a) * radius;
        } else {
            cx = p.x + ax;
            cy = p.y + ay;
            cz = p.z + az;
        }
        double dx = p.x - cx, dy = p.y + aim - cy, dz = p.z - cz, flat = Math.sqrt(dx * dx + dz * dz);
        try {
            if (setPosition == null) {
                setPosition = Camera.class.getDeclaredMethod("method_19327", double.class, double.class, double.class);
                setPosition.setAccessible(true);
            }
            setPosition.invoke(e.getCamera(), cx, cy, cz);
        } catch (ReflectiveOperationException ex) {
            AstralProjection.LOG.warn("DBG no camera position", ex);
            mode = 0;
            return;
        }
        e.setYaw((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        e.setPitch((float) -Math.toDegrees(Math.atan2(dy, flat)));
        e.setRoll(0.0F);
    }

    private TestFilm() {}
}

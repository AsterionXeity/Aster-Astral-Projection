package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralConfig;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The silver cord: a sagging, shimmering ribbon from each body's chest to its spirit, with light pulses
 * flowing outward along it. It thins and flushes rose as it nears its full length.
 */
final class CordRenderer {
    static Vec3 bodyAnchor(ClientAstral.Info info, float pt) {
        Minecraft mc = Minecraft.getInstance();
        Player guest = info.guest == null || mc.level == null ? null : mc.level.getPlayerByUUID(info.guest);
        if (guest != null) return guest.getPosition(pt).add(0, 1.15, 0); // someone is walking about in it
        Entity body = mc.level == null ? null : mc.level.getEntity(info.bodyId);
        Vec3 base = body != null ? body.getPosition(pt) : info.body;
        float bob = body != null ? 0.06F * Mth.sin((body.tickCount + pt) * 0.06F) : 0;
        return base.add(0, 1.15 + bob, 0);
    }

    static Vec3 spiritAnchor(Player p, float pt, boolean firstPerson) {
        return p.getPosition(pt).add(0, firstPerson ? 0.55 : 1.05, 0);
    }

    /** Point on the cord, t = 0 at the body and 1 at the spirit. */
    static Vec3 point(Vec3 a, Vec3 b, double t, float time) {
        double len = a.distanceTo(b);
        double sag = Math.min(len * 0.12, 4.0);
        Vec3 ctrl = a.add(b).scale(0.5).add(0, -sag, 0);
        double u = 1.0 - t;
        Vec3 p = a.scale(u * u).add(ctrl.scale(2 * u * t)).add(b.scale(t * t));
        double wave = Math.sin(t * Math.PI * 4.0 - time * 0.15) * 0.06 * Math.sin(Math.PI * t);
        return p.add(0, wave, 0);
    }

    static void render(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !AstralConfig.SILVER_CORD.get()) return;
        boolean viewerAstral = ClientAstral.isLocalAstral();
        Vec3 camPos = cam.getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = null;
        float time = (mc.level.getGameTime() % 24000L) + pt;
        Matrix4f m = ps.last().pose();
        for (Map.Entry<UUID, ClientAstral.Info> entry : ClientAstral.all()) {
            Player p = mc.level.getPlayerByUUID(entry.getKey());
            if (p == null) continue;
            ClientAstral.Info info = entry.getValue();
            boolean self = p == mc.player;
            if (!ClientAstral.canSee(info, self)) continue;
            boolean firstPerson = self && !cam.isDetached();
            Vec3 a = bodyAnchor(info, pt);
            Vec3 b = spiritAnchor(p, pt, firstPerson);
            double len = a.distanceTo(b);
            if (len < 0.4) continue;
            float tension = info.range > 0 ? (float) Mth.clamp((len / info.range - 0.7) / 0.3, 0.0, 1.0) : 0.0F;
            if (vc == null) vc = buffers.getBuffer(AstralRenderTypes.CORD);
            int n = Mth.clamp((int) (len * 2.0), 12, 140);
            Vec3[] pts = new Vec3[n + 1];
            for (int k = 0; k <= n; k++) pts[k] = point(a, b, (double) k / n, time);
            float flicker = tension > 0 ? 0.75F + 0.25F * Mth.sin(time * 1.7F) : 1.0F;
            float r = Mth.lerp(tension, 0.62F, 1.0F), g = Mth.lerp(tension, 0.55F, 0.45F);
            strip(vc, m, camPos, pts, Mth.lerp(tension, 0.09F, 0.05F), r, g, 1.0F, 0.16F * flicker, time, firstPerson, false);
            strip(vc, m, camPos, pts, Mth.lerp(tension, 0.026F, 0.014F), Mth.lerp(tension, 0.92F, 1.0F), Mth.lerp(tension, 0.94F, 0.7F), 1.0F, 0.65F * flicker, time, firstPerson, true);
        }
        if (vc != null) buffers.endBatch(AstralRenderTypes.CORD);
    }

    static void strip(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3[] pts, float width, float r, float g, float b, float a,
                              float time, boolean fadeNearCamera, boolean pulses) {
        int n = pts.length - 1;
        Vec3 prevL = null, prevR = null;
        float prevA = 0;
        for (int k = 0; k <= n; k++) {
            Vec3 p = pts[k];
            Vec3 dir = pts[Math.min(k + 1, n)].subtract(pts[Math.max(k - 1, 0)]);
            Vec3 toCam = cam.subtract(p);
            Vec3 side = dir.cross(toCam);
            double sl = side.length();
            side = sl < 1.0E-6 ? new Vec3(width, 0, 0) : side.scale(width / sl);
            double t = (double) k / n;
            float alpha = a * (float) Math.min(1.0, Math.min(t, 1.0 - t) * 10.0 + 0.3);
            if (pulses) alpha *= 0.7F + 0.6F * (float) Math.pow(Math.max(0.0, Math.sin(t * 14.0 - time * 0.3)), 10.0);
            if (fadeNearCamera) alpha *= (float) Mth.clamp((toCam.length() - 0.6) / 1.5, 0.0, 1.0);
            Vec3 l = p.subtract(side).subtract(cam), rr = p.add(side).subtract(cam);
            if (prevL != null) {
                vertex(vc, m, prevL, r, g, b, prevA);
                vertex(vc, m, prevR, r, g, b, prevA);
                vertex(vc, m, rr, r, g, b, alpha);
                vertex(vc, m, l, r, g, b, alpha);
            }
            prevL = l;
            prevR = rr;
            prevA = alpha;
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 p, float r, float g, float b, float a) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).endVertex();
    }

    private CordRenderer() {}
}

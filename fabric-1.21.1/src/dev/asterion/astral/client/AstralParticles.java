package dev.asterion.astral.client;

import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Glitter around spirits (silver specks, cyan embers, violet specks drawn to the heart) and floating off their cords. */
final class AstralParticles {
    static void tick(Minecraft mc, LocalPlayer me) {
        if (mc.isPaused() || mc.level == null) return;
        boolean viewerAstral = ClientAstral.isLocalAstral();
        RandomSource r = mc.level.random;
        float time = mc.level.getGameTime();
        for (Map.Entry<UUID, ClientAstral.Info> entry : ClientAstral.all()) {
            Player p = mc.level.getPlayerByUUID(entry.getKey());
            if (p == null) continue;
            ClientAstral.Info info = entry.getValue();
            if (info.host != null) continue; // in another's body: nothing gives them away
            boolean self = p == me;
            if (!ClientAstral.canSee(info, self)) continue;
            boolean firstPerson = self && mc.options.getCameraType().isFirstPerson();
            int rate = info.physical ? 3 : 1;

            if (!firstPerson) {
                AABB bb = p.getBoundingBox();
                if (r.nextInt(2 * rate) == 0) {
                    // glitter shed by the spirit, drifting up off its outline
                    sparkle(r, rand(r, bb.minX - 0.15, bb.maxX + 0.15), rand(r, bb.minY, bb.maxY), rand(r, bb.minZ - 0.15, bb.maxZ + 0.15), 0, 0.008, 0, 0.75F);
                }
                if (r.nextInt(5 * rate) == 0) {
                    // cool cyan embers rising from the feet
                    GlitterFx.spawn(rand(r, bb.minX, bb.maxX), rand(r, bb.minY, bb.minY + 0.5), rand(r, bb.minZ, bb.maxZ), 0, 0.02, 0,
                            0.03F, 26, 0.35F, 0.85F, 1.0F, 0.0F);
                }
                if (r.nextInt(3 * rate) == 0) {
                    // violet specks spiralling in toward the spirit's heart
                    Vec3 c = p.position().add(0, 1.1, 0);
                    double a = r.nextDouble() * Math.PI * 2, d = 0.9 + r.nextDouble() * 0.6;
                    Vec3 from = c.add(Math.cos(a) * d, (r.nextDouble() - 0.5) * 1.0, Math.sin(a) * d);
                    Vec3 v = c.subtract(from).scale(0.045);
                    GlitterFx.spawn(from.x, from.y, from.z, v.x - Math.sin(a) * 0.02, v.y, v.z + Math.cos(a) * 0.02, 0.03F, 22, 0.78F, 0.62F, 1.0F, 0.2F);
                }
                double speed = p.position().subtract(p.xo, p.yo, p.zo).length();
                if (speed > 0.25) {
                    sparkle(r, p.xo + (r.nextDouble() - 0.5) * 0.4, p.yo + 0.4 + r.nextDouble() * 1.2, p.zo + (r.nextDouble() - 0.5) * 0.4, 0, 0, 0, 1.0F);
                }
            }

            // motes flowing along the silver cord
            Vec3 a = CordRenderer.bodyAnchor(info, 1.0F);
            Vec3 b = CordRenderer.spiritAnchor(p, 1.0F, firstPerson);
            double len = a.distanceTo(b);
            if (len > 1.5 && r.nextInt(2 * rate) == 0) {
                // glitter floating off the silver cord, slowly, the way dust hangs in a beam of light
                int count = 1 + (int) (len / 32.0);
                for (int i = 0; i < count; i++) {
                    double t = firstPerson ? r.nextDouble() * 0.85 : r.nextDouble();
                    Vec3 at = CordRenderer.point(a, b, t, time);
                    Vec3 next = CordRenderer.point(a, b, Math.min(1.0, t + 0.02), time);
                    Vec3 v = next.subtract(at).normalize().scale(0.012);
                    float tint = r.nextFloat();
                    GlitterFx.spawn(at.x + r.nextGaussian() * 0.08, at.y + r.nextGaussian() * 0.08, at.z + r.nextGaussian() * 0.08,
                            v.x, v.y + 0.004, v.z, 0.03F + r.nextFloat() * 0.035F, 40 + r.nextInt(40),
                            0.85F + 0.15F * tint, 0.85F + 0.1F * tint, 1.0F, r.nextFloat() < 0.3F ? 1.0F : 0.15F);
                }
            }
        }
    }

    /** A silver-white speck of glitter; {@code flare} how readily it flashes into a star. */
    private static void sparkle(RandomSource r, double x, double y, double z, double vx, double vy, double vz, float flare) {
        float tint = r.nextFloat();
        GlitterFx.spawn(x, y, z, vx, vy, vz, 0.03F + r.nextFloat() * 0.03F, 0 + r.nextInt(25), 0.8F + 0.2F * tint, 0.86F + 0.1F * tint, 1.0F,
                r.nextFloat() < 0.35F ? flare : 0.1F);
    }

    private static double rand(RandomSource r, double min, double max) {
        return min + r.nextDouble() * (max - min);
    }

    private AstralParticles() {}
}

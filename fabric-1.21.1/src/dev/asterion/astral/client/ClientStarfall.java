package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.Fx;
import dev.asterion.astral.StarfallEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * A constellation called down ({@link StarfallEntity}), as it is seen: the circle drawn on the ground, the sky torn
 * open above it onto the dark and its stars, the constellation forming there, each star's fall and landing, the stars
 * drawing together and the great star that ends it. Night falls around it while it lasts.
 * <p>
 * The server only keeps the time and says where each star is to land; everything here is light.
 */
public final class ClientStarfall {
    /** Each constellation: its stars on a disc of radius 1, and which of them are joined. Crown, Lantern, Wanderer, Spear, Swan. */
    private static final float[][][] STARS = {
            {{-0.9F, -0.1F}, {-0.6F, 0.45F}, {-0.3F, -0.05F}, {0.0F, 0.55F}, {0.3F, -0.05F}, {0.6F, 0.45F}, {0.9F, -0.1F}},
            {{-0.45F, -0.2F}, {0.0F, 0.2F}, {0.45F, -0.2F}, {0.0F, -0.6F}, {0.0F, 0.65F}, {0.55F, 0.9F}},
            {{-0.9F, -0.4F}, {-0.55F, -0.2F}, {-0.15F, -0.25F}, {0.2F, 0.0F}, {0.15F, 0.5F}, {0.6F, 0.6F}, {0.65F, 0.1F}},
            {{0.0F, 0.95F}, {0.0F, 0.45F}, {0.0F, -0.05F}, {0.0F, -0.5F}, {-0.5F, -0.5F}, {0.5F, -0.5F}, {0.0F, -0.92F}},
            {{0.0F, 0.75F}, {0.0F, 0.25F}, {0.0F, -0.3F}, {0.0F, -0.8F}, {-0.42F, 0.12F}, {-0.88F, 0.42F}, {0.42F, 0.12F}, {0.88F, 0.42F}},
    };
    private static final int[][][] LINES = {
            {{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {5, 6}, {6, 0}},
            {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {1, 4}, {4, 5}},
            {{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {5, 6}, {6, 3}},
            {{0, 1}, {1, 2}, {2, 3}, {3, 6}, {4, 3}, {3, 5}},
            {{0, 1}, {1, 2}, {2, 3}, {1, 4}, {4, 5}, {1, 6}, {6, 7}},
    };
    private static final float[][] TINT = {{0.4F, 0.85F, 1.0F}, {1.0F, 0.55F, 0.85F}, {0.55F, 0.75F, 1.0F}, {1.0F, 0.86F, 0.55F}, {0.75F, 0.58F, 1.0F}};

    private static final class Meteor {
        double fx, fy, fz, tx, ty, tz;
        int age, life;
        boolean great;
        float[] c;
        float radius, height;

        /** How far along its fall it is, gathering speed all the way down. */
        float along(float pt) {
            float f = Mth.clamp((age + pt) / life, 0.0F, 1.0F);
            return f * f * (0.4F + 0.6F * f);
        }
    }

    private static final List<Meteor> METEORS = new ArrayList<>();

    private ClientStarfall() {}

    private static int shape(StarfallEntity e) {
        return Math.floorMod(e.shape(), STARS.length);
    }

    /** How wide the sky opens. */
    private static float gate(StarfallEntity e) {
        return Math.max(8.0F, e.radius());
    }

    /** How far the whole thing has come and not yet gone, 0 to 1. */
    private static float show(StarfallEntity e, float age) {
        float in = Mth.clamp(age / 16.0F, 0.0F, 1.0F);
        return in * in * (3.0F - 2.0F * in) * Mth.clamp((e.endAt() - age) / 40.0F, 0.0F, 1.0F);
    }

    /** The same for the open sky, which closes soon after the great star has landed. */
    private static float skyShow(StarfallEntity e, float age) {
        float after = age - (e.greatAt() + StarfallEntity.GREAT_FALL);
        return show(e, age) * (after <= 0.0F ? 1.0F : Mth.clamp(1.0F - (after - 30.0F) / 50.0F, 0.0F, 1.0F));
    }

    /** How far the constellation has drawn together into one star, 0 to 1. */
    private static float gathered(StarfallEntity e, float age) {
        float g = Mth.clamp((age - e.gatherAt()) / (float) StarfallEntity.GATHER, 0.0F, 1.0F);
        return g * g * (3.0F - 2.0F * g);
    }

    /** Where star {@code i} of the constellation hangs. */
    private static Vec3 node(StarfallEntity e, int i, float age) {
        float[][] pts = STARS[shape(e)];
        float[] q = pts[Math.floorMod(i, pts.length)];
        float rot = e.getId() * 0.7F, c = Mth.cos(rot), s = Mth.sin(rot);
        float k = gate(e) * 0.82F * (1.0F - gathered(e, age));
        return new Vec3(e.getX() + (q[0] * c - q[1] * s) * k, e.getY() + e.height(), e.getZ() + (q[0] * s + q[1] * c) * k);
    }

    /** When star {@code k} first shows, in ticks. */
    private static float appears(StarfallEntity e, int k) {
        return 5.0F + k * (StarfallEntity.CALL - 14.0F) / STARS[shape(e)].length;
    }

    /** How brightly star {@code k} is flaring from having just sent a star down, 0 to 1. */
    private static float flaring(StarfallEntity e, int k, float age) {
        int m = STARS[shape(e)].length, n = e.stars();
        float best = 0.0F;
        for (int i = k; i < n; i += m) {
            float since = age - (StarfallEntity.CALL + i * StarfallEntity.GAP);
            if (since >= -3.0F && since < 12.0F) best = Math.max(best, since < 0.0F ? (since + 3.0F) / 3.0F : 1.0F - since / 12.0F);
        }
        return best;
    }

    private static StarfallEntity nearest(Minecraft mc, double x, double y, double z) {
        StarfallEntity best = null;
        double bd = Double.MAX_VALUE;
        for (StarfallEntity e : mc.level.getEntitiesOfClass(StarfallEntity.class, new AABB(x - 64, y - 64, z - 64, x + 64, y + 64, z + 64))) {
            double d = e.distanceToSqr(x, y, z);
            if (d < bd) {
                bd = d;
                best = e;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ what the server says

    static void handle(int kind, double x, double y, double z, float arg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        StarfallEntity e = nearest(mc, x, y, z);
        float[] tint = e != null ? TINT[shape(e)] : Vfx.VIOLET;
        if (kind == Fx.STAR_FALL) {
            int i = Math.round(arg);
            Vec3 from = e != null ? node(e, i, e.tickCount) : new Vec3(x, y + 30.0, z);
            Meteor m = new Meteor();
            m.fx = from.x;
            m.fy = from.y;
            m.fz = from.z;
            m.tx = x;
            m.ty = y;
            m.tz = z;
            m.life = StarfallEntity.FALL;
            m.c = i % 3 == 2 ? Vfx.WHITE : tint;
            METEORS.add(m);
            // the star flares as it leaves the sky, and a ring closes on where it will land
            Vfx.star(from.x, from.y, from.z, 6.0F, 10, Vfx.WHITE, 1.0F).spin(0.09F);
            Vfx.glow(from.x, from.y, from.z, 2.8F, 9, tint, 0.85F);
            Vfx.rays(from.x, from.y, from.z, 4.0F, 9, 9, tint, 0.7F);
            Vfx.ring(from.x, from.y - 0.5, from.z, 0.3F, 4.5F, 0.35F, 12, Vfx.WHITE, 0.8F).facing(x - from.x, y - from.y, z - from.z);
            Vfx.ring(Mth.lerp(0.3, from.x, x), Mth.lerp(0.3, from.y, y), Mth.lerp(0.3, from.z, z), 0.3F, 3.0F, 0.3F, 12, tint, 0.7F).facing(x - from.x, y - from.y, z - from.z).after(4);
            Vfx.ring(x, y + 0.08, z, 3.4F, 0.4F, 0.4F, StarfallEntity.FALL + 1, tint, 0.9F).hold();
            Vfx.ring(x, y + 0.08, z, 2.2F, 0.3F, 0.25F, StarfallEntity.FALL + 1, Vfx.WHITE, 0.7F).hold();
        } else if (kind == Fx.STAR_GATHER) {
            double gy = y + (e != null ? e.height() : 30.0);
            Vfx.rays(x, gy, z, 9.0F, 16, StarfallEntity.GATHER, tint, 0.6F).hold();
            Vfx.ring(x, gy, z, e != null ? gate(e) * 1.3F : 12.0F, 0.6F, 1.2F, StarfallEntity.GATHER, Vfx.WHITE, 0.7F).hold();
            ScreenFx.shake(0.25F * ScreenFx.near(x, y, z, 64.0));
        } else if (kind == Fx.STAR_GREAT) {
            Meteor m = new Meteor();
            m.fx = x;
            m.fy = y + (e != null ? e.height() : 30.0);
            m.fz = z;
            m.tx = x;
            m.ty = y;
            m.tz = z;
            m.life = StarfallEntity.GREAT_FALL;
            m.great = true;
            m.c = tint;
            m.radius = e != null ? e.radius() : 12.0F;
            m.height = e != null ? e.height() : 30.0F;
            METEORS.add(m);
            Vfx.star(m.fx, m.fy, m.fz, 16.0F, 12, Vfx.WHITE, 1.0F).spin(0.1F);
            Vfx.dome(m.fx, m.fy, m.fz, 1.0F, 9.0F, 12, tint, 0.6F);
            ScreenFx.shake(0.5F * ScreenFx.near(x, y, z, 80.0));
        }
    }

    // ------------------------------------------------------------------ ticking

    static void tick(Minecraft mc, LocalPlayer pl) {
        if (mc.level == null || mc.isPaused()) return;
        RandomSource r = mc.level.random;
        for (StarfallEntity e : mc.level.getEntitiesOfClass(StarfallEntity.class, pl.getBoundingBox().inflate(256.0))) {
            int age = e.tickCount;
            float show = show(e, age), sky = skyShow(e, age);
            float rad = e.radius(), h = e.height(), g = gate(e);
            float[] tint = TINT[shape(e)];
            double x = e.getX(), y = e.getY(), z = e.getZ();
            ScreenFx.night(show * ScreenFx.within(x, y, z, 120.0, 190.0), 0.0F);
            if (sky > 0.05F) ScreenFx.gate(x, y + h, z, g * sky);
            // the circle and the open sky light the land between them, the sky brighter as it draws together
            float flicker = 0.9F + 0.1F * Mth.sin(age * 0.8F);
            ScreenFx.lamp(e, x, y + 5.0, z, rad * 2.8F, tint, 0.85F * show * flicker, 0.35F);
            ScreenFx.lamp(TINT[shape(e)], x, y + h - 3.0, z, h * 2.1F, Vfx.WHITE, sky * (0.55F + 1.1F * gathered(e, age)), 0.5F);
            if (age == 1) {
                // the call: the circle strikes outward, and a beam goes up to open the sky
                Vfx.pulse(x, y, z, 2.0F, tint);
                Vfx.ring(x, y + 0.08, z, 0.5F, rad * 1.25F, 1.4F, 26, tint, 0.85F);
                Vfx.pillar(x, y, z, h, 1.3F, 30, tint, 0.7F);
                Vfx.helix(x, y, z, h, 1.6F, 2, 34, Vfx.WHITE, 0.5F);
                Vfx.dome(x, y + h, z, 0.5F, g * 1.3F, 22, tint, 0.5F).after(8);
                Vfx.star(x, y + h, z, 9.0F, 14, Vfx.WHITE, 0.9F).after(8);
                ScreenFx.wave(x, y, z, 110.0F, 50, tint, 0.8F);
                ScreenFx.shock(x, y, z, 0.6F * ScreenFx.near(x, y, z, 64.0), 22);
            }
            if (show < 0.15F) continue;
            // stardust sifting down out of the open sky
            for (int i = Vfx.n(sky > 0.3F ? 7 : 0); i > 0; i--) {
                double a = r.nextDouble() * Math.PI * 2, d = g * 1.15 * Math.sqrt(r.nextDouble());
                boolean w = r.nextInt(3) == 0;
                GlitterFx.emit(x + Math.cos(a) * d, y + h - 0.4, z + Math.sin(a) * d, 0, -0.05 - r.nextDouble() * 0.09, 0,
                        0.04F + r.nextFloat() * 0.05F, 50 + r.nextInt(60), w ? 1.0F : tint[0], w ? 1.0F : tint[1], w ? 1.0F : tint[2], r.nextFloat() < 0.4F ? 1.0F : 0.2F)
                        .fly(0.995F, 0.0008F);
            }
            // light lifting off the circle, and sparks running round its rim
            for (int i = Vfx.n(5); i > 0; i--) {
                double a = r.nextDouble() * Math.PI * 2, d = rad * Math.sqrt(r.nextDouble());
                GlitterFx.emit(x + Math.cos(a) * d, y + 0.1, z + Math.sin(a) * d, 0, 0.03 + r.nextDouble() * 0.07, 0,
                        0.03F + r.nextFloat() * 0.04F, 30 + r.nextInt(40), tint[0], tint[1], tint[2], r.nextFloat() < 0.3F ? 1.0F : 0.1F).fly(0.985F, -0.0006F);
            }
            for (int i = Vfx.n(4); i > 0; i--) {
                double a = r.nextDouble() * Math.PI * 2;
                GlitterFx.emit(x + Math.cos(a) * rad, y + 0.1, z + Math.sin(a) * rad, -Math.sin(a) * 0.12, 0.05 + r.nextDouble() * 0.1, Math.cos(a) * 0.12,
                        0.035F + r.nextFloat() * 0.03F, 12 + r.nextInt(14), 1.0F, 1.0F, 1.0F, 0.3F).fly(0.94F, 0.0F).streak(1.5F).cool(tint[0], tint[1], tint[2]);
            }
            int landed = e.greatAt() + StarfallEntity.GREAT_FALL;
            if (age > landed && age < e.endAt() - 20) {
                // afterglow: the struck ground burns with starlight, and the last of the sky comes down as rain
                Vfx.embers(x, y, z, 8, rad * 0.85, 0.1, r.nextInt(3) == 0 ? Vfx.WHITE : tint);
                for (int i = Vfx.n(10); i > 0; i--) {
                    double a = r.nextDouble() * Math.PI * 2, d = rad * Math.sqrt(r.nextDouble());
                    GlitterFx.emit(x + Math.cos(a) * d, y + h * (0.3 + 0.7 * r.nextDouble()), z + Math.sin(a) * d, 0, -0.9 - r.nextDouble() * 0.6, 0,
                            0.035F + r.nextFloat() * 0.03F, 30, 1.0F, 1.0F, 1.0F, 0.0F).fly(1.0F, 0.0F).streak(3.0F).cool(tint[0], tint[1], tint[2]).wander(0.0F);
                }
                if ((age - landed) % 9 == 0 && age < landed + 60) {
                    double a = r.nextDouble() * Math.PI * 2, d = rad * (0.2 + 0.7 * r.nextDouble());
                    Vfx.pillar(x + Math.cos(a) * d, y, z + Math.sin(a) * d, 5.0F + r.nextFloat() * 6.0F, 0.35F, 16, tint, 0.6F);
                    Vfx.bolt(x, y + 0.3, z, x + Math.cos(a) * d, y + 0.3, z + Math.sin(a) * d, 0.05F, 7, tint, 0.7F);
                }
            }
            if (age >= e.gatherAt() && age < e.greatAt()) {
                // drawing together: the sky's light pours in to the heart of the constellation
                Vfx.implode(x, y + h, z, 16, g * 1.3, Vfx.WHITE);
                Vfx.implode(x, y + h, z, 8, g * 1.6, tint);
                ScreenFx.shake(0.12F * gathered(e, age) * ScreenFx.near(x, y, z, 64.0));
            }
        }
        for (int i = METEORS.size() - 1; i >= 0; i--) {
            Meteor m = METEORS.get(i);
            wake(m, r);
            float s = m.along(1.0F);
            ScreenFx.lamp(m, Mth.lerp(s, m.fx, m.tx), Mth.lerp(s, m.fy, m.ty) + 1.0, Mth.lerp(s, m.fz, m.tz), m.great ? 60.0F : 22.0F, m.great ? Vfx.WHITE : m.c, m.great ? 1.8F : 1.2F, 0.8F);
            if (++m.age >= m.life) {
                METEORS.remove(i);
                land(m, r);
            }
        }
    }

    /** What a falling star sheds: sparks torn off behind it, and stardust that hangs where it passed. */
    private static void wake(Meteor m, RandomSource r) {
        double dx = m.tx - m.fx, dy = m.ty - m.fy, dz = m.tz - m.fz;
        double len = Math.max(1.0E-3, Math.sqrt(dx * dx + dy * dy + dz * dz));
        float s0 = m.along(0.0F), s1 = m.along(1.0F), big = m.great ? 3.0F : 1.0F;
        for (int i = Vfx.n(m.great ? 40 : 12); i > 0; i--) {
            double f = Mth.lerp(r.nextFloat(), s0, s1);
            double px = m.fx + dx * f + r.nextGaussian() * 0.18 * big, py = m.fy + dy * f + r.nextGaussian() * 0.18 * big, pz = m.fz + dz * f + r.nextGaussian() * 0.18 * big;
            double back = 0.05 + r.nextDouble() * 0.3;
            GlitterFx.emit(px, py, pz, -dx / len * back + r.nextGaussian() * 0.07 * big, -dy / len * back + r.nextGaussian() * 0.07 * big, -dz / len * back + r.nextGaussian() * 0.07 * big,
                    (0.04F + r.nextFloat() * 0.05F) * (m.great ? 1.6F : 1.0F), 10 + r.nextInt(18), 1.0F, 1.0F, 1.0F, 0.3F)
                    .fly(0.92F, 0.008F).streak(1.6F).cool(m.c[0], m.c[1], m.c[2]);
        }
        for (int i = Vfx.n(m.great ? 14 : 4); i > 0; i--) {
            double f = Mth.lerp(r.nextFloat(), s0, s1);
            GlitterFx.emit(m.fx + dx * f + r.nextGaussian() * 0.25 * big, m.fy + dy * f + r.nextGaussian() * 0.25 * big, m.fz + dz * f + r.nextGaussian() * 0.25 * big,
                    r.nextGaussian() * 0.01, -0.01, r.nextGaussian() * 0.01, 0.04F + r.nextFloat() * 0.05F, 35 + r.nextInt(50), m.c[0], m.c[1], m.c[2], 1.0F);
        }
    }

    private static void land(Meteor m, RandomSource r) {
        if (!m.great) {
            Vfx.impact(m.tx, m.ty, m.tz, 1.0F, m.c);
            Vfx.bolt(m.fx, m.fy, m.fz, m.tx, m.ty, m.tz, 0.07F, 7, m.c, 0.65F);
            ScreenFx.blast(m.tx, m.ty, m.tz, 0.5F, 52.0, m.c);
            return;
        }
        float rad = m.radius;
        Vfx.impact(m.tx, m.ty, m.tz, 2.8F, m.c);
        Vfx.pillar(m.tx, m.ty, m.tz, m.height + 8.0F, 3.4F, 44, Vfx.WHITE, 1.0F);
        Vfx.pillar(m.tx, m.ty, m.tz, m.height + 8.0F, 6.5F, 32, m.c, 0.6F);
        Vfx.helix(m.tx, m.ty, m.tz, m.height * 0.85F, 3.8F, 3, 44, m.c, 0.8F);
        Vfx.helix(m.tx, m.ty, m.tz, m.height * 0.6F, 6.0F, 2, 36, Vfx.WHITE, 0.4F);
        for (int k = 0; k < 4; k++) {
            Vfx.ring(m.tx, m.ty + 0.08, m.tz, 0.5F, rad * (1.2F + 0.5F * k), 2.2F, 22 + 8 * k, k % 2 == 0 ? m.c : Vfx.WHITE, 0.85F).after(k * 3);
        }
        Vfx.dome(m.tx, m.ty, m.tz, 1.0F, rad * 1.1F, 22, m.c, 0.65F).half();
        Vfx.dome(m.tx, m.ty, m.tz, 1.0F, rad * 1.8F, 36, Vfx.WHITE, 0.25F).half().after(3);
        Vfx.cracks(m.tx, m.ty + 0.05, m.tz, rad, 18, 100, m.c, 1.0F);
        Vfx.sigil(m.tx, m.ty + 0.07, m.tz, rad * 0.5F, 60, Vfx.WHITE, 0.9F).spin(0.05F);
        Vfx.sparks(m.tx, m.ty + 1.0, m.tz, 420, 1.15, m.c, 0.03F);
        Vfx.spray(m.tx, m.ty + 0.2, m.tz, 260, 1.25, Vfx.WHITE);
        Vfx.embers(m.tx, m.ty, m.tz, 220, rad * 0.8, 0.09, m.c);
        Vfx.dust(m.tx, m.ty + 3.0, m.tz, 220, rad * 0.7, 0.06, Vfx.WHITE, 1.0F);
        // lightning thrown out over the ground, and the ring of the circle bursting where it stood
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * (i + r.nextDouble() * 0.6) / 12, d = rad * (0.7 + r.nextDouble() * 0.5);
            Vfx.bolt(m.tx, m.ty + 0.4, m.tz, m.tx + Math.cos(a) * d, m.ty + 0.3 + r.nextDouble() * 2.5, m.tz + Math.sin(a) * d, 0.09F, 9 + r.nextInt(8), m.c, 0.9F).after(r.nextInt(6));
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8;
            Vfx.pillar(m.tx + Math.cos(a) * rad * 0.75, m.ty, m.tz + Math.sin(a) * rad * 0.75, 7.0F, 0.6F, 20, m.c, 0.7F).after(4 + i);
            Vfx.sparks(m.tx + Math.cos(a) * rad * 0.75, m.ty + 0.4, m.tz + Math.sin(a) * rad * 0.75, 30, 0.45, Vfx.WHITE, 0.03F);
        }
        ScreenFx.blast(m.tx, m.ty, m.tz, 1.3F, 120.0, Vfx.WHITE);
        ScreenFx.flare(m.tx, m.ty + 9.0, m.tz, 95.0F, m.c, 1.7F, 60);
        ScreenFx.wave(m.tx, m.ty, m.tz, 190.0F, 64, m.c, 1.2F);
        ScreenFx.blur(0.9F * ScreenFx.near(m.tx, m.ty, m.tz, 70.0));
    }

    static void reset() {
        METEORS.clear();
    }

    // ------------------------------------------------------------------ drawing

    static void render(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        List<StarfallEntity> all = mc.level.getEntitiesOfClass(StarfallEntity.class, mc.player.getBoundingBox().inflate(256.0));
        if (all.isEmpty() && METEORS.isEmpty()) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f m = ps.last().pose();
        if (!all.isEmpty()) {
            // the dark of the open sky first: its light is added over it
            Vfx.Pen ink = new Vfx.Pen(buffers.getBuffer(AstralRenderTypes.INK), m, cam);
            for (StarfallEntity e : all) {
                float a = 0.9F * skyShow(e, e.tickCount + pt), g = gate(e);
                double y = e.getY() + e.height();
                Vfx.band(ink, e.getX(), y, e.getZ(), Vfx.FLAT, 0.0F, g * 0.95F, 0.012F, 0.008F, 0.045F, a, a, 0.0F, Mth.TWO_PI);
                Vfx.band(ink, e.getX(), y, e.getZ(), Vfx.FLAT, g * 0.95F, g * 1.32F, 0.012F, 0.008F, 0.045F, a, 0.0F, 0.0F, Mth.TWO_PI);
            }
            buffers.endBatch(AstralRenderTypes.INK);
        }
        Vfx.Pen p = new Vfx.Pen(buffers.getBuffer(AstralRenderTypes.CORD), m, cam);
        for (StarfallEntity e : all) light(p, e, pt, mc);
        for (Meteor me : METEORS) trail(p, me, pt);
        buffers.endBatch(AstralRenderTypes.CORD);
        VertexConsumer vc = buffers.getBuffer(GlitterFx.renderType());
        for (StarfallEntity e : all) sprites(vc, m, cam, e, pt);
        for (Meteor me : METEORS) {
            float f = me.along(pt), big = me.great ? 3.4F : 1.0F;
            float x = (float) (Mth.lerp(f, me.fx, me.tx) - p.cx), y = (float) (Mth.lerp(f, me.fy, me.ty) - p.cy), z = (float) (Mth.lerp(f, me.fz, me.tz) - p.cz);
            Vfx.starSprite(vc, m, cam, x, y, z, 3.6F * big, (me.age + pt) * 0.35F, me.c[0], me.c[1], me.c[2], 1.0F);
            Vfx.starSprite(vc, m, cam, x, y, z, 1.8F * big, -(me.age + pt) * 0.2F, 1.0F, 1.0F, 1.0F, 1.0F);
        }
        buffers.endBatch(GlitterFx.renderType());
    }

    /** A falling star's tail and the blaze at its head. */
    private static void trail(Vfx.Pen p, Meteor m, float pt) {
        float f = m.along(pt), big = m.great ? 3.2F : 1.0F;
        double dx = m.tx - m.fx, dy = m.ty - m.fy, dz = m.tz - m.fz;
        double len = Math.max(1.0E-3, Math.sqrt(dx * dx + dy * dy + dz * dz));
        double hx = m.fx + dx * f, hy = m.fy + dy * f, hz = m.fz + dz * f;
        double tail = Math.min(len * f, m.great ? 34.0 : 22.0) / len;
        double qx = hx - dx * tail, qy = hy - dy * tail, qz = hz - dz * tail;
        Vfx.line(p, hx, hy, hz, qx, qy, qz, 1.5F * big, m.c[0], m.c[1], m.c[2], 0.22F, 0.0F);
        Vfx.line(p, hx, hy, hz, qx, qy, qz, 0.7F * big, m.c[0], m.c[1], m.c[2], 0.55F, 0.0F);
        Vfx.line(p, hx, hy, hz, qx, qy, qz, 0.26F * big, Math.min(1.0F, m.c[0] + 0.3F), Math.min(1.0F, m.c[1] + 0.3F), 1.0F, 0.85F, 0.0F);
        Vfx.line(p, hx, hy, hz, qx, qy, qz, 0.09F * big, 1.0F, 1.0F, 1.0F, 1.0F, 0.0F);
        Vfx.ball(p, hx, hy, hz, 2.0F * big, m.c[0], m.c[1], m.c[2], 0.6F);
        Vfx.ball(p, hx, hy, hz, 0.55F * big, 1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Everything of a constellation that is plain light: circle, rim of the sky, shafts, the lines between its stars, marks on its enemies. */
    private static void light(Vfx.Pen p, StarfallEntity e, float pt, Minecraft mc) {
        float age = e.tickCount + pt, show = show(e, age), sky = skyShow(e, age);
        if (show <= 0.003F) return;
        float rad = e.radius(), h = e.height(), g = gate(e);
        float[] c = TINT[shape(e)];
        double x = e.getX(), y = e.getY(), z = e.getZ(), gy = y + h;
        int count = STARS[shape(e)].length;
        float gather = gathered(e, age);

        // the circle on the ground: a great one, and a second turning inside it
        Vfx.circle(p, x, y + 0.06, z, rad, count, e.getId() + age * 0.012F, c[0], c[1], c[2], 0.95F, age, show);
        Vfx.circle(p, x, y + 0.07, z, rad * 0.4F, 5, -age * 0.035F, 1.0F, 1.0F, 1.0F, 0.6F, Math.max(0.0F, age - 6.0F), show);

        // the ground under it glows, brightest at the rim
        Vfx.flatDisc(p, x, y + 0.04, z, rad, c[0], c[1], c[2], 0.09F * show);
        Vfx.band(p, x, y + 0.05, z, Vfx.FLAT, rad * 0.9F, rad, c[0], c[1], c[2], 0.0F, 0.3F * show, 0.0F, Mth.TWO_PI);
        Vfx.band(p, x, y + 0.05, z, Vfx.FLAT, rad, rad * 1.12F, c[0], c[1], c[2], 0.3F * show, 0.0F, 0.0F, Mth.TWO_PI);
        // and a wall of light stands on it, low, breathing
        for (int i = 0; i < 48; i++) {
            float th = Mth.TWO_PI * i / 48 + age * 0.004F;
            float up = 1.6F + 1.4F * Mth.sin(age * 0.09F + i * 1.3F);
            double wx = x + Math.cos(th) * rad, wz = z + Math.sin(th) * rad;
            Vfx.line(p, wx, y, wz, wx, y + up, wz, rad * 0.14F, c[0], c[1], c[2], 0.16F * show, 0.0F);
        }

        // a second circle written on the sky itself, round the opening, and curtains of light hanging from it
        Vfx.circle(p, x, gy + 0.1, z, g * 1.62F, count, -age * 0.008F - e.getId(), c[0], c[1], c[2], 0.9F, age, sky);
        for (int i = 0; i < 36; i++) {
            float th = Mth.TWO_PI * i / 36 - age * 0.006F;
            float len = h * (0.2F + 0.12F * Mth.sin(age * 0.06F + i * 1.7F) + 0.08F * Mth.sin(age * 0.11F + i * 0.6F));
            double wx = x + Math.cos(th) * g * 1.25, wz = z + Math.sin(th) * g * 1.25;
            float wa = sky * (0.16F + 0.08F * Mth.sin(age * 0.13F + i * 2.3F));
            Vfx.line(p, wx, gy, wz, wx, gy - len, wz, g * 0.2F, c[0], c[1], c[2], wa, 0.0F);
        }

        // the rim of the open sky: two rings, marks, and arcs of light running round it
        float rot = age * 0.02F;
        Vfx.hoop(p, x, gy, z, Vfx.FLAT, g * 1.24F, g * 0.03F, c[0], c[1], c[2], sky, 0.0F, Mth.TWO_PI);
        Vfx.hoop(p, x, gy, z, Vfx.FLAT, g * 1.24F, g * 0.008F, 1.0F, 1.0F, 1.0F, sky, 0.0F, Mth.TWO_PI);
        Vfx.hoop(p, x, gy, z, Vfx.FLAT, g * 1.36F, g * 0.012F, c[0], c[1], c[2], sky * 0.7F, 0.0F, Mth.TWO_PI);
        for (int i = 0; i < 8; i++) {
            float a0 = rot * (i % 2 == 0 ? 1.0F : -1.6F) + Mth.TWO_PI * i / 8;
            Vfx.band(p, x, gy, z, Vfx.FLAT, g * 1.27F, g * 1.33F, 1.0F, 1.0F, 1.0F, sky * 0.9F, sky * 0.9F, a0, a0 + 0.45F);
        }
        for (int i = 0; i < 40; i++) {
            float th = -rot + Mth.TWO_PI * i / 40;
            float r0 = g * (i % 5 == 0 ? 1.08F : 1.15F), r1 = g * 1.22F;
            Vfx.flatLine(p, x + Math.cos(th) * r0, gy, z + Math.sin(th) * r0, x + Math.cos(th) * r1, gy, z + Math.sin(th) * r1, g * 0.012F, c[0], c[1], c[2], sky * 0.9F);
        }

        // shafts of starlight from the sky to the circle
        for (int i = 0; i < 10; i++) {
            float th = rot * 0.6F + Mth.TWO_PI * i / 10;
            double sx = x + Math.cos(th) * g * 0.8, sz = z + Math.sin(th) * g * 0.8;
            float a = sky * (0.1F + 0.06F * Mth.sin(age * 0.11F + i * 2.1F));
            Vfx.line(p, sx, gy, sz, sx, y, sz, 1.1F, c[0], c[1], c[2], a, a * 0.25F);
        }
        Vfx.line(p, x, gy, z, x, y, z, 2.4F, c[0], c[1], c[2], sky * 0.1F, sky * 0.05F);

        // the constellation: each line drawn once the stars at both its ends are out
        for (int[] l : LINES[shape(e)]) {
            float from = Math.max(appears(e, l[0]), appears(e, l[1])) + 2.0F;
            float drawn = Mth.clamp((age - from) / 7.0F, 0.0F, 1.0F);
            if (drawn <= 0.0F) continue;
            Vec3 a = node(e, l[0], age), b = node(e, l[1], age);
            double bx = a.x + (b.x - a.x) * drawn, bz = a.z + (b.z - a.z) * drawn;
            float la = sky * (0.75F + 0.25F * Mth.sin(age * 0.3F)) * (1.0F + gather);
            Vfx.line(p, a.x, a.y, a.z, bx, b.y, bz, 0.22F, c[0], c[1], c[2], la * 0.6F, la * 0.6F);
            Vfx.line(p, a.x, a.y, a.z, bx, b.y, bz, 0.06F, 1.0F, 1.0F, 1.0F, la, la);
        }
        for (int k = 0; k < count; k++) {
            float out = Mth.clamp((age - appears(e, k)) / 5.0F, 0.0F, 1.0F);
            if (out <= 0.0F) continue;
            Vec3 n = node(e, k, age);
            float fl = flaring(e, k, age);
            Vfx.ball(p, n.x, n.y, n.z, 0.9F + 1.6F * fl, c[0], c[1], c[2], sky * out * (0.5F + 0.5F * fl));
        }
        if (gather > 0.0F) {
            // the heart they draw into: a ball of light and a wheel of rays, swelling
            Vfx.ball(p, x, gy, z, 1.5F + 5.0F * gather, 1.0F, 1.0F, 1.0F, sky * gather);
            Vfx.ball(p, x, gy, z, 3.0F + 9.0F * gather, c[0], c[1], c[2], sky * gather * 0.6F);
        }

        // every enemy under it is marked
        if (age < e.greatAt() + StarfallEntity.GREAT_FALL) {
            AABB box = new AABB(x - rad, y - 8.0, z - rad, x + rad, y + 24.0, z + rad);
            for (LivingEntity t : mc.level.getEntitiesOfClass(LivingEntity.class, box, t -> t instanceof Enemy && t.isAlive())) {
                Vec3 at = t.getPosition(pt);
                double dx = at.x - x, dz = at.z - z;
                if (dx * dx + dz * dz > rad * rad) continue;
                float mr = t.getBbWidth() * 0.7F + 0.45F, ma = show * (0.7F + 0.3F * Mth.sin(age * 0.5F));
                Vfx.hoop(p, at.x, at.y + 0.08, at.z, Vfx.FLAT, mr, 0.05F, c[0], c[1], c[2], ma, 0.0F, Mth.TWO_PI);
                for (int i = 0; i < 4; i++) {
                    float th = age * 0.12F + Mth.HALF_PI * i;
                    Vfx.flatLine(p, at.x + Math.cos(th) * mr * 0.7, at.y + 0.08, at.z + Math.sin(th) * mr * 0.7, at.x + Math.cos(th) * mr * 1.45, at.y + 0.08, at.z + Math.sin(th) * mr * 1.45,
                            0.05F, 1.0F, 1.0F, 1.0F, ma);
                }
                Vfx.line(p, at.x, at.y + t.getBbHeight(), at.z, at.x, at.y + t.getBbHeight() + 5.0, at.z, 0.08F, c[0], c[1], c[2], ma * 0.5F, 0.0F);
            }
        }
    }

    /** The stars themselves: the field in the open sky, and the constellation's own. */
    private static void sprites(VertexConsumer vc, Matrix4f m, Camera cam, StarfallEntity e, float pt) {
        float age = e.tickCount + pt, sky = skyShow(e, age);
        if (sky <= 0.003F) return;
        Vec3 c = cam.getPosition();
        float g = gate(e), gather = gathered(e, age);
        float[] tint = TINT[shape(e)];
        double gy = e.getY() + e.height();
        int seed = e.getId() * 977;
        for (int i = 0; i < 220; i++) {
            float th = Vfx.h(seed + i * 3) * Mth.TWO_PI, d = g * 1.18F * Mth.sqrt(Vfx.h(seed + i * 3 + 1));
            float tw = (float) Math.pow(0.5 + 0.5 * Math.sin(age * (0.08 + 0.2 * Vfx.h(seed + i * 3 + 2)) + i), 3.0);
            float x = (float) (e.getX() + Math.cos(th) * d - c.x), y = (float) (gy - 0.05 - c.y), z = (float) (e.getZ() + Math.sin(th) * d - c.z);
            boolean bright = i % 9 == 0;
            GlitterFx.sprite(vc, m, cam, x, y, z, bright ? 0.55F : 0.22F + 0.2F * tw, bright, bright ? tint[0] : 0.85F, bright ? tint[1] : 0.9F, 1.0F, sky * (0.35F + 0.65F * tw));
        }
        int count = STARS[shape(e)].length;
        for (int k = 0; k < count; k++) {
            float out = Mth.clamp((age - appears(e, k)) / 5.0F, 0.0F, 1.0F);
            if (out <= 0.0F) continue;
            Vec3 n = node(e, k, age);
            float fl = flaring(e, k, age), burst = 1.0F + 1.5F * (1.0F - out);
            float x = (float) (n.x - c.x), y = (float) (n.y - c.y), z = (float) (n.z - c.z);
            Vfx.starSprite(vc, m, cam, x, y, z, (2.0F + 3.2F * fl) * burst, age * 0.03F + k, tint[0], tint[1], tint[2], sky * out);
            Vfx.starSprite(vc, m, cam, x, y, z, (1.0F + 1.4F * fl) * burst, -age * 0.05F + k, 1.0F, 1.0F, 1.0F, sky * out);
        }
        if (gather > 0.0F) {
            float x = (float) (e.getX() - c.x), y = (float) (gy - c.y), z = (float) (e.getZ() - c.z);
            Vfx.starSprite(vc, m, cam, x, y, z, 5.0F + 16.0F * gather, age * 0.12F, 1.0F, 1.0F, 1.0F, sky * gather);
            Vfx.starSprite(vc, m, cam, x, y, z, 3.0F + 9.0F * gather, -age * 0.2F, tint[0], tint[1], tint[2], sky * gather);
        }
    }
}

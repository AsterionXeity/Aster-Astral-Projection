package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.Fx;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws the effects the server announces ({@link Fx}): bursts and streams of glitter, and soft flashes of light, in the
 * colour of the power: cyan for the spirit, violet for telekinesis. Also the teleport's target marker, a column of light.
 */
public final class ClientFx {
    private static final float[] CYAN = {0.45F, 0.9F, 1.0F}, VIOLET = {0.75F, 0.58F, 1.0F}, PINK = {0.95F, 0.62F, 1.0F}, WHITE = {0.92F, 0.96F, 1.0F};

    private record Flash(Vec3 pos, long t0, int life, double radius, float r, float g, float b, float a) {}

    private static final List<Flash> FLASHES = new ArrayList<>();

    public static void handle(AstralNetwork.FxPayload p) {
        play(p.kind(), p.x(), p.y(), p.z(), p.arg());
    }

    /** One effect, here and now. */
    public static void play(int kind, double x, double y, double z, float arg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        RandomSource r = mc.level.random;
        switch (kind) {
            case Fx.PLANE -> {
                // a step between the planes: the air rings like struck glass in the colour of the plane stepped onto
                float[] c = arg >= 2 ? CYAN : arg >= 1 ? VIOLET : PINK;
                burst(r, x, y + 1.0, z, 60, 0.05, 0.18, c, 0.6F);
                flash(x, y + 1.0, z, 1.6, c, 0.6F, 10);
                Vfx.ring(x, y + 0.06, z, 0.3F, 4.5F, 0.7F, 18, c, 0.7F);
                Vfx.ring(x, y + 1.0, z, 0.2F, 3.0F, 0.4F, 14, Vfx.WHITE, 0.5F).facing(1, 0, 0);
                Vfx.ring(x, y + 1.0, z, 0.2F, 3.0F, 0.4F, 14, Vfx.WHITE, 0.5F).facing(0, 0, 1);
                Vfx.dome(x, y + 1.0, z, 0.3F, 3.2F, 14, c, 0.45F);
                Vfx.star(x, y + 1.0, z, 3.0F, 9, Vfx.WHITE, 0.8F);
                Vfx.dust(x, y + 1.0, z, 40, 1.6, 0.04, c, 1.0F);
                ScreenFx.chroma(0.5F * ScreenFx.near(x, y, z, 12.0));
                ScreenFx.shock(x, y + 1.0, z, 0.5F * ScreenFx.near(x, y, z, 24.0), 16);
            }
            case Fx.PROJECT_OUT, Fx.PROJECT_IN -> {
                boolean out = kind == Fx.PROJECT_OUT;
                Mantle.soul(new Vec3(x, y, z), out);
                for (int i = Vfx.n(90); i > 0; i--) {
                    double a = r.nextDouble() * Math.PI * 2, d = out ? 0.2 : 1.4 + r.nextDouble() * 0.6, h = 0.2 + r.nextDouble() * 1.6;
                    double px = x + Math.cos(a) * d, pz = z + Math.sin(a) * d;
                    double sp = (out ? 1 : -1) * (0.05 + r.nextDouble() * 0.08);
                    float[] c = i % 3 == 0 ? CYAN : VIOLET;
                    spark(r, px, y + h, pz, Math.cos(a) * sp - Math.sin(a) * 0.03, 0.01 + r.nextDouble() * 0.03, Math.sin(a) * sp + Math.cos(a) * 0.03, c, 0.6F, 1.0F);
                }
                Vfx.embers(x, y, z, 30, 0.6, 0.06, Vfx.CYAN);
                flash(x, y + 1.0, z, 2.0, out ? CYAN : VIOLET, 0.6F, 12);
                float[] c = out ? Vfx.CYAN : Vfx.VIOLET;
                // the soul tearing free (or coming home): a column of light, shells of it, and the ground ringing
                Vfx.pillar(x, y, z, out ? 14.0F : 8.0F, 0.8F, 20, c, 0.75F);
                Vfx.helix(x, y, z, out ? 6.0F : 3.5F, 0.9F, 2, 22, Vfx.WHITE, 0.6F);
                Vfx.ring(x, y + 0.06, z, 0.3F, 5.0F, 0.8F, 18, c, 0.8F);
                Vfx.ring(x, y + 0.06, z, 0.2F, 7.5F, 0.4F, 28, Vfx.WHITE, 0.35F).after(3);
                Vfx.dome(x, y + 1.0, z, 0.3F, 3.6F, 14, c, 0.5F);
                Vfx.star(x, y + 1.2, z, 4.0F, 10, Vfx.WHITE, 0.9F).spin(0.05F);
                Vfx.rays(x, y + 1.2, z, 4.0F, 12, 12, c, 0.5F);
                Vfx.sigil(x, y + 0.05, z, 1.8F, 44, c, 0.8F);
                if (out) Vfx.sparks(x, y + 1.0, z, 60, 0.4, c, 0.0F);
                else Vfx.implode(x, y + 1.0, z, 70, 4.0, c);
                ScreenFx.blast(x, y + 1.0, z, 0.45F, 20.0, c);
            }
            case Fx.TK_SHOCKWAVE -> {
                Mantle.shockwave(mc.level, new Vec3(x, y, z));
                for (int i = Vfx.n(160); i > 0; i--) {
                    double a = r.nextDouble() * Math.PI * 2, d = r.nextDouble() * 0.8, sp = 0.18 + r.nextDouble() * 0.3;
                    spark(r, x + Math.cos(a) * d, y + 0.3 + r.nextDouble() * 0.6, z + Math.sin(a) * d, Math.cos(a) * sp, 0.02 + r.nextDouble() * 0.05, Math.sin(a) * sp,
                            VIOLET, 0.5F, 1.0F);
                }
                flash(x, y + 0.6, z, 3.2, VIOLET, 0.7F, 10);
                // the mind struck outward: everything of a great blow, and lightning thrown out round it
                Vfx.impact(x, y, z, 1.5F, Vfx.VIOLET);
                Vfx.ring(x, y + 0.9, z, 0.5F, 9.0F, 1.2F, 16, Vfx.WHITE, 0.5F);
                for (int i = 0; i < 9; i++) {
                    double a = Math.PI * 2 * (i + r.nextDouble() * 0.6) / 9, d = 5.0 + r.nextDouble() * 3.0;
                    Vfx.bolt(x, y + 0.8, z, x + Math.cos(a) * d, y + 0.3 + r.nextDouble() * 2.0, z + Math.sin(a) * d, 0.06F, 7 + r.nextInt(5), Vfx.VIOLET, 0.9F);
                }
                ScreenFx.blast(x, y + 0.6, z, 0.85F, 36.0, Vfx.VIOLET);
                ScreenFx.blur(0.5F * ScreenFx.near(x, y, z, 10.0));
            }
            case Fx.TK_SETTLE -> {
                burst(r, x, y, z, 14, 0.01, 0.05, VIOLET, 0.4F);
                Vfx.ring(x, y - 0.4, z, 0.1F, 1.3F, 0.25F, 10, Vfx.VIOLET, 0.5F);
            }
            case Fx.TK_HOLD -> {
                for (int i = 0; i < 4; i++) {
                    spark(r, x + r.nextGaussian() * arg * 0.35, y + r.nextGaussian() * arg * 0.35, z + r.nextGaussian() * arg * 0.35, 0, 0.01, 0, VIOLET, 0.3F, 0.8F);
                }
                // held in the mind's grip: lightning crawls over it
                double rad = Math.max(0.5, arg * 0.65);
                for (int i = 0; i < 2; i++) {
                    double a0 = r.nextDouble() * Math.PI * 2, e0 = (r.nextDouble() - 0.5) * 2.4, a1 = a0 + 1.0 + r.nextDouble() * 2.0, e1 = (r.nextDouble() - 0.5) * 2.4;
                    Vfx.bolt(x + Math.cos(a0) * Math.cos(e0) * rad, y + Math.sin(e0) * rad, z + Math.sin(a0) * Math.cos(e0) * rad,
                            x + Math.cos(a1) * Math.cos(e1) * rad, y + Math.sin(e1) * rad, z + Math.sin(a1) * Math.cos(e1) * rad, 0.022F, 4, Vfx.VIOLET, 0.7F);
                }
            }
            case Fx.TK_PULL -> {
                Mantle.grip(new Vec3(x, y, z));
                burst(r, x, y, z, 34, 0.04, 0.14, VIOLET, 0.6F);
                flash(x, y, z, 1.0, VIOLET, 0.5F, 7);
                Vfx.implode(x, y, z, 36, 2.6, Vfx.VIOLET);
                Vfx.ring(x, y, z, 2.2F, 0.2F, 0.3F, 8, Vfx.VIOLET, 0.6F).hold();
                Vfx.star(x, y, z, 1.8F, 7, Vfx.WHITE, 0.7F);
            }
            case Fx.TK_DEFLECT -> {
                Mantle.struck(new Vec3(x, y, z), arg);
                burst(r, x, y, z, 24, 0.1, 0.3, WHITE, 1.0F);
                flash(x, y, z, 0.9, WHITE, 0.8F, 6);
                // struck aside on the shield: a ripple where it hit, and sparks
                Vfx.star(x, y, z, 2.2F, 6, Vfx.WHITE, 0.9F);
                Vfx.dome(x, y, z, 0.1F, 1.2F, 8, Vfx.CYAN, 0.7F);
                Vfx.sparks(x, y, z, 26, 0.4, Vfx.CYAN, 0.02F);
                ScreenFx.shake(0.25F * ScreenFx.near(x, y, z, 6.0));
            }
            case Fx.TK_FLIGHT -> {
                Mantle.liftOff(new Vec3(x, y, z));
                for (int i = 0; i < 40; i++) {
                    double a = i * Math.PI * 2 / 40, sp = 0.12 + r.nextDouble() * 0.06;
                    spark(r, x + Math.cos(a) * 0.3, y + 0.15, z + Math.sin(a) * 0.3, Math.cos(a) * sp, 0.01, Math.sin(a) * sp, VIOLET, 0.4F, 1.0F);
                }
                flash(x, y + 0.4, z, 1.2, VIOLET, 0.45F, 8);
                Vfx.ring(x, y + 0.06, z, 0.2F, 2.8F, 0.45F, 14, Vfx.VIOLET, 0.6F);
            }
            case Fx.TK_SHATTER -> {
                burst(r, x, y, z, 50, 0.06, 0.24, VIOLET, 0.6F);
                flash(x, y, z, 1.6, VIOLET, 0.7F, 8);
                Vfx.nova(x, y, z, 0.8F, Vfx.VIOLET);
                ScreenFx.blast(x, y, z, 0.3F, 16.0, Vfx.VIOLET);
            }
            case Fx.TP_LINGER -> {
                for (int i = Vfx.n(30); i > 0; i--) {
                    spark(r, x + r.nextGaussian() * 0.3, y + 0.3 + r.nextDouble() * 1.4, z + r.nextGaussian() * 0.3,
                            r.nextGaussian() * 0.02, 0.01 + r.nextDouble() * 0.02, r.nextGaussian() * 0.02, CYAN, 0.6F, 1.3F);
                }
                // where someone stepped out of the world: the place folds shut behind them
                Vfx.pillar(x, y, z, 18.0F, 0.7F, 18, Vfx.CYAN, 0.8F);
                Vfx.implode(x, y + 1.0, z, 60, 3.5, Vfx.CYAN);
                Vfx.ring(x, y + 0.06, z, 3.5F, 0.2F, 0.5F, 10, Vfx.CYAN, 0.7F).hold();
                Vfx.ring(x, y + 0.06, z, 0.2F, 5.0F, 0.5F, 20, Vfx.WHITE, 0.4F).after(8);
                Vfx.star(x, y + 1.0, z, 4.0F, 10, Vfx.WHITE, 0.9F).after(6);
                Vfx.sigil(x, y + 0.05, z, 1.5F, 40, Vfx.CYAN, 0.8F);
                ScreenFx.blast(x, y + 1.0, z, 0.35F, 18.0, Vfx.CYAN);
            }
            case Fx.TP_ARRIVE -> {
                // and where they step back into it: it bursts open
                Vfx.pillar(x, y, z, 18.0F, 0.9F, 20, Vfx.CYAN, 0.85F);
                Vfx.nova(x, y + 1.0, z, 1.0F, Vfx.CYAN);
                Vfx.ring(x, y + 0.06, z, 0.2F, 6.0F, 0.8F, 18, Vfx.CYAN, 0.8F);
                Vfx.ring(x, y + 0.06, z, 0.2F, 9.0F, 0.4F, 28, Vfx.WHITE, 0.35F).after(3);
                Vfx.cracks(x, y + 0.04, z, 3.0F, 7, 40, Vfx.CYAN, 0.8F);
                Vfx.sigil(x, y + 0.05, z, 1.5F, 40, Vfx.CYAN, 0.8F);
                Vfx.spray(x, y + 0.1, z, 50, 0.4, Vfx.WHITE);
                ScreenFx.blast(x, y + 1.0, z, 0.45F, 22.0, Vfx.CYAN);
            }
            case Fx.BODY_AMBIENT -> {
                // the body left behind: violet specks drawn into its chest, cyan embers about its feet, now and then a star
                double cy = y + 0.5 + 0.06 * Mth.sin(arg * 0.06F) + 0.6;
                if (r.nextInt(3) == 0) {
                    double a = r.nextDouble() * Math.PI * 2, d = 1.0 + r.nextDouble() * 0.5;
                    double px = x + Math.cos(a) * d, py = cy + (r.nextDouble() - 0.4) * 1.0, pz = z + Math.sin(a) * d;
                    spark(r, px, py, pz, (x - px) * 0.045, (cy - py) * 0.045, (z - pz) * 0.045, VIOLET, 0.2F, 0.8F);
                }
                if (r.nextInt(7) == 0) {
                    double a = r.nextDouble() * Math.PI * 2;
                    spark(r, x + Math.cos(a) * 0.75, y + 0.05, z + Math.sin(a) * 0.75, 0, 0.015, 0, CYAN, 0.0F, 0.8F);
                }
                if (r.nextInt(16) == 0) {
                    spark(r, x + (r.nextDouble() - 0.5) * 0.6, cy + 0.6, z + (r.nextDouble() - 0.5) * 0.6, 0, 0.012, 0, WHITE, 1.0F, 1.2F);
                }
            }
            case Fx.STAR_FALL, Fx.STAR_GATHER, Fx.STAR_GREAT -> ClientStarfall.handle(kind, x, y, z, arg);
            case Fx.HOLE_OPEN -> {
                // space giving way: light falls in to a point, and the point tears
                Vfx.implode(x, y, z, 120, 7.0, Vfx.VIOLET);
                ScreenFx.wave(x, y, z, 100.0F, 46, Vfx.VIOLET, 0.8F);
                Vfx.ring(x, y, z, 6.0F, 0.3F, 0.8F, 12, Vfx.VIOLET, 0.7F).hold().facing(-0.12, 0.95, 0.27);
                Vfx.star(x, y, z, 5.0F, 12, Vfx.WHITE, 0.9F).after(8).spin(0.08F);
                Vfx.dome(x, y, z, 0.3F, 5.0F, 16, Vfx.DEEP, 0.5F).after(10);
                for (int i = 0; i < 6; i++) {
                    double a = r.nextDouble() * Math.PI * 2, el = (r.nextDouble() - 0.5) * 2.0, d = 4.0 + r.nextDouble() * 3.0;
                    Vfx.bolt(x, y, z, x + Math.cos(a) * Math.cos(el) * d, y + Math.sin(el) * d, z + Math.sin(a) * Math.cos(el) * d, 0.05F, 8, Vfx.VIOLET, 0.8F).after(8 + r.nextInt(6));
                }
                ScreenFx.blast(x, y, z, 0.5F, 40.0, Vfx.DEEP);
            }
            case Fx.HOLE_COLLAPSE -> {
                // the end of a black hole: it falls in on itself, and what it held comes out as light
                float reach = Math.max(6.0F, arg);
                Vfx.nova(x, y, z, 2.6F, Vfx.VIOLET);
                Vfx.ring(x, y, z, 0.5F, reach * 1.4F, 2.0F, 24, Vfx.VIOLET, 0.85F).facing(-0.12, 0.95, 0.27);
                Vfx.ring(x, y, z, 0.5F, reach * 2.0F, 1.0F, 34, Vfx.WHITE, 0.45F).facing(-0.12, 0.95, 0.27).after(3);
                Vfx.ring(x, y, z, 0.5F, reach * 0.9F, 1.4F, 18, Vfx.WHITE, 0.6F).facing(1, 0.2, 0);
                Vfx.dome(x, y, z, 0.5F, reach * 0.9F, 22, Vfx.DEEP, 0.6F);
                Vfx.dome(x, y, z, 0.5F, reach * 1.5F, 34, Vfx.WHITE, 0.22F).after(4);
                // two jets along its axis
                Vfx.pillar(x, y, z, reach * 2.0F, 1.1F, 26, Vfx.VIOLET, 0.9F);
                Vfx.pillar(x, y, z, -reach * 2.0F, 1.1F, 26, Vfx.VIOLET, 0.9F);
                Vfx.rays(x, y, z, reach * 1.2F, 20, 18, Vfx.VIOLET, 0.7F);
                Vfx.star(x, y, z, reach * 1.5F, 14, Vfx.WHITE, 1.0F).spin(0.07F);
                Vfx.sparks(x, y, z, 380, 1.0, Vfx.VIOLET, 0.012F);
                Vfx.dust(x, y, z, 220, reach * 0.5, 0.08, Vfx.PINK, 1.0F);
                for (int i = 0; i < 12; i++) {
                    double a = r.nextDouble() * Math.PI * 2, el = (r.nextDouble() - 0.5) * 2.4, d = reach * (0.6 + r.nextDouble() * 0.6);
                    Vfx.bolt(x, y, z, x + Math.cos(a) * Math.cos(el) * d, y + Math.sin(el) * d, z + Math.sin(a) * Math.cos(el) * d, 0.08F, 8 + r.nextInt(8), Vfx.VIOLET, 0.9F).after(r.nextInt(5));
                }
                ScreenFx.blast(x, y, z, 1.2F, 90.0, Vfx.WHITE);
                ScreenFx.flare(x, y + 3.0, z, 80.0F, Vfx.VIOLET, 1.7F, 46);
                ScreenFx.wave(x, y, z, 170.0F, 58, Vfx.VIOLET, 1.2F);
                ScreenFx.blur(0.8F * ScreenFx.near(x, y, z, 50.0));
            }
            case Fx.LEVEL_UP -> {
                // a level gained: light pours up through you
                Vfx.pillar(x, y, z, 16.0F, 1.0F, 34, Vfx.GOLD, 0.8F);
                Vfx.helix(x, y, z, 5.0F, 1.0F, 3, 40, Vfx.WHITE, 0.8F);
                Vfx.sigil(x, y + 0.05, z, 2.4F, 60, Vfx.GOLD, 0.9F).points(8);
                for (int i = 0; i < 3; i++) Vfx.ring(x, y + 0.06, z, 0.3F, 5.0F + 2.0F * i, 0.7F, 20 + 6 * i, i == 1 ? Vfx.WHITE : Vfx.GOLD, 0.7F).after(i * 4);
                Vfx.star(x, y + 2.4, z, 5.0F, 16, Vfx.WHITE, 1.0F).spin(0.05F);
                Vfx.rays(x, y + 2.4, z, 5.0F, 14, 18, Vfx.GOLD, 0.6F);
                Vfx.embers(x, y, z, 120, 1.6, 0.11, Vfx.GOLD);
                Vfx.swirl(x, y, z, 80, 1.2, 4.0, Vfx.WHITE);
                Vfx.dust(x, y + 2.0, z, 80, 2.0, 0.05, Vfx.GOLD, 1.0F);
                ScreenFx.blast(x, y + 1.0, z, 0.4F, 14.0, Vfx.GOLD);
            }
            case Fx.MEND -> {
                // mended: light closes over the wound
                Vfx.helix(x, y, z, 2.6F, 0.75F, 2, 26, Vfx.CYAN, 0.8F);
                Vfx.ring(x, y + 0.06, z, 0.2F, 2.4F, 0.4F, 16, Vfx.CYAN, 0.7F);
                Vfx.ring(x, y + 1.0, z, 1.6F, 0.2F, 0.3F, 12, Vfx.WHITE, 0.6F).hold();
                Vfx.star(x, y + 1.2, z, 2.4F, 10, Vfx.WHITE, 0.8F);
                Vfx.embers(x, y, z, 40, 0.8, 0.07, Vfx.CYAN);
                Vfx.swirl(x, y, z, 40, 0.8, 2.0, Vfx.WHITE);
            }
            case Fx.RIFT_OPEN -> {
                // a gate cut into the world
                Vfx.nova(x, y, z, 1.3F, Vfx.VIOLET);
                Vfx.implode(x, y, z, 80, 5.0, Vfx.VIOLET);
                Vfx.ring(x, y - 1.4, z, 0.3F, 5.0F, 0.7F, 20, Vfx.VIOLET, 0.7F);
                for (int i = 0; i < 6; i++) {
                    double a = r.nextDouble() * Math.PI * 2, d = 2.5 + r.nextDouble() * 2.5;
                    Vfx.bolt(x, y, z, x + Math.cos(a) * d, y + (r.nextDouble() - 0.5) * 4.0, z + Math.sin(a) * d, 0.05F, 7 + r.nextInt(5), Vfx.VIOLET, 0.85F).after(r.nextInt(5));
                }
                ScreenFx.blast(x, y, z, 0.55F, 28.0, Vfx.VIOLET);
            }
            case Fx.SWAP -> {
                // changing places with your double
                Vfx.pillar(x, y, z, 12.0F, 0.8F, 18, Vfx.PINK, 0.8F);
                Vfx.nova(x, y + 1.0, z, 0.9F, Vfx.PINK);
                Vfx.ring(x, y + 0.06, z, 0.2F, 4.0F, 0.6F, 16, Vfx.PINK, 0.7F);
                Vfx.sigil(x, y + 0.05, z, 1.4F, 34, Vfx.PINK, 0.8F);
                ScreenFx.blast(x, y + 1.0, z, 0.35F, 14.0, Vfx.PINK);
            }
            case Fx.POSSESS -> {
                // a body taken: the spirit pours into it
                Vfx.implode(x, y + 1.0, z, 110, 5.0, Vfx.ROSE);
                Vfx.ring(x, y + 0.06, z, 4.0F, 0.2F, 0.6F, 12, Vfx.ROSE, 0.7F).hold();
                Vfx.dome(x, y + 1.0, z, 3.0F, 0.3F, 12, Vfx.ROSE, 0.5F);
                Vfx.star(x, y + 1.3, z, 3.5F, 12, Vfx.WHITE, 0.9F).after(10);
                Vfx.helix(x, y, z, 2.4F, 0.7F, 2, 24, Vfx.ROSE, 0.8F);
                ScreenFx.blast(x, y + 1.0, z, 0.5F, 16.0, Vfx.ROSE);
            }
            default -> { }
        }
    }

    private static void burst(RandomSource r, double x, double y, double z, int n, double min, double max, float[] c, float flare) {
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, el = (r.nextDouble() - 0.4) * 1.8, sp = min + r.nextDouble() * (max - min);
            spark(r, x, y, z, Math.cos(a) * Math.cos(el) * sp, Math.sin(el) * sp, Math.sin(a) * Math.cos(el) * sp, c, flare, 1.0F);
        }
    }

    private static void spark(RandomSource r, double x, double y, double z, double vx, double vy, double vz, float[] c, float flare, float size) {
        float w = r.nextFloat() * 0.25F;
        GlitterFx.spawn(x, y, z, vx, vy, vz, (0.03F + r.nextFloat() * 0.035F) * size, 22 + r.nextInt(28),
                Math.min(1.0F, c[0] + w), Math.min(1.0F, c[1] + w), c[2], r.nextFloat() < 0.4F ? flare : flare * 0.2F);
    }

    private static void flash(double x, double y, double z, double radius, float[] c, float a, int life) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || FLASHES.size() > 64) return;
        FLASHES.add(new Flash(new Vec3(x, y, z), mc.level.getGameTime(), life, radius, c[0], c[1], c[2], a));
    }

    static void reset() {
        FLASHES.clear();
    }

    // ------------------------------------------------------------------ drawing

    static void render(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (FLASHES.isEmpty() || mc.level == null) return;
        double now = mc.level.getGameTime() + pt;
        FLASHES.removeIf(f -> now - f.t0 > f.life);
        if (FLASHES.isEmpty()) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);
        Matrix4f m = ps.last().pose();
        Vec3 c = cam.getPosition();
        for (Flash f : FLASHES) {
            float t = (float) Mth.clamp((now - f.t0) / f.life, 0.0, 1.0);
            float k = 1.0F - t;
            disc(vc, m, c, f.pos, f.radius * (0.6 + 0.6 * t), f.r, f.g, f.b, f.a * k * k);
            disc(vc, m, c, f.pos, f.radius * 0.3 * (0.6 + 0.6 * t), 1.0F, 1.0F, 1.0F, f.a * k * k * k);
        }
        buffers.endBatch(AstralRenderTypes.CORD);
    }

    /**
     * The teleport's target: a soft column of light where you will stand, brighter as the focus builds; {@code scale}
     * grows it with distance, so it still shows from high in the sky.
     */
    static void marker(PoseStack ps, Camera cam, Vec3 at, double scale, float focus, float time) {
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(AstralRenderTypes.CORD);
        Matrix4f m = ps.last().pose();
        Vec3 c = cam.getPosition();
        double h = (0.6 + 1.4 * focus) * scale;
        Vec3[] pts = new Vec3[9];
        for (int i = 0; i <= 8; i++) pts[i] = at.add(0, h * i / 8.0, 0);
        float a = 0.25F + 0.55F * focus;
        float pulse = 0.85F + 0.15F * Mth.sin(time * 0.25F);
        CordRenderer.strip(vc, m, c, pts, (float) (0.32 * scale), 0.55F, 0.75F, 1.0F, 0.22F * a * pulse, time, false, false);
        CordRenderer.strip(vc, m, c, pts, (float) (0.1 * scale), 0.7F, 0.85F, 1.0F, 0.5F * a * pulse, time, false, false);
        CordRenderer.strip(vc, m, c, pts, (float) (0.03 * scale), 1.0F, 1.0F, 1.0F, 0.9F * a, time, false, true);
        disc(vc, m, c, at.add(0, 0.08 * scale, 0), 0.45 * scale, 0.7F, 0.8F, 1.0F, 0.35F * a);
        buffers.endBatch(AstralRenderTypes.CORD);
    }

    private static void disc(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 c, double radius, float r, float g, float b, float a) {
        if (a <= 0.003F || radius <= 0.0) return;
        Vec3 to = cam.subtract(c);
        Vec3 side = new Vec3(-to.z, 0.0, to.x);
        double sl = side.length();
        side = sl < 1.0E-4 ? new Vec3(1, 0, 0) : side.scale(1.0 / sl);
        Vec3 up = side.cross(to);
        double ul = up.length();
        up = ul < 1.0E-4 ? new Vec3(0, 1, 0) : up.scale(1.0 / ul);
        int n = 20;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            Vec3 p0 = c.add(side.scale(Math.cos(a0) * radius)).add(up.scale(Math.sin(a0) * radius));
            Vec3 p1 = c.add(side.scale(Math.cos(a1) * radius)).add(up.scale(Math.sin(a1) * radius));
            Vec3 h0 = c.add(p0.subtract(c).scale(0.45)), h1 = c.add(p1.subtract(c).scale(0.45));
            v(vc, m, cam, c, r, g, b, a);
            v(vc, m, cam, c, r, g, b, a);
            v(vc, m, cam, h1, r, g, b, a * 0.35F);
            v(vc, m, cam, h0, r, g, b, a * 0.35F);
            v(vc, m, cam, h0, r, g, b, a * 0.35F);
            v(vc, m, cam, h1, r, g, b, a * 0.35F);
            v(vc, m, cam, p1, r, g, b, 0.0F);
            v(vc, m, cam, p0, r, g, b, 0.0F);
        }
    }

    private static void v(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p, float r, float g, float b, float a) {
        vc.vertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).color(r, g, b, a).endVertex();
    }

    private ClientFx() {}
}

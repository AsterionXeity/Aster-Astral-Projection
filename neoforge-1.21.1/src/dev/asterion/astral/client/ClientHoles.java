package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.BlackHoleEntity;
import dev.asterion.astral.Telekinesis;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Client side of the gravity powers: the key (Y a black hole, sneaking a white one), the dust that
 * spirals into a black hole or streams off a white one, and which hole the screen shader bends the view around.
 */
public final class ClientHoles {
    public static final KeyMapping KEY_HOLE = ClientPowers.key("hole", KeyModifier.NONE, GLFW.GLFW_KEY_F4);
    /** Whether your black holes take blocks; the power wheel changes it too. Unset until chosen. */
    public static final KeyMapping KEY_BLOCKS = ClientPowers.key("hole_blocks", KeyModifier.NONE, GLFW.GLFW_KEY_UNKNOWN);

    private static BlackHoleEntity lensed;
    private static float seen, seenO;

    private ClientHoles() {}

    static void tick(Minecraft mc, LocalPlayer pl) {
        while (KEY_BLOCKS.consumeClick()) toggleBlocks();
        // below zero: a black hole that leaves blocks alone
        while (Pad.clicked(KEY_HOLE)) ClientPowers.send(Telekinesis.HOLE, ClientPowers.sneaks(pl, KEY_HOLE) ? 1.0F : AstralConfig.HOLE_BLOCKS.get() ? 0.0F : -1.0F);

        seenO = seen;
        BlackHoleEntity best = null;
        double bestScore = 0.0;
        Vec3 eye = pl.getEyePosition();
        for (BlackHoleEntity h : mc.level.getEntitiesOfClass(BlackHoleEntity.class, pl.getBoundingBox().inflate(128.0))) {
            double d = Math.max(1.0, h.position().distanceTo(eye));
            double score = h.size() / d;
            if (score > bestScore) {
                bestScore = score;
                best = h;
            }
            if (!mc.isPaused()) dust(mc, h);
        }
        if (best != lensed) {
            lensed = best;
            seen = seenO = 0.0F;
        }
        if (lensed != null) {
            // bend the view only while the hole is in plain sight
            HitResult hit = mc.level.clip(new ClipContext(eye, lensed.position(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, pl));
            boolean clear = hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(lensed.position()) < lensed.size() * 1.5;
            seen = Mth.clamp(seen + (clear ? 0.15F : -0.15F), 0.0F, 1.0F);
        }
    }

    /** Changes whether your black holes take blocks, for the one that is out now as well, and keeps it for next time. */
    static void toggleBlocks() {
        boolean on = !AstralConfig.HOLE_BLOCKS.get();
        AstralConfig.HOLE_BLOCKS.set(on);
        AstralConfig.HOLE_BLOCKS.save();
        ClientPowers.send(Telekinesis.HOLE_BLOCKS, on ? 1.0F : 0.0F);
        String key = !on ? "off" : AstralConfig.BH_TEAR_BLOCKS.get() ? "on" : "server";
        Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("message.asterian_astral.hole.blocks." + key).withStyle(st -> st.withColor(0xC9B6FF)), false);
    }

    /** What happens to blocks now, in a word or two. */
    static Component blocksName() {
        return Component.translatable("wheel.asterian_astral.blocks." + (AstralConfig.HOLE_BLOCKS.get() ? "on" : "off"));
    }

    /** Specks of light falling round into a black hole, or flung off a white one. */
    private static void dust(Minecraft mc, BlackHoleEntity h) {
        RandomSource r = mc.level.random;
        float s = h.size();
        if (s < 0.1F) return;
        for (int i = 0; i < 3; i++) {
            float th = r.nextFloat() * Mth.TWO_PI;
            if (!h.white()) {
                double rad = s * (3.0 + r.nextDouble() * 4.0);
                double x = Math.cos(th) * rad, z = Math.sin(th) * rad, y = (r.nextDouble() - 0.5) * s * 0.8;
                double in = 0.06 + r.nextDouble() * 0.05, round = 0.12;
                GlitterFx.spawn(h.getX() + x, h.getY() + y, h.getZ() + z, -x / rad * in - z / rad * round, -y * 0.05, -z / rad * in + x / rad * round,
                        0.05F + r.nextFloat() * 0.05F, 16 + r.nextInt(14), 0.8F, 0.55F, 1.0F, 0.5F);
            } else {
                Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
                double sp = 0.15 + r.nextDouble() * 0.2;
                GlitterFx.spawn(h.getX() + d.x * s, h.getY() + d.y * s, h.getZ() + d.z * s, d.x * sp, d.y * sp, d.z * sp,
                        0.05F + r.nextFloat() * 0.05F, 18 + r.nextInt(14), 0.75F, 0.88F, 1.0F, 0.7F);
            }
        }
    }

    static boolean lensWanted() {
        return lensed != null && !lensed.isRemoved();
    }

    /**
     * For the screen shader: where the hole is on screen (0..1), its horizon's radius in screen heights, and how
     * strongly to bend (plus for black, minus for white, 0 for none).
     */
    static float[] lens(Camera cam, float pt) {
        float[] none = {0.5F, 0.5F, 0.0F, 0.0F};
        if (!lensWanted() || StarTreeScreen.showing()) return none;
        Minecraft mc = Minecraft.getInstance();
        Vec3 rel = lensed.getPosition(pt).subtract(cam.getPosition());
        Vector3f f = cam.getLookVector(), u = cam.getUpVector(), l = cam.getLeftVector();
        double z = rel.x * f.x() + rel.y * f.y() + rel.z * f.z();
        if (z < 0.3) return none;
        double x = -(rel.x * l.x() + rel.y * l.y() + rel.z * l.z());
        double y = rel.x * u.x() + rel.y * u.y() + rel.z * u.z();
        double fov = Math.toRadians(mc.options.fov().get()) * AstralFx.fovScale();
        double th = Math.tan(fov * 0.5);
        double aspect = mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight());
        float sx = (float) (0.5 + 0.5 * x / (z * th * aspect));
        float sy = (float) (0.5 + 0.5 * y / (z * th));
        float size = Mth.lerp(pt, lensed.sizeO, lensed.sizeNow);
        float rs = (float) (0.5 * size / (z * th));
        float k = Mth.clamp(size / lensed.fullSize(), 0.0F, 1.0F) * Mth.lerp(pt, seenO, seen);
        return new float[] {sx, sy, rs, lensed.white() ? -k : k};
    }

    static void reset() {
        lensed = null;
        seen = seenO = 0.0F;
    }
}

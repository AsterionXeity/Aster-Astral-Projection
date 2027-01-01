package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.Telekinesis;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.neoforge.client.event.RenderHandEvent;
import org.joml.Vector3f;

/**
 * The grimoire floating over a player's left hand. While they read in it (the grimoire screen, or the power wheel) it
 * hangs open before them, its pages turned to their face; when they are done it shuts and stays a few seconds, turning
 * slowly, before it is gone. Everyone sees it: on other players as part of them, on yourself in first person down by
 * your hand.
 */
public final class GrimoireLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final class Book {
        /** 0..1: how far it has come out of nothing, and how far it has opened; each now and a tick ago. */
        float show, showO, open, openO;
        /** Ticks it still stays, shut, after the reading. */
        int linger;
    }

    /** How long the shut book stays after the reading, in ticks. */
    private static final int LINGER = 60;
    private static final Map<UUID, Book> BOOKS = new HashMap<>();
    private static boolean told;
    /** For tests: -1 as it comes, 0 gone, 1 shut, 2 open (your own book). */
    static int forced = -1;

    public GrimoireLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    // ------------------------------------------------------------------ ticking

    /** Whether you are reading in it now. */
    private static boolean reading(Minecraft mc) {
        if (forced >= 0) return forced == 2;
        return AstralConfig.GRIMOIRE.get() && (mc.screen instanceof GrimoireScreen || mc.screen instanceof PowerWheelScreen);
    }

    static void tick(Minecraft mc, LocalPlayer pl) {
        boolean mine = reading(mc);
        if (mine != told) {
            told = mine;
            ClientPowers.send(Telekinesis.BOOK, mine ? 1.0F : 0.0F); // the server shows it to everyone else
        }
        for (Player p : mc.level.players()) {
            if (reads(p, pl, mine) || p == pl && forced == 1) BOOKS.computeIfAbsent(p.getUUID(), k -> new Book());
        }
        for (Iterator<Map.Entry<UUID, Book>> it = BOOKS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Book> en = it.next();
            Book b = en.getValue();
            Player p = mc.level.getPlayerByUUID(en.getKey());
            boolean on = p != null && reads(p, pl, mine);
            if (on || p == pl && forced == 1) b.linger = LINGER;
            else if (b.linger > 0) b.linger--;
            if (p == pl && forced == 0) b.linger = 0;
            boolean shown = p != null && (on || b.linger > 0);
            b.showO = b.show;
            b.openO = b.open;
            b.show = Mth.clamp(b.show + (shown ? 0.14F : -0.1F), 0.0F, 1.0F);
            b.open = Mth.clamp(b.open + (on && b.show > 0.5F ? 0.1F : -0.12F), 0.0F, 1.0F);
            if (!shown && b.show <= 0.0F && b.showO <= 0.0F) {
                it.remove();
                continue;
            }
            if (b.show > 0.4F && !mc.isPaused()) motes(mc, p, pl, b);
        }
    }

    private static boolean reads(Player p, LocalPlayer me, boolean mine) {
        return p == me ? mine : (ClientTelekinesis.flags(p.getUUID()) & Telekinesis.F_BOOK) != 0;
    }

    /** Specks of light drifting up off it. */
    private static void motes(Minecraft mc, Player p, LocalPlayer me, Book b) {
        RandomSource r = mc.level.random;
        if (r.nextInt(b.open > 0.5F ? 2 : 4) != 0) return;
        Vec3 at;
        if (p == me && mc.options.getCameraType().isFirstPerson()) {
            if (mc.screen instanceof GrimoireScreen) return;
            Camera cam = mc.gameRenderer.getMainCamera();
            Vector3f f = cam.getLookVector(), u = cam.getUpVector(), l = cam.getLeftVector();
            at = cam.getPosition().add(f.x() * 0.9 + l.x() * 0.62 - u.x() * 0.3, f.y() * 0.9 + l.y() * 0.62 - u.y() * 0.3, f.z() * 0.9 + l.z() * 0.62 - u.z() * 0.3);
        } else {
            // where the layer draws it: ahead and to the left of the body, about chest high
            float yaw = (180.0F - p.yBodyRot) * Mth.DEG_TO_RAD, e = ease(b.open);
            double x = Mth.lerp(e, -0.32F, -0.15F), z = Mth.lerp(e, -0.52F, -0.58F);
            at = p.position().add(x * Mth.cos(yaw) + z * Mth.sin(yaw), p.getBbHeight() * 0.74, -x * Mth.sin(yaw) + z * Mth.cos(yaw));
        }
        double s = 0.22;
        boolean violet = r.nextBoolean();
        GlitterFx.spawn(at.x + (r.nextDouble() - 0.5) * s * 2, at.y + (r.nextDouble() - 0.5) * s * 2, at.z + (r.nextDouble() - 0.5) * s * 2,
                (r.nextDouble() - 0.5) * 0.01, 0.012 + r.nextDouble() * 0.012, (r.nextDouble() - 0.5) * 0.01,
                0.03F + r.nextFloat() * 0.035F, 16 + r.nextInt(16), violet ? 0.68F : 0.45F, violet ? 0.5F : 0.7F, 1.0F, 0.6F);
    }

    static void reset() {
        BOOKS.clear();
        told = false;
        forced = -1;
    }

    private static float ease(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    // ------------------------------------------------------------------ the arm under it

    /** True while this player has the book out, so that the raised arm outranks a model pack's pose. */
    public static boolean posing(Player p) {
        return !BOOKS.isEmpty() && BOOKS.containsKey(p.getUUID());
    }

    /** The left hand comes up, palm under the book. */
    public static void pose(PlayerModel<?> model, Player p, float age) {
        if (ClientAstral.renderingHand || BOOKS.isEmpty()) return;
        Book b = BOOKS.get(p.getUUID());
        if (b == null) return;
        float k = ease(Mth.lerp(Mth.clamp(age - p.tickCount, 0.0F, 1.0F), b.showO, b.show));
        if (k <= 0.0F) return;
        model.leftArm.xRot = Mth.lerp(k, model.leftArm.xRot, -1.0F + Mth.sin(age * 0.08F) * 0.03F);
        model.leftArm.yRot = Mth.lerp(k, model.leftArm.yRot, 0.1F);
        model.leftArm.zRot = Mth.lerp(k, model.leftArm.zRot, -0.06F);
        model.leftSleeve.copyFrom(model.leftArm);
    }

    // ------------------------------------------------------------------ drawing

    /** Turns it as it hangs: shut, it turns slowly on its spine's axis; open, its pages face you and lean back. */
    private static void orient(PoseStack ps, float e, float age) {
        ps.mulPose(Axis.XP.rotationDegrees(Mth.lerp(e, Mth.sin(age * 0.05F) * 6.0F, -30.0F)));
        ps.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(e, (age * 2.2F) % 360.0F, 90.0F)));
        ps.mulPose(Axis.ZP.rotationDegrees((1.0F - e) * 8.0F));
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float pt,
                       float age, float headYaw, float headPitch) {
        if (BOOKS.isEmpty() || ClientAstral.renderingGhost || ClientAstral.renderingHand || player.isInvisible()) return;
        Book b = BOOKS.get(player.getUUID());
        if (b == null) return;
        float show = ease(Mth.lerp(pt, b.showO, b.show)), e = ease(Mth.lerp(pt, b.openO, b.open));
        if (show <= 0.01F) return;
        ps.pushPose();
        ps.scale(-1.0F, -1.0F, 1.0F); // out of the model's frame: y up again, the player facing -z, their left hand at -x
        ps.translate(Mth.lerp(e, -0.34F, -0.16F), Mth.lerp(e, -0.04F, -0.02F) + Mth.sin(age * 0.08F) * 0.02F, Mth.lerp(e, -0.56F, -0.62F));
        orient(ps, e, age);
        ps.scale(show, show, show);
        GrimoireModel.draw(ps, buffers, light, e, age);
        ps.popPose();
    }

    /** In first person: shut, down by your left hand. Open, its pages are the screen before you. */
    static void renderHand(RenderHandEvent ev) {
        if (BOOKS.isEmpty() || ev.getHand() != InteractionHand.MAIN_HAND) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen instanceof GrimoireScreen) return;
        Book b = BOOKS.get(mc.player.getUUID());
        if (b == null) return;
        float pt = ev.getPartialTick(), show = ease(Mth.lerp(pt, b.showO, b.show)), e = ease(Mth.lerp(pt, b.openO, b.open));
        if (show <= 0.01F) return;
        float age = mc.player.tickCount + pt;
        PoseStack ps = ev.getPoseStack();
        ps.pushPose();
        ps.translate(Mth.lerp(e, -0.62F, -0.45F), -0.3F + Mth.sin(age * 0.08F) * 0.012F, -0.9F);
        orient(ps, e, age);
        ps.scale(show * 0.7F, show * 0.7F, show * 0.7F);
        GrimoireModel.draw(ps, ev.getMultiBufferSource(), ev.getPackedLight(), e, age);
        ps.popPose();
    }
}

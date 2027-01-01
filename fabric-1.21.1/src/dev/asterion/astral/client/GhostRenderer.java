package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.asterion.astral.AstralConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import dev.asterion.astral.fabric.neoforge.client.event.RenderHandEvent;
import dev.asterion.astral.fabric.neoforge.client.event.RenderPlayerEvent;

/** Draws projecting players as translucent, softly glowing spirits, in third person and as a first-person hand. */
final class GhostRenderer {
    private static final float BODY_R = 0.88F, BODY_G = 0.93F, BODY_B = 1.0F;
    private static final float GLOW_R = 0.42F, GLOW_G = 0.36F, GLOW_B = 1.0F;

    static void renderPlayer(RenderPlayerEvent.Pre e) {
        if (ClientAstral.renderingGhost || AstralDoubleRenderer.isDouble(e.getEntity())) return;
        Player player = e.getEntity();
        ClientAstral.Info info = ClientAstral.info(player.getUUID());
        if (info == null || !(player instanceof AbstractClientPlayer acp)) return;
        // lowered to the physical plane you fight as usual: a weapon swing seen in first person draws normally
        if (info.physical && player == Minecraft.getInstance().player && CombatCompat.firstPersonPass()) return;
        e.setCanceled(true);

        Minecraft mc = Minecraft.getInstance();
        boolean viewerAstral = ClientAstral.isLocalAstral();
        boolean self = player == mc.player;
        if (!ClientAstral.canSee(info, self)) return;

        float pt = e.getPartialTick();
        float base = viewerAstral || self ? 0.78F : (float) (double) AstralConfig.GHOST_OPACITY.get();
        // how solid a spirit looks on each plane (first value: to yourself and other spirits, second: to everyone else)
        //   physical: the clearest, lowered into the world (0.78 / the ghostOpacity setting)
        //   etheric:  a veil between, still easy to make out (0.66 / 0.12)
        //   astral:   the furthest out: see-through to its own kind, a faint shimmer to the rest (0.6 / 0.06)
        boolean near = viewerAstral || self;
        float alpha = info.physical ? base : info.etheric ? (near ? 0.66F : 0.12F) : (near ? 0.6F : 0.06F);
        float glow = near ? 0.14F : info.physical ? 0.38F : info.etheric ? 0.3F : 0.22F;
        float time = player.tickCount + pt;
        // up close only the light breathes; the body keeps exactly the visibility above
        float pulse = 0.88F + 0.12F * Mth.sin(time * 0.11F);
        ResourceLocation skin = acp.getSkin().texture();
        float yaw = Mth.lerp(pt, player.yRotO, player.getYRot());
        PlayerRenderer renderer = e.getRenderer();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource src = e.getMultiBufferSource();

        ClientAstral.renderingGhost = true;
        ClientAstral.bareSpirit = true;
        try {
            // name tag first, upright, so the lean below does not tilt it
            renderer.render(acp, yaw, pt, ps, GhostBuffers.textOnly(src), e.getPackedLight());
            ps.pushPose();
            FlightAnimator.applyBodyTilt(ps, player, pt);
            float lit = glow * pulse, cast = ClientCast.spiritLight(player, pt); // brighter while it casts
            renderer.render(acp, yaw, pt, ps, GhostBuffers.spirit(src, skin, BODY_R, BODY_G, BODY_B, near ? alpha : alpha * pulse,
                    GLOW_R * lit + BodyAura.CAST_R * cast, GLOW_G * lit + BodyAura.CAST_G * cast, GLOW_B * lit + BodyAura.CAST_B * cast), LightTexture.FULL_BRIGHT);
            BodyAura.settle(src);
            ps.popPose();
        } finally {
            ClientAstral.renderingGhost = false;
            ClientAstral.bareSpirit = false;
        }
    }

    /** A spirit drawn where the pose stands, for a player who is not in the world here (a dream's company). */
    static void drawFigure(Minecraft mc, AbstractClientPlayer p, float yaw, float pt, PoseStack ps, MultiBufferSource src, float alpha, float glow) {
        if (!(mc.getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer renderer)) return;
        ResourceLocation skin = p.getSkin().texture();
        BodyAura.end(); // not one of the world's entities: it is drawn here and now
        ClientAstral.renderingGhost = true;
        ClientAstral.bareSpirit = true;
        try {
            renderer.render(p, yaw, pt, ps, GhostBuffers.spirit(src, skin, BODY_R, BODY_G, BODY_B, alpha, GLOW_R * glow, GLOW_G * glow, GLOW_B * glow), LightTexture.FULL_BRIGHT);
            BodyAura.settle(src);
        } finally {
            ClientAstral.renderingGhost = false;
            ClientAstral.bareSpirit = false;
        }
    }

    static void renderHand(RenderHandEvent e) {
        ClientAstral.Info me = ClientAstral.localInfo();
        if (me == null || me.physical) return; // on the physical plane the hand and held items draw normally
        e.setCanceled(true);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        if (BodyAura.seeThroughHands()) return; // a shader pack asks twice; the hand is solid, and belongs in the first
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        if (pl == null || !(mc.getEntityRenderDispatcher().getRenderer(pl) instanceof PlayerRenderer renderer)) return;

        HumanoidArm arm = pl.getMainArm();
        PoseStack ps = e.getPoseStack();
        float time = pl.tickCount + e.getPartialTick();
        ResourceLocation skin = pl.getSkin().texture();
        ps.pushPose();
        ps.translate(0.0F, Mth.sin(time * 0.08F) * 0.015F, 0.0F);
        armTransform(ps, arm, e.getSwingProgress());
        ClientAstral.renderingHand = true;
        try {
            MultiBufferSource src = e.getMultiBufferSource();
            // solid: see-through this close, a hand would only be a pane of glass over the view
            drawArm(renderer, ps, GhostBuffers.solid(src, skin, BODY_R, BODY_G, BODY_B), pl, arm);
        } finally {
            ClientAstral.renderingHand = false;
        }
        ps.popPose();
    }

    /** What a spirit's own hands are drawn through. */
    static MultiBufferSource solidHands(MultiBufferSource src, AbstractClientPlayer pl) {
        return GhostBuffers.solid(src, pl.getSkin().texture(), BODY_R, BODY_G, BODY_B);
    }

    private static void drawArm(PlayerRenderer renderer, PoseStack ps, MultiBufferSource buffers, AbstractClientPlayer pl, HumanoidArm arm) {
        if (arm == HumanoidArm.RIGHT) renderer.renderRightHand(ps, buffers, LightTexture.FULL_BRIGHT, pl);
        else renderer.renderLeftHand(ps, buffers, LightTexture.FULL_BRIGHT, pl);
    }

    /** The usual empty-hand placement in first person. */
    private static void armTransform(PoseStack ps, HumanoidArm arm, float swing) {
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        float root = Mth.sqrt(swing);
        float sx = -0.3F * Mth.sin(root * (float) Math.PI);
        float sy = 0.4F * Mth.sin(root * (float) Math.PI * 2.0F);
        float sz = -0.4F * Mth.sin(swing * (float) Math.PI);
        ps.translate(side * (sx + 0.64000005F), sy - 0.6F, sz - 0.71999997F);
        ps.mulPose(Axis.YP.rotationDegrees(side * 45.0F));
        float a = Mth.sin(swing * swing * (float) Math.PI);
        float b = Mth.sin(root * (float) Math.PI);
        ps.mulPose(Axis.YP.rotationDegrees(side * b * 70.0F));
        ps.mulPose(Axis.ZP.rotationDegrees(side * a * -20.0F));
        ps.translate(side * -1.0F, 3.6F, 3.5F);
        ps.mulPose(Axis.ZP.rotationDegrees(side * 120.0F));
        ps.mulPose(Axis.XP.rotationDegrees(200.0F));
        ps.mulPose(Axis.YP.rotationDegrees(side * -135.0F));
        ps.translate(side * 5.6F, 0.0F, 0.0F);
    }

    private GhostRenderer() {}
}

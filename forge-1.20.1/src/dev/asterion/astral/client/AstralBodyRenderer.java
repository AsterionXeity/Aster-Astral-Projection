package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.asterion.astral.AstralBodyEntity;
import dev.asterion.astral.AstralProjection;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Draws the vacated body with its owner's skin, sitting on the air just above a slowly turning rune circle. */
public class AstralBodyRenderer extends LivingEntityRenderer<AstralBodyEntity, MeditatingModel> {
    private static final ResourceLocation CIRCLE = AstralProjection.id("textures/entity/astral_circle.png");
    private final MeditatingModel wide;
    private final MeditatingModel slim;

    public AstralBodyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new MeditatingModel(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.35F);
        wide = model;
        slim = new MeditatingModel(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                ctx.getModelManager()));
    }

    /** Someone is walking about in it: they are what you see. */
    @Override
    public boolean shouldRender(AstralBodyEntity e, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        return !e.isWorn() && !inside(e) && super.shouldRender(e, frustum, x, y, z);
    }

    /** You look out of your own eyes from within it (cast without a step aside, or held down by water): it would only fill your view. */
    static boolean inside(net.minecraft.world.entity.Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return mc.options.getCameraType().isFirstPerson() && e.getBoundingBox().inflate(0.35).contains(mc.gameRenderer.getMainCamera().getPosition());
    }

    static float hover(AstralBodyEntity e, float pt) {
        return MeditatingModel.hover(e.tickCount + pt); // sitting low, the legs just clear of the sigil
    }

    private static PlayerInfo infoOf(AstralBodyEntity e) {
        UUID owner = e.getOwnerId().orElse(null);
        Minecraft mc = Minecraft.getInstance();
        return owner != null && mc.getConnection() != null ? mc.getConnection().getPlayerInfo(owner) : null;
    }

    private static UUID skinId(AstralBodyEntity e) {
        return e.getOwnerId().orElse(e.getUUID());
    }

    static boolean slimSkin(AstralBodyEntity e) {
        PlayerInfo info = infoOf(e);
        return "slim".equals(info != null ? info.getModelName() : DefaultPlayerSkin.getSkinModelName(skinId(e)));
    }

    static ResourceLocation skinTexture(AstralBodyEntity e) {
        PlayerInfo info = infoOf(e);
        return info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(skinId(e));
    }

    @Override
    public void render(AstralBodyEntity entity, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        model = slimSkin(entity) ? slim : wide;
        if (AstralDoubleRenderer.drawSeated(entityRenderDispatcher, entity, yaw, pt, ps, buffers, light)) {
            if (shouldShowName(entity)) renderNameTag(entity, entity.getDisplayName(), ps, buffers, light);
        } else super.render(entity, yaw, pt, ps, buffers, light);
        renderCircle(entity, pt, ps, buffers);
    }

    /** Runs in the flipped model space: lift the seated figure so its hips float above the ground. */
    @Override
    protected void scale(AstralBodyEntity entity, PoseStack ps, float pt) {
        ps.translate(0.0F, 0.75F - hover(entity, pt), 0.0F);
    }

    private void renderCircle(AstralBodyEntity entity, float pt, PoseStack ps, MultiBufferSource buffers) {
        float time = entity.tickCount + pt;
        float pulse = 0.55F + 0.15F * Mth.sin(time * 0.09F);
        ps.pushPose();
        ps.translate(0.0F, 0.03F, 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(time * 0.8F));
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.eyes(CIRCLE));
        float s = 1.1F;
        int col = (int) (pulse * 255);
        quadVertex(vc, ps, m, -s, -s, 0, 0, col);
        quadVertex(vc, ps, m, -s, s, 0, 1, col);
        quadVertex(vc, ps, m, s, s, 1, 1, col);
        quadVertex(vc, ps, m, s, -s, 1, 0, col);
        // and the other face, so it shows whichever way round the cull falls
        quadVertex(vc, ps, m, s, -s, 1, 0, col);
        quadVertex(vc, ps, m, s, s, 1, 1, col);
        quadVertex(vc, ps, m, -s, s, 0, 1, col);
        quadVertex(vc, ps, m, -s, -s, 0, 0, col);
        ps.popPose();
    }

    private static void quadVertex(VertexConsumer vc, PoseStack ps, Matrix4f m, float x, float z, float u, float v, int col) {
        vc.vertex(m, x, 0.0F, z).color(col, col, col, col).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(ps.last().normal(), 0.0F, 1.0F, 0.0F).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(AstralBodyEntity entity) {
        return skinTexture(entity);
    }

    @Override
    protected boolean shouldShowName(AstralBodyEntity entity) {
        return super.shouldShowName(entity) && entity.hasCustomName() && entity == entityRenderDispatcher.crosshairPickEntity;
    }
}

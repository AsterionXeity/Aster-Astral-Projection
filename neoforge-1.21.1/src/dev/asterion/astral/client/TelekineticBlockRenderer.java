package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.TelekineticBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Draws a block held by the mind. Blocks orbiting the local player are see-through in first person so they never
 * hide the view; in third person, and to everyone else, they are solid.
 */
public final class TelekineticBlockRenderer extends EntityRenderer<TelekineticBlockEntity> {
    public TelekineticBlockRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(TelekineticBlockEntity e, Frustum frustum, double x, double y, double z) {
        // orbiting blocks are drawn around their owner, not where the server last put them
        if (e.getMode() == TelekineticBlockEntity.ORBIT || e.getMode() == TelekineticBlockEntity.HELD) return e.distanceToSqr(x, y, z) < 96 * 96;
        return super.shouldRender(e, frustum, x, y, z);
    }

    @Override
    public void render(TelekineticBlockEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int packedLight) {
        BlockState state = e.getBlockState();
        if (state.getRenderShape() != RenderShape.MODEL) return;
        Minecraft mc = Minecraft.getInstance();
        byte mode = e.getMode();
        boolean ghost = mode != TelekineticBlockEntity.THROWN && e.owner() == mc.player && !mc.gameRenderer.getMainCamera().isDetached();
        float alpha = ghost ? (float) (double) AstralConfig.ORBIT_OPACITY.get() : 1.0F;
        if (alpha <= 0.01F) return;

        Vec3 base = e.getPosition(pt);
        Vec3 at = e.visualPosition(pt);
        float time = e.tickCount + pt;
        ps.pushPose();
        ps.translate(at.x - base.x, at.y - base.y + 0.5, at.z - base.z);
        if (mode == TelekineticBlockEntity.THROWN) {
            ps.mulPose(Axis.XP.rotationDegrees(time * 25.0F));
            ps.mulPose(Axis.ZP.rotationDegrees(time * 17.0F));
        } else {
            ps.mulPose(Axis.YP.rotationDegrees(time * 2.5F + e.getId() * 37.0F));
            ps.mulPose(Axis.XP.rotationDegrees(Mth.sin(time * 0.05F + e.getId()) * 12.0F));
        }
        if (mode == TelekineticBlockEntity.ORBIT) ps.scale(0.8F, 0.8F, 0.8F);
        ps.translate(-0.5, -0.5, -0.5);

        int lit = LevelRenderer.getLightColor(e.level(), BlockPos.containing(at.x, at.y + 0.5, at.z));
        lit = LightTexture.pack(Math.max(LightTexture.block(lit), 9), LightTexture.sky(lit));
        if (alpha >= 0.999F) {
            mc.getBlockRenderer().renderSingleBlock(state, ps, buffers, lit, OverlayTexture.NO_OVERLAY);
        } else {
            BakedModel model = mc.getBlockRenderer().getBlockModel(state);
            int c;
            try {
                c = mc.getBlockColors().getColor(state, null, null, 0);
            } catch (RuntimeException ex) {
                c = -1;
            }
            float r = c == -1 ? 1.0F : (c >> 16 & 255) / 255.0F;
            float g = c == -1 ? 1.0F : (c >> 8 & 255) / 255.0F;
            float b = c == -1 ? 1.0F : (c & 255) / 255.0F;
            // over the finished world, as spirits are: a shader pack would leave out its clouds and fog behind anything see-through
            VertexConsumer vc = BodyAura.figure(TextureAtlas.LOCATION_BLOCKS, 1.0F, 1.0F, 1.0F, alpha, 0.0F, 0.0F, 0.0F);
            if (vc == null) vc = new TintedConsumer(buffers.getBuffer(Sheets.translucentCullBlockSheet()), 1.0F, 1.0F, 1.0F, alpha);
            mc.getBlockRenderer().getModelRenderer().renderModel(ps.last(), vc, state, model, r, g, b, lit, OverlayTexture.NO_OVERLAY);
        }
        ps.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(TelekineticBlockEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}

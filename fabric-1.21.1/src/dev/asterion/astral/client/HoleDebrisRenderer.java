package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.asterion.astral.HoleDebrisEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/** A torn-loose block, tumbling as it falls in. */
public class HoleDebrisRenderer extends EntityRenderer<HoleDebrisEntity> {
    public HoleDebrisRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.0F;
    }

    @Override
    public void render(HoleDebrisEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        BlockState state = e.getBlockState();
        if (state.getRenderShape() != RenderShape.MODEL) return;
        float spin = Mth.lerp(pt, e.spinO, e.spin);
        ps.pushPose();
        ps.translate(0.0F, 0.45F, 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(spin + e.getId() * 47.0F));
        ps.mulPose(Axis.XP.rotationDegrees(spin * 0.7F + e.getId() * 31.0F));
        ps.scale(0.85F, 0.85F, 0.85F);
        ps.translate(-0.5F, -0.5F, -0.5F);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, ps, buffers, light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
        super.render(e, yaw, pt, ps, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(HoleDebrisEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}

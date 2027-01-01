package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.StarfallEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws nothing: a constellation reaches from the ground to high in the sky, far outside what the game would cull an
 * entity by, so all of it is drawn with the mod's other effects instead (see {@link ClientStarfall}).
 */
public class StarfallRenderer extends EntityRenderer<StarfallEntity> {
    public StarfallRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(StarfallEntity e, Frustum frustum, double x, double y, double z) {
        return false;
    }

    @Override
    public void render(StarfallEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
    }

    @Override
    public ResourceLocation getTextureLocation(StarfallEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}

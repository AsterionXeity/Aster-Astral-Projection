package dev.asterion.astral.client;

import dev.asterion.astral.MarvelEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

/** Nothing: what hangs in the sky is drawn over the finished picture ({@link Spectacle}, {@link Lumen}). */
public class MarvelRenderer extends EntityRenderer<MarvelEntity> {
    public MarvelRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(MarvelEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}

package dev.asterion.astral.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.AstralRegistry;
import dev.asterion.astral.client.BodyAura;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Treat a phasing spirit like a spectator for chunk culling, so caves stay visible from inside rock. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @ModifyArg(method = "renderLevel", require = 0, index = 3, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;setupRender(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;ZZ)V"))
    private boolean asterian_astral$seeThroughRock(boolean spectator) {
        return spectator || AstralRegistry.localPhasing;
    }

    /** Through a rift only the part of the far side that it covers is looked for. (prepareCullFrustum) */
    @ModifyVariable(method = "prepareCullFrustum", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private org.joml.Matrix4f asterian_astral$riftCrop(org.joml.Matrix4f projection) {
        return dev.asterion.astral.client.RiftView.crop(projection);
    }

    /** Buried in rock, a spirit sees no sky through the stone. */
    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true, require = 0)
    private void asterian_astral$noSkyInRock(CallbackInfo ci) {
        if (AstralRegistry.hideSky) ci.cancel();
    }

    /** Whoever wears the astral light is marked for the mod's own aura layer as they are drawn. */
    @ModifyVariable(method = "renderEntity", at = @At("HEAD"), argsOnly = true)
    private MultiBufferSource asterian_astral$auraBegin(MultiBufferSource src, Entity entity, double x, double y, double z, float pt, PoseStack ps, MultiBufferSource same) {
        return BodyAura.begin(entity, pt, src);
    }

    @Inject(method = "renderEntity", at = @At("RETURN"))
    private void asterian_astral$auraEnd(CallbackInfo ci) {
        BodyAura.end();
    }
}

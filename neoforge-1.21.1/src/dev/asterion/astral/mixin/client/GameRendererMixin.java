package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.AstralFx;
import dev.asterion.astral.client.RiftView;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the far side of rifts before the world, and keeps the astral screen effect from being switched off by accident. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    /** The game's hidden F4 switch turns screen effects off and leaves them off between the two third-person views. */
    @Inject(method = "togglePostEffect", at = @At("HEAD"), cancellable = true, require = 0)
    private void asterian_astral$keepEffect(CallbackInfo ci) {
        if (AstralFx.running()) ci.cancel();
    }

    @Inject(method = "renderLevel", at = @At("HEAD"), require = 0)
    private void asterian_astral$riftView(DeltaTracker delta, CallbackInfo ci) {
        GameRenderer self = (GameRenderer) (Object) this;
        RiftView.before(self, delta.getGameTimeDeltaPartialTick(true), () -> self.renderLevel(delta));
    }

    @Inject(method = "resetProjectionMatrix", at = @At("HEAD"), require = 0)
    private void asterian_astral$riftClip(Matrix4f projection, CallbackInfo ci) {
        RiftView.clip(projection);
    }
}

package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.AstralFx;
import dev.asterion.astral.client.HandAura;
import dev.asterion.astral.client.Lumen;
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

    /** The world is drawn. */
    @Inject(method = "renderLevel", at = @At("RETURN"), require = 0)
    private void asterian_astral$morning(CallbackInfo ci) {
        Lumen.arm();
    }

    /** The world and its screen effects are done, the interface is not drawn yet: here the great effects go over the picture. */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V", shift = At.Shift.AFTER), require = 0)
    private void asterian_astral$lumen(DeltaTracker delta, boolean world, CallbackInfo ci) {
        Lumen.compose();
        HandAura.finish(delta.getGameTimeDeltaPartialTick(false));
    }

    @Inject(method = "resetProjectionMatrix", at = @At("HEAD"), require = 0)
    private void asterian_astral$riftClip(Matrix4f projection, CallbackInfo ci) {
        RiftView.clip(projection);
    }
}

package dev.asterion.astral.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.client.AstralFx;
import dev.asterion.astral.client.HandAura;
import dev.asterion.astral.client.Lumen;
import dev.asterion.astral.client.RiftView;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the far side of rifts before the world, and keeps the astral screen effect from being switched off by accident. (SRG names: no refmap.) */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    /** togglePostEffect: the game's hidden F4 switch turns screen effects off and leaves them off between the two third-person views. */
    @Inject(method = "m_109130_", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void asterian_astral$keepEffect(CallbackInfo ci) {
        if (AstralFx.running()) ci.cancel();
    }

    /** renderLevel(float, long, PoseStack) */
    @Inject(method = "m_109089_", at = @At("HEAD"), require = 0, remap = false)
    private void asterian_astral$riftView(float pt, long nanos, PoseStack ps, CallbackInfo ci) {
        GameRenderer self = (GameRenderer) (Object) this;
        RiftView.before(self, pt, () -> self.renderLevel(pt, nanos, new PoseStack()));
    }

    /** The world is drawn. */
    @Inject(method = "m_109089_", at = @At("RETURN"), require = 0, remap = false)
    private void asterian_astral$morning(CallbackInfo ci) {
        Lumen.arm();
    }

    /** render: the world and its screen effects are done, the interface is not drawn yet: here the great effects go over the picture. */
    @Inject(method = "m_109093_", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;m_83947_(Z)V", shift = At.Shift.AFTER, remap = false), require = 0, remap = false)
    private void asterian_astral$lumen(float pt, long nanos, boolean world, CallbackInfo ci) {
        Lumen.compose();
        HandAura.finish(pt);
    }

    /** resetProjectionMatrix(Matrix4f) */
    @Inject(method = "m_252879_", at = @At("HEAD"), require = 0, remap = false)
    private void asterian_astral$riftClip(Matrix4f projection, CallbackInfo ci) {
        RiftView.clip(projection);
    }
}

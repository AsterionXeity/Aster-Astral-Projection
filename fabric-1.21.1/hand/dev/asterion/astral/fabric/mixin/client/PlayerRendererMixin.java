package dev.asterion.astral.fabric.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.fabric.neoforge.client.event.RenderPlayerEvent;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$before(AbstractClientPlayer p, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new RenderPlayerEvent.Pre(p, (PlayerRenderer) (Object) this, pt, pose, buffers, light)).isCanceled()) ci.cancel();
    }

    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("TAIL"))
    private void asterian_astral$after(AbstractClientPlayer p, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new RenderPlayerEvent.Post(p, (PlayerRenderer) (Object) this, pt, pose, buffers, light));
    }
}

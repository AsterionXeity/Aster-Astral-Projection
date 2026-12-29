package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.ClientAstral;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A spirit walking about in another's body looks like the body, not like itself. (SRG names: no refmap.) */
@Mixin(AbstractClientPlayer.class)
public abstract class PlayerSkinMixin {
    // getSkinTextureLocation
    @Inject(method = "m_108560_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$borrowedSkin(CallbackInfoReturnable<ResourceLocation> cir) {
        PlayerInfo host = ClientAstral.hostOf((AbstractClientPlayer) (Object) this);
        if (host != null) cir.setReturnValue(host.getSkinLocation());
    }

    // getModelName
    @Inject(method = "m_108564_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$borrowedModel(CallbackInfoReturnable<String> cir) {
        PlayerInfo host = ClientAstral.hostOf((AbstractClientPlayer) (Object) this);
        if (host != null) cir.setReturnValue(host.getModelName());
    }
}

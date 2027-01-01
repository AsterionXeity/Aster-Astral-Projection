package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.ClientAstral;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A spirit walking about in another's body looks like the body, not like itself. */
@Mixin(AbstractClientPlayer.class)
public abstract class PlayerSkinMixin {
    @Inject(method = "getSkin", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$borrowedSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        PlayerInfo host = ClientAstral.hostOf((AbstractClientPlayer) (Object) this);
        if (host != null) cir.setReturnValue(host.getSkin());
    }
}

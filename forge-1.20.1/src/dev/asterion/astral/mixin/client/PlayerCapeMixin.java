package dev.asterion.astral.mixin.client;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A flyer's cape streams along the body. Set at its source, so mods that draw capes their own way follow it too. */
@Mixin(Player.class)
public abstract class PlayerCapeMixin {
    @Inject(method = "m_36377_", at = @At("TAIL"), require = 0, remap = false) // moveCloak
    private void asterian_astral$streamCape(CallbackInfo ci) {
        Player p = (Player) (Object) this;
        if (p.level().isClientSide()) dev.asterion.astral.client.ClientAstral.hangCape(p);
    }
}

package dev.asterion.astral.fabric.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.asterion.astral.fabric.neoforge.client.event.ComputeFovModifierEvent;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
    @ModifyReturnValue(method = "getFieldOfViewModifier", at = @At("RETURN"))
    private float asterian_astral$fov(float is) {
        return NeoForge.EVENT_BUS.post(new ComputeFovModifierEvent((AbstractClientPlayer) (Object) this, is)).getNewFovModifier();
    }
}

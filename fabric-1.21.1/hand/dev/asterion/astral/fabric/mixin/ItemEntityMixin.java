package dev.asterion.astral.fabric.mixin;

import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import dev.asterion.astral.fabric.neoforge.common.util.TriState;
import dev.asterion.astral.fabric.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$touch(Player p, CallbackInfo ci) {
        if (!p.level().isClientSide && NeoForge.EVENT_BUS.post(new ItemEntityPickupEvent.Pre(p)).can == TriState.FALSE) ci.cancel();
    }
}

package dev.asterion.astral.mixin;

import dev.asterion.astral.AstralRegistry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An intangible spirit neither shoves nor gets shoved, and cannot be clicked on. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$notPushable(CallbackInfoReturnable<Boolean> cir) {
        if (AstralRegistry.intangible((Entity) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$notPickable(CallbackInfoReturnable<Boolean> cir) {
        if (AstralRegistry.intangible((Entity) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$noShoving(CallbackInfo ci) {
        if (AstralRegistry.intangible((Entity) (Object) this)) ci.cancel();
    }
}

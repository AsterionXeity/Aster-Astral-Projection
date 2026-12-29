package dev.asterion.astral.mixin;

import dev.asterion.astral.AstralRegistry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An intangible spirit neither shoves nor gets shoved, and cannot be clicked on. (SRG names: no refmap.) */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    // isPushable
    @Inject(method = "m_6094_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$notPushable(CallbackInfoReturnable<Boolean> cir) {
        if (AstralRegistry.intangible((Entity) (Object) this)) cir.setReturnValue(false);
    }

    // isPickable
    @Inject(method = "m_6087_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$notPickable(CallbackInfoReturnable<Boolean> cir) {
        if (AstralRegistry.intangible((Entity) (Object) this)) cir.setReturnValue(false);
    }

    // pushEntities
    @Inject(method = "m_6138_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$noShoving(CallbackInfo ci) {
        if (AstralRegistry.intangible((Entity) (Object) this)) ci.cancel();
    }
}

package dev.asterion.astral.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import dev.asterion.astral.fabric.neoforge.event.entity.living.LivingEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.living.LivingFallEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityHooks {
    @WrapMethod(method = "hurt")
    private boolean asterian_astral$hurt(DamageSource source, float amount, Operation<Boolean> then) {
        LivingEntity me = (LivingEntity) (Object) this;
        if (me.level().isClientSide || me.isDeadOrDying() || me.isInvulnerableTo(source)) return then.call(source, amount);
        LivingIncomingDamageEvent e = NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(me, source, amount));
        return !e.isCanceled() && then.call(source, e.getAmount());
    }

    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$fall(float distance, float by, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (NeoForge.EVENT_BUS.post(new LivingFallEvent((LivingEntity) (Object) this)).isCanceled()) cir.setReturnValue(false);
    }

    @ModifyReturnValue(method = "getVisibilityPercent", at = @At("RETURN"))
    private double asterian_astral$seen(double is, @Local(argsOnly = true) Entity by) {
        return NeoForge.EVENT_BUS.post(new LivingEvent.LivingVisibilityEvent((LivingEntity) (Object) this, is)).share();
    }
}

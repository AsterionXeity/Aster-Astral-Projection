package dev.asterion.astral.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import dev.asterion.astral.fabric.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Mob.class)
public abstract class MobMixin {
    @WrapMethod(method = "setTarget")
    private void asterian_astral$target(LivingEntity to, Operation<Void> then) {
        if (to == null) {
            then.call(to);
            return;
        }
        LivingChangeTargetEvent e = NeoForge.EVENT_BUS.post(new LivingChangeTargetEvent((Mob) (Object) this, to));
        if (!e.isCanceled()) then.call(e.getNewAboutToBeSetTarget());
    }
}

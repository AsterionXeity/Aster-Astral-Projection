package dev.asterion.astral.mixin.client;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * A flier's legs do not walk: while a player flies (as a spirit, or by telekinesis) the walk animation is fed no
 * movement, so the stride dies away. Every animator reads the stride from here (vanilla, Custom Player Models and
 * resource-pack animations alike), so this stops the walking legs under all of them, not only under our own pose.
 */
@Mixin(LivingEntity.class)
public abstract class WalkAnimationMixin {
    @ModifyVariable(method = "m_267689_", at = @At("HEAD"), argsOnly = true, require = 0, remap = false) // updateWalkAnimation
    private float asterian_astral$noStrideInFlight(float movement) {
        return dev.asterion.astral.client.ClientAstral.flightPosed((LivingEntity) (Object) this) ? 0.0F : movement;
    }
}

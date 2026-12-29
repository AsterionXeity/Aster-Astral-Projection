package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.BodyAura;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Aura sight and ESP show invisible creatures too: their body draws nothing but still gives its shape to the aura layer. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Inject(method = "m_7225_", at = @At("RETURN"), cancellable = true, remap = false) // getRenderType
    private void asterian_astral$unseen(LivingEntity entity, boolean visible, boolean translucent, boolean glowing, CallbackInfoReturnable<RenderType> cir) {
        if (cir.getReturnValue() != null) return;
        RenderType shape = BodyAura.unseen(((LivingEntityRenderer) (Object) this).getTextureLocation(entity));
        if (shape != null) cir.setReturnValue(shape);
    }
}

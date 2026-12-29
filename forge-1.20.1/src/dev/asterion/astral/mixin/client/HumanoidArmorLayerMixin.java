package dev.asterion.astral.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.client.ClientAstral;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A spirit wears no armour. Filtering its buffers is not enough: animated armour (GeckoLib, AzureLib) draws into the
 * game's own buffers, so the whole layer is skipped. The body left behind keeps its armour.
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    @Inject(method = "m_6494_(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$noArmor(PoseStack ps, MultiBufferSource src, int light, LivingEntity entity, float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
        if (ClientAstral.hidesArmor()) ci.cancel();
    }
}

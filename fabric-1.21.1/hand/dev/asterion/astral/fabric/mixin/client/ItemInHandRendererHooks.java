package dev.asterion.astral.fabric.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.fabric.neoforge.client.event.RenderHandEvent;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererHooks {
    @WrapOperation(method = "renderHandsWithItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void asterian_astral$hand(ItemInHandRenderer me, AbstractClientPlayer p, float pt, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> then) {
        if (!NeoForge.EVENT_BUS.post(new RenderHandEvent(hand, pose, buffers, light, pt, pitch, swing, equip, stack)).isCanceled()) then.call(me, p, pt, pitch, hand, swing, stack, equip, pose, buffers, light);
    }
}

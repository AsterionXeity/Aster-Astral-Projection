package dev.asterion.astral.fabric.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.fabric.neoforge.client.event.RenderNameTagEvent;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import dev.asterion.astral.fabric.neoforge.common.util.TriState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "renderNameTag", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$name(Entity e, Component name, PoseStack pose, MultiBufferSource buffers, int light, float pt, CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new RenderNameTagEvent(e)).can == TriState.FALSE) ci.cancel();
    }
}

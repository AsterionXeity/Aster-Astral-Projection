package dev.asterion.astral.fabric.mixin.client;

import dev.asterion.astral.fabric.neoforge.client.event.RenderLevelStageEvent;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererHooks {
    @Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=blockentities"))
    private void asterian_astral$entities(DeltaTracker pt, boolean outline, Camera cam, GameRenderer r, LightTexture light, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new RenderLevelStageEvent(RenderLevelStageEvent.Stage.AFTER_ENTITIES, view, projection, pt, cam));
    }

    @Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=destroyProgress"))
    private void asterian_astral$blocks(DeltaTracker pt, boolean outline, Camera cam, GameRenderer r, LightTexture light, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new RenderLevelStageEvent(RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES, view, projection, pt, cam));
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/ParticleEngine;render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;F)V", shift = At.Shift.AFTER))
    private void asterian_astral$particles(DeltaTracker pt, boolean outline, Camera cam, GameRenderer r, LightTexture light, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new RenderLevelStageEvent(RenderLevelStageEvent.Stage.AFTER_PARTICLES, view, projection, pt, cam));
    }
}

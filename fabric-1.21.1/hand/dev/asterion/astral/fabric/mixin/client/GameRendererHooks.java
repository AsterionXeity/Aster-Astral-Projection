package dev.asterion.astral.fabric.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.asterion.astral.fabric.Turned;
import dev.asterion.astral.fabric.neoforge.client.event.RenderFrameEvent;
import dev.asterion.astral.fabric.neoforge.client.event.RenderLevelStageEvent;
import dev.asterion.astral.fabric.neoforge.client.event.ViewportEvent;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererHooks {
    @Shadow
    @Final
    private Camera mainCamera;

    @Inject(method = "render", at = @At("HEAD"))
    private void asterian_astral$before(DeltaTracker pt, boolean world, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new RenderFrameEvent.Pre(pt));
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void asterian_astral$after(DeltaTracker pt, boolean world, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new RenderFrameEvent.Post(pt));
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V", shift = At.Shift.AFTER))
    private void asterian_astral$turn(DeltaTracker delta, CallbackInfo ci) {
        ViewportEvent.ComputeCameraAngles e = NeoForge.EVENT_BUS.post(new ViewportEvent.ComputeCameraAngles(mainCamera, delta.getGameTimeDeltaPartialTick(true), mainCamera.getYRot(), mainCamera.getXRot()));
        ((Turned) mainCamera).asterian_astral$turn(e.getYaw(), e.getPitch(), e.getRoll());
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
    private void asterian_astral$level(LevelRenderer r, DeltaTracker pt, boolean outline, Camera cam, GameRenderer me, LightTexture light, Matrix4f view, Matrix4f projection, Operation<Void> then) {
        then.call(r, pt, outline, cam, me, light, view, projection);
        NeoForge.EVENT_BUS.post(new RenderLevelStageEvent(RenderLevelStageEvent.Stage.AFTER_LEVEL, view, projection, pt, cam));
    }

    @ModifyReturnValue(method = "getFov", at = @At("RETURN"))
    private double asterian_astral$fov(double is, @Local(argsOnly = true) Camera cam, @Local(argsOnly = true) float pt, @Local(argsOnly = true) boolean configured) {
        return NeoForge.EVENT_BUS.post(new ViewportEvent.ComputeFov(cam, pt, is, configured)).getFOV();
    }
}

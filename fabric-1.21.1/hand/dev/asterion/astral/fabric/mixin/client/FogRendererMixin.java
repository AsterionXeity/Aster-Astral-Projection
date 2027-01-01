package dev.asterion.astral.fabric.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.asterion.astral.fabric.neoforge.client.event.ViewportEvent;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @Shadow
    private static float fogRed;
    @Shadow
    private static float fogGreen;
    @Shadow
    private static float fogBlue;

    @Inject(method = "setupFog", at = @At("TAIL"))
    private static void asterian_astral$fog(Camera cam, FogRenderer.FogMode mode, float far, boolean thick, float pt, CallbackInfo ci) {
        ViewportEvent.RenderFog e = NeoForge.EVENT_BUS.post(new ViewportEvent.RenderFog(cam, pt, RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd()));
        if (!e.isCanceled()) return;
        RenderSystem.setShaderFogStart(e.getNearPlaneDistance());
        RenderSystem.setShaderFogEnd(e.getFarPlaneDistance());
    }

    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void asterian_astral$colour(Camera cam, float pt, ClientLevel level, int distance, float dark, CallbackInfo ci) {
        ViewportEvent.ComputeFogColor e = NeoForge.EVENT_BUS.post(new ViewportEvent.ComputeFogColor(cam, pt, fogRed, fogGreen, fogBlue));
        if (e.getRed() == fogRed && e.getGreen() == fogGreen && e.getBlue() == fogBlue) return;
        fogRed = e.getRed();
        fogGreen = e.getGreen();
        fogBlue = e.getBlue();
        RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);
    }
}

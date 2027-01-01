package dev.asterion.astral.fabric.mixin.client;

import dev.asterion.astral.fabric.neoforge.client.event.InputEvent;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$scroll(long window, double dx, double dy, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (window != mc.getWindow().getWindow() || mc.getOverlay() != null || mc.screen != null || mc.player == null || dy == 0.0) return;
        if (NeoForge.EVENT_BUS.post(new InputEvent.MouseScrollingEvent(dy)).isCanceled()) ci.cancel();
    }
}

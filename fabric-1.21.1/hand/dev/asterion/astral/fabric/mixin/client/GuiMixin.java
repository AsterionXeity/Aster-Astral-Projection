package dev.asterion.astral.fabric.mixin.client;

import dev.asterion.astral.client.FabricHud;
import dev.asterion.astral.fabric.neoforge.client.event.RenderGuiLayerEvent;
import dev.asterion.astral.fabric.neoforge.client.gui.VanillaGuiLayers;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Unique
    private static void asterian_astral$ask(ResourceLocation layer, CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Pre(layer)).isCanceled()) ci.cancel();
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderCrosshair(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.CROSSHAIR, ci);
    }

    @Inject(method = "renderItemHotbar", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderItemHotbar(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.HOTBAR, ci);
    }

    @Inject(method = "renderPlayerHealth", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderPlayerHealth(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.PLAYER_HEALTH, ci);
    }

    @Inject(method = "renderVehicleHealth", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderVehicleHealth(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.VEHICLE_HEALTH, ci);
    }

    @Inject(method = "renderExperienceBar", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderExperienceBar(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.EXPERIENCE_BAR, ci);
    }

    @Inject(method = "renderExperienceLevel", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderExperienceLevel(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.EXPERIENCE_LEVEL, ci);
    }

    @Inject(method = "renderSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderSelectedItemName(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.SELECTED_ITEM_NAME, ci);
    }

    @Inject(method = "renderJumpMeter", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderJumpMeter(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.JUMP_METER, ci);
    }

    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderEffects(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.EFFECTS, ci);
    }

    @Inject(method = "renderScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderScoreboardSidebar(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.SCOREBOARD_SIDEBAR, ci);
    }

    @Inject(method = "renderOverlayMessage", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderOverlayMessage(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.OVERLAY_MESSAGE, ci);
    }

    @Inject(method = "renderTitle", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderTitle(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.TITLE, ci);
    }

    @Inject(method = "renderChat", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderChat(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.CHAT, ci);
    }

    @Inject(method = "renderTabList", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderTabList(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.TAB_LIST, ci);
    }

    @Inject(method = "renderSleepOverlay", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$renderSleepOverlay(CallbackInfo ci) {
        asterian_astral$ask(VanillaGuiLayers.SLEEP_OVERLAY, ci);
    }

    /** Over the pumpkin and the vignette, under everything else. */
    @Inject(method = "renderCameraOverlays", at = @At("TAIL"))
    private void asterian_astral$overlay(GuiGraphics g, DeltaTracker pt, CallbackInfo ci) {
        FabricHud.overlay(g, pt);
    }

    @Inject(method = "renderHotbarAndDecorations", at = @At("HEAD"))
    private void asterian_astral$tooltip(GuiGraphics g, DeltaTracker pt, CallbackInfo ci) {
        FabricHud.tooltip(g);
    }
}

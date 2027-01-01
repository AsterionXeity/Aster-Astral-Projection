package dev.asterion.astral.fabric.mixin.client;

import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.fabric.neoforge.client.event.ClientPlayerNetworkEvent;
import dev.asterion.astral.fabric.neoforge.client.event.InputEvent;
import dev.asterion.astral.fabric.neoforge.client.event.ScreenEvent;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow
    private int rightClickDelay;
    @Shadow
    protected int missTime;
    @Shadow
    public LocalPlayer player;
    @Shadow
    public HitResult hitResult;
    @Shadow
    public ClientLevel level;
    @Shadow
    public MultiPlayerGameMode gameMode;

    @Unique
    private boolean asterian_astral$taken(int button) {
        InputEvent.InteractionKeyMappingTriggered e = NeoForge.EVENT_BUS.post(new InputEvent.InteractionKeyMappingTriggered(button));
        if (e.isCanceled() && e.shouldSwingHand()) player.swing(InteractionHand.MAIN_HAND);
        return e.isCanceled();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$attack(CallbackInfoReturnable<Boolean> cir) {
        if (missTime <= 0 && player != null && hitResult != null && asterian_astral$taken(0)) cir.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$dig(boolean down, CallbackInfo ci) {
        if (down && missTime <= 0 && player != null && !player.isUsingItem() && hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && !level.getBlockState(hit.getBlockPos()).isAir() && asterian_astral$taken(0)) ci.cancel();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$use(CallbackInfo ci) {
        if (player == null || gameMode.isDestroying() || player.isHandsBusy() || !asterian_astral$taken(1)) return;
        rightClickDelay = 4;
        ci.cancel();
    }

    @Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$pick(CallbackInfo ci) {
        if (player != null && hitResult != null && hitResult.getType() != HitResult.Type.MISS && asterian_astral$taken(2)) ci.cancel();
    }

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$screen(Screen to, CallbackInfo ci) {
        if (to != null && NeoForge.EVENT_BUS.post(new ScreenEvent.Opening(to)).isCanceled()) ci.cancel();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At("HEAD"))
    private void asterian_astral$leave(Screen to, boolean keep, CallbackInfo ci) {
        if (player != null) NeoForge.EVENT_BUS.post(new ClientPlayerNetworkEvent.LoggingOut());
        AstralConfig.SERVER_SPEC.forgetHeard();
    }
}

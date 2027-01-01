package dev.asterion.astral.fabric.mixin;

import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import dev.asterion.astral.fabric.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {
    @Shadow
    @Final
    private Entity entity;

    @Inject(method = "addPairing", at = @At("TAIL"))
    private void asterian_astral$seen(ServerPlayer by, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.StartTracking(by, entity));
    }
}

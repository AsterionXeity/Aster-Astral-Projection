package dev.asterion.astral.fabric.mixin;

import dev.asterion.astral.fabric.ServerHooks;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import dev.asterion.astral.fabric.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Inject(method = "placeNewPlayer", at = @At("TAIL"))
    private void asterian_astral$joined(Connection line, ServerPlayer p, CommonListenerCookie cookie, CallbackInfo ci) {
        ServerHooks.joined(p);
    }

    @Inject(method = "remove", at = @At("HEAD"))
    private void asterian_astral$left(ServerPlayer p, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(p));
    }
}

package dev.asterion.astral.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import dev.asterion.astral.fabric.neoforge.event.entity.EntityTravelToDimensionEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.item.ItemTossEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.living.LivingDeathEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerHooks {
    /** Something let go of on purpose (not spilled at death): it may stay in the hand. */
    @WrapOperation(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private ItemEntity asterian_astral$toss(ServerPlayer me, ItemStack stack, boolean around, boolean named, Operation<ItemEntity> then) {
        ItemEntity item = then.call(me, stack, around, named);
        return item == null || around || !NeoForge.EVENT_BUS.post(new ItemTossEvent(item, me)).isCanceled() ? item : null;
    }

    @Inject(method = "die", at = @At("HEAD"))
    private void asterian_astral$die(DamageSource source, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new LivingDeathEvent((ServerPlayer) (Object) this));
    }

    @Inject(method = "setGameMode", at = @At("HEAD"))
    private void asterian_astral$mode(GameType to, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayer me = (ServerPlayer) (Object) this;
        if (me.gameMode.getGameModeForPlayer() != to) NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangeGameModeEvent(me));
    }

    @Inject(method = "changeDimension", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$travel(DimensionTransition to, CallbackInfoReturnable<Entity> cir) {
        if (NeoForge.EVENT_BUS.post(new EntityTravelToDimensionEvent((ServerPlayer) (Object) this)).isCanceled()) cir.setReturnValue(null);
    }
}

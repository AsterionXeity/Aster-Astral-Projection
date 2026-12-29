package dev.asterion.astral.mixin;

import dev.asterion.astral.AstralRegistry;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {
    /** Player.tick resets noPhysics to isSpectator() every tick; a phasing spirit keeps it on. */
    @Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;noPhysics:Z", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void asterian_astral$phase(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (AstralRegistry.phases(self)) {
            self.noPhysics = true;
            self.setOnGround(false);
        }
    }

    /** Inside walls vanilla would squash the spirit into a crawl; keep it upright. */
    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$upright(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (AstralRegistry.upright(self)) {
            self.setPose(Pose.STANDING);
            ci.cancel();
        }
    }

    /** A dreamer with a visitor sleeps on: the night is not skipped out from under them. */
    @Inject(method = "isSleepingLongEnough", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$dreaming(CallbackInfoReturnable<Boolean> cir) {
        if (dev.asterion.astral.Dreams.visited((Player) (Object) this)) cir.setReturnValue(false);
    }

    /** Holding another's inventory: it is still your own that is written to disk. */
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void asterian_astral$ownThings(net.minecraft.nbt.CompoundTag tag, CallbackInfo ci) {
        dev.asterion.astral.Exchange.saved((Player) (Object) this, tag);
    }

    @Inject(method = "canBeHitByProjectile", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$noProjectiles(CallbackInfoReturnable<Boolean> cir) {
        if (AstralRegistry.intangible((Player) (Object) this)) cir.setReturnValue(false);
    }
}

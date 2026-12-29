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

/** SRG names: no refmap. */
@Mixin(Player.class)
public abstract class PlayerMixin {
    /** Player.tick (m_8119_) resets noPhysics (f_19794_) to isSpectator() every tick; a phasing spirit keeps it on. */
    @Inject(method = "m_8119_", remap = false, at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;f_19794_:Z",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER, remap = false))
    private void asterian_astral$phase(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (AstralRegistry.phases(self)) {
            self.noPhysics = true;
            self.setOnGround(false);
        }
    }

    /** updatePlayerPose: inside walls vanilla would squash the spirit into a crawl; keep it upright. */
    @Inject(method = "m_7594_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$upright(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (AstralRegistry.upright(self)) {
            self.setPose(Pose.STANDING);
            ci.cancel();
        }
    }

    /** isSleepingLongEnough: a dreamer with a visitor sleeps on, so the night is not skipped out from under them. */
    @Inject(method = "m_36317_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$dreaming(CallbackInfoReturnable<Boolean> cir) {
        if (dev.asterion.astral.Dreams.visited((Player) (Object) this)) cir.setReturnValue(false);
    }

    /** addAdditionalSaveData: holding another's inventory, it is still your own that is written to disk. */
    @Inject(method = "m_7380_", at = @At("TAIL"), remap = false)
    private void asterian_astral$ownThings(net.minecraft.nbt.CompoundTag tag, CallbackInfo ci) {
        dev.asterion.astral.Exchange.saved((Player) (Object) this, tag);
    }

    // canBeHitByProjectile
    @Inject(method = "m_271807_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$noProjectiles(CallbackInfoReturnable<Boolean> cir) {
        if (AstralRegistry.intangible((Player) (Object) this)) cir.setReturnValue(false);
    }
}

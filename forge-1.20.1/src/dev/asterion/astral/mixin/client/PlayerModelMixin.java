package dev.asterion.astral.mixin.client;

import dev.asterion.astral.AstralRegistry;
import dev.asterion.astral.client.FlightAnimator;
import dev.asterion.astral.client.MeditationAnimator;
import dev.asterion.astral.client.TkFlight;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spirits float and fly with their own limb poses; players about to project, or just back, ease through the meditation pose. (SRG names: no refmap.) */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    /** The models are shared: put back any part a flight pose moved for the last player drawn. */
    @Inject(method = "m_6973_(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"), remap = false)
    private void asterian_astral$restorePose(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        dev.asterion.astral.client.FlightPose.restore((PlayerModel<?>) (Object) this);
    }

    // setupAnim
    @Inject(method = "m_6973_(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"), remap = false)
    private void asterian_astral$flightPose(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        // first-person hands are posed with everything at 0: leave those alone
        if (!(entity instanceof Player p)) return;
        if (ageInTicks == 0.0F) {
            dev.asterion.astral.client.PoseStash.clear(p);
            return;
        }
        if (dev.asterion.astral.client.CombatCompat.firstPersonPass()) {
            dev.asterion.astral.client.PoseStash.clear(p); // your own arms swinging a weapon in first person
            return;
        }
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        if (dev.asterion.astral.client.AstralDoubleRenderer.isDouble(p)) {
            if (dev.asterion.astral.client.AstralDoubleRenderer.isHovering(p)) {
                dev.asterion.astral.client.AstralDoubleRenderer.poseHover(model, p, ageInTicks);
                dev.asterion.astral.client.PoseStash.capture(model, p);
            } else if (dev.asterion.astral.client.AstralDoubleRenderer.isSeated(p)) {
                dev.asterion.astral.client.AstralDoubleRenderer.poseSeated(model, ageInTicks);
                dev.asterion.astral.client.PoseStash.capture(model, p);
            } else {
                dev.asterion.astral.client.PoseStash.clear(p);
            }
            return;
        }
        if (AstralRegistry.isAstral(p)) {
            FlightAnimator.pose(model, p, ageInTicks);
            dev.asterion.astral.client.CombatCompat.swingOver(model, p, ageInTicks);
        } else if (TkFlight.animating(p)) {
            TkFlight.pose(model, p, ageInTicks);
            MeditationAnimator.pose(model, p, ageInTicks); // sitting down in the air, or getting up again
            dev.asterion.astral.client.CombatCompat.swingOver(model, p, ageInTicks);
        } else MeditationAnimator.pose(model, p, ageInTicks);
        dev.asterion.astral.client.ClientCast.pose(model, p, ageInTicks); // arms spread while casting a teleport
        dev.asterion.astral.client.GrimoireLayer.pose(model, p, ageInTicks); // a hand under the floating grimoire
        dev.asterion.astral.client.HoleHands.pose(model, p, ageInTicks); // both hands round a black hole
        // a model pack (FA+Player) animates after this: note this mod's pose so it is laid back over the pack's
        if (MeditationAnimator.active(p) || dev.asterion.astral.client.ClientAstral.flightPosed(p) || dev.asterion.astral.client.ClientCast.posing(p)
                || dev.asterion.astral.client.GrimoireLayer.posing(p) || dev.asterion.astral.client.HoleHands.posing(p)) {
            dev.asterion.astral.client.PoseStash.capture(model, p);
        } else {
            dev.asterion.astral.client.PoseStash.clear(p);
        }
    }
}

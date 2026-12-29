package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.TkFlight;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The camera rises and sinks with the body's slow hover bob in telekinetic flight and in meditation, and rises into the sky for the teleport map. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch, float roll);

    @Shadow
    public abstract Vec3 getPosition();

    @Shadow
    private boolean detached;

    /**
     * The angles are set before a front-facing view mirrors them (pitch flipped, yaw turned round), so the sky view would
     * look up into the clouds and the cast camera away from you. While the teleport has the view it is never mirrored.
     */
    @ModifyVariable(method = "setup", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private boolean asterian_astral$unmirror(boolean mirrored) {
        return mirrored && !dev.asterion.astral.client.ClientTeleport.ownsView();
    }

    @Inject(method = "setup", at = @At("TAIL"), require = 0)
    private void asterian_astral$hoverBob(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo ci) {
        if (dev.asterion.astral.client.RiftView.active()) {
            // looking through a rift: the eye stands beyond it, as you stand before it
            setRotation(dev.asterion.astral.client.RiftView.yaw(), dev.asterion.astral.client.RiftView.pitch(), dev.asterion.astral.client.RiftView.roll());
            setPosition(dev.asterion.astral.client.RiftView.eye());
            this.detached = true;
            return;
        }
        Vec3 off = dev.asterion.astral.client.ClientTeleport.cameraOffset(entity, partialTick);
        double dy = TkFlight.cameraBob(entity, partialTick) + off.y + dev.asterion.astral.client.MeditationAnimator.cameraOffset(entity, partialTick)
                + dev.asterion.astral.client.ClientCast.cameraLift(entity, partialTick);
        if (dy != 0.0 || off.x != 0.0 || off.z != 0.0) setPosition(getPosition().add(off.x, dy, off.z));
        // risen for the sky map: look down on your own body, even from first person
        if (off.y > dev.asterion.astral.client.ClientTeleport.SHOW_SELF_ABOVE) detached = true;
        // casting a teleport: the view swings out to watch your own body
        Vec3 cine = dev.asterion.astral.client.ClientTeleport.cineCamera(entity, partialTick, getPosition());
        if (cine != null) {
            setPosition(cine);
            detached = true;
        }
    }
}

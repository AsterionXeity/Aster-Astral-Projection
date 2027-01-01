package dev.asterion.astral.fabric.mixin.client;

import dev.asterion.astral.fabric.Turned;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Camera.class)
public abstract class CameraTurn implements Turned {
    @Shadow
    private float xRot;
    @Shadow
    private float yRot;
    @Shadow
    @Final
    private Quaternionf rotation;
    @Shadow
    @Final
    private Vector3f forwards;
    @Shadow
    @Final
    private Vector3f up;
    @Shadow
    @Final
    private Vector3f left;
    @Unique
    private float asterian_astral$roll;

    @Override
    public void asterian_astral$turn(float yaw, float pitch, float roll) {
        asterian_astral$roll = roll;
        if (yaw == yRot && pitch == xRot && roll == 0.0F) return;
        yRot = yaw;
        xRot = pitch;
        rotation.rotationYXZ((float) Math.PI - yaw * Mth.DEG_TO_RAD, -pitch * Mth.DEG_TO_RAD, -roll * Mth.DEG_TO_RAD);
        forwards.set(0.0F, 0.0F, -1.0F).rotate(rotation);
        up.set(0.0F, 1.0F, 0.0F).rotate(rotation);
        left.set(-1.0F, 0.0F, 0.0F).rotate(rotation);
    }

    @Override
    public float asterian_astral$roll() {
        return asterian_astral$roll;
    }
}

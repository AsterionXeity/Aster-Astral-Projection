package dev.asterion.astral.fabric;

import net.minecraft.client.Camera;

/** A camera that can be turned to any angle, rolled too (mixin.client.CameraTurn). */
public interface Turned {
    void asterian_astral$turn(float yaw, float pitch, float roll);

    float asterian_astral$roll();

    static float roll(Camera cam) {
        return ((Turned) cam).asterian_astral$roll();
    }
}

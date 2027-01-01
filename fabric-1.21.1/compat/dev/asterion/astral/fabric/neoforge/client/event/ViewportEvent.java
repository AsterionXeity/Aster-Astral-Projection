package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.client.Camera;

public abstract class ViewportEvent extends Event {
    private final Camera camera;
    private final double pt;

    protected ViewportEvent(Camera camera, double pt) {
        this.camera = camera;
        this.pt = pt;
    }

    public Camera getCamera() {
        return camera;
    }

    public double getPartialTick() {
        return pt;
    }

    public static final class RenderFog extends ViewportEvent {
        private float near, far;

        public RenderFog(Camera camera, double pt, float near, float far) {
            super(camera, pt);
            this.near = near;
            this.far = far;
        }

        public float getNearPlaneDistance() {
            return near;
        }

        public float getFarPlaneDistance() {
            return far;
        }

        public void setNearPlaneDistance(float to) {
            near = to;
        }

        public void setFarPlaneDistance(float to) {
            far = to;
        }
    }

    public static final class ComputeFogColor extends ViewportEvent {
        private float red, green, blue;

        public ComputeFogColor(Camera camera, double pt, float red, float green, float blue) {
            super(camera, pt);
            this.red = red;
            this.green = green;
            this.blue = blue;
        }

        public float getRed() {
            return red;
        }

        public float getGreen() {
            return green;
        }

        public float getBlue() {
            return blue;
        }

        public void setRed(float to) {
            red = to;
        }

        public void setGreen(float to) {
            green = to;
        }

        public void setBlue(float to) {
            blue = to;
        }
    }

    public static final class ComputeCameraAngles extends ViewportEvent {
        private float yaw, pitch, roll;

        public ComputeCameraAngles(Camera camera, double pt, float yaw, float pitch) {
            super(camera, pt);
            this.yaw = yaw;
            this.pitch = pitch;
        }

        public float getYaw() {
            return yaw;
        }

        public float getPitch() {
            return pitch;
        }

        public float getRoll() {
            return roll;
        }

        public void setYaw(float to) {
            yaw = to;
        }

        public void setPitch(float to) {
            pitch = to;
        }

        public void setRoll(float to) {
            roll = to;
        }
    }

    public static final class ComputeFov extends ViewportEvent {
        private final boolean configured;
        private double fov;

        public ComputeFov(Camera camera, double pt, double fov, boolean configured) {
            super(camera, pt);
            this.fov = fov;
            this.configured = configured;
        }

        public double getFOV() {
            return fov;
        }

        public void setFOV(double to) {
            fov = to;
        }

        public boolean usedConfiguredFov() {
            return configured;
        }
    }
}

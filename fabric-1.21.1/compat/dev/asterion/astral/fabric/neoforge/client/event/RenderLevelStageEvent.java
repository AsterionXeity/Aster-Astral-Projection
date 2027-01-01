package dev.asterion.astral.fabric.neoforge.client.event;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import org.joml.Matrix4f;

public final class RenderLevelStageEvent extends Event {
    public enum Stage { AFTER_ENTITIES, AFTER_BLOCK_ENTITIES, AFTER_PARTICLES, AFTER_LEVEL }

    private final Stage stage;
    private final Matrix4f view, projection;
    private final DeltaTracker pt;
    private final Camera camera;
    private final PoseStack pose = new PoseStack();

    public RenderLevelStageEvent(Stage stage, Matrix4f view, Matrix4f projection, DeltaTracker pt, Camera camera) {
        this.stage = stage;
        this.view = view;
        this.projection = projection;
        this.pt = pt;
        this.camera = camera;
    }

    public Stage getStage() {
        return stage;
    }

    public PoseStack getPoseStack() {
        return pose;
    }

    public Matrix4f getModelViewMatrix() {
        return view;
    }

    public Matrix4f getProjectionMatrix() {
        return projection;
    }

    public DeltaTracker getPartialTick() {
        return pt;
    }

    public Camera getCamera() {
        return camera;
    }
}

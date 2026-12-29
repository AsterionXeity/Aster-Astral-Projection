package dev.asterion.astral.client;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;

/**
 * Keeps this mod's poses on top of model packs. When a model has just been posed by this mod (meditating, flying, a
 * spirit, the vacated body, a teleport cast), every limb's angles and pivot are noted here; a model pack such as
 * FA+Player then animates the model through Entity Model Features, and once it is done the noted pose is laid back
 * over it (see EmfPoseHook). Without such a pack nothing is ever read back.
 */
public final class PoseStash {
    private record Snap(ModelPart[] parts, float[] v) {}

    private static final Map<Object, Snap> SNAPS = Collections.synchronizedMap(new WeakHashMap<>());

    /** Set once the model pack hook is in place; until then nothing is noted. */
    static volatile boolean enabled;

    private PoseStash() {}

    /** Notes the pose this mod just gave the model for this entity. */
    public static void capture(PlayerModel<?> m, Object entity) {
        if (!enabled) return;
        ModelPart[] parts = {m.head, m.hat, m.body, m.jacket, m.rightArm, m.leftArm, m.rightSleeve, m.leftSleeve,
                m.rightLeg, m.leftLeg, m.rightPants, m.leftPants};
        float[] v = new float[parts.length * 6];
        for (int i = 0; i < parts.length; i++) {
            ModelPart p = parts[i];
            int o = i * 6;
            v[o] = p.xRot;
            v[o + 1] = p.yRot;
            v[o + 2] = p.zRot;
            v[o + 3] = p.x;
            v[o + 4] = p.y;
            v[o + 5] = p.z;
        }
        SNAPS.put(entity, new Snap(parts, v));
    }

    /** The entity is in a pose of the model pack's own: let it be. */
    public static void clear(Object entity) {
        if (enabled) SNAPS.remove(entity);
    }

    /** After the model pack animated this entity: put this mod's pose back over it. */
    static void reapply(Object entity) {
        Snap s = SNAPS.remove(entity);
        if (s == null) return;
        for (int i = 0; i < s.parts.length; i++) {
            ModelPart p = s.parts[i];
            int o = i * 6;
            p.xRot = s.v[o];
            p.yRot = s.v[o + 1];
            p.zRot = s.v[o + 2];
            p.x = s.v[o + 3];
            p.y = s.v[o + 4];
            p.z = s.v[o + 5];
        }
    }
}

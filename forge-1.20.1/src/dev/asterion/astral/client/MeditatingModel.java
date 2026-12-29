package dev.asterion.astral.client;

import dev.asterion.astral.AstralBodyEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * The vacated body, and anyone meditating: one sitting pose for both (see sitAngles), seated low on the air with the
 * right knee drawn up, the left leg resting out lower, hands reaching to the knees, breathing slowly.
 */
public class MeditatingModel extends PlayerModel<AstralBodyEntity> {
    public MeditatingModel(ModelPart root, boolean slim) {
        super(root, slim);
    }

    @Override
    public void setupAnim(AstralBodyEntity entity, float limbSwing, float limbSwingAmount, float age, float netHeadYaw, float headPitch) {
        riding = false;
        crouching = false;
        young = false;
        super.setupAnim(entity, 0.0F, 0.0F, age, 0.0F, 0.0F);
        sitPose(this, age); // the renderer lifts the body itself
        PoseStash.capture(this, entity); // kept over a model pack's animation too
    }

    /*
     * THE SITTING POSE: shared by the vacated body and by anyone meditating, so both always look the same.
     * Each line is pose(part, xRot, yRot, zRot, weight), angles in radians (0.1 is about 6 degrees):
     *   xRot  swings the limb forward or back about the shoulder or hip: negative raises it forward
     *         (-1.57 points an arm or leg straight ahead, -3.14 straight up), positive swings it back.
     *   yRot  twists the limb about its own length (turns a forward-pointing leg in toward or out from the middle).
     *   zRot  tilts the limb out to the side: + moves a right limb away from the body, - a left one.
     * "breath" is a slow -1..1 wave for the gentle rise and fall. Leave weight as w.
     * Edit only the 1.21.1 copy; tools/port120.py writes the 1.20.1 one from it.
     */
    private static void sitAngles(PlayerModel<?> m, float age, float w) {
        float breath = Mth.sin(age * 0.06F);
        pose(m.head, -0.1F + breath * 0.02F, 0.0F, 0.0F, w);      // face tipped up a little
        pose(m.body, 0.0F, 0.0F, 0.0F, w);                        // sitting up straight
        pose(m.rightLeg, -1.62F, 0.2F, 0.05F, w);                 // right knee drawn up high
        pose(m.leftLeg, -1.38F, -0.3F, -0.06F, w);                // left leg resting out lower
        pose(m.rightArm, -1.0F + breath * 0.02F, -0.12F, 0.08F, w); // hands reaching forward to rest by the knees
        pose(m.leftArm, -0.86F + breath * 0.02F, 0.16F, -0.08F, w);
    }

    /** The vacated body while its spirit is out: the sitting pose, fully. */
    static void sitPose(PlayerModel<?> m, float age) {
        sitAngles(m, age, 1.0F);
        copyLayers(m);
    }

    /**
     * Height of the seated figure's hips above the ground, in blocks (standing, it is 0.75): sitting low on the air,
     * the legs just clear of the ground, with a slow bob. The vacated body and a meditating player both float here.
     */
    static float hover(float age) {
        return 0.32F + 0.04F * Mth.sin(age * 0.06F);
    }

    /**
     * Blends any player model toward the sitting pose by {@code w} (0 = untouched, 1 = fully seated).
     * With {@code lift}, the figure also sinks to the seated hover height, as the vacated body does.
     */
    static void applyPose(PlayerModel<?> m, float age, float w, boolean lift) {
        sitAngles(m, age, w);
        if (lift) {
            // model space points down: sink by the gap between standing hip height (0.75) and the hover height
            float dy = w * (0.75F - hover(age)) * 16.0F;
            m.head.y += dy;
            m.body.y += dy;
            m.rightArm.y += dy;
            m.leftArm.y += dy;
            m.rightLeg.y += dy;
            m.leftLeg.y += dy;
        }
        copyLayers(m);
    }

    private static void copyLayers(PlayerModel<?> m) {
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftPants.copyFrom(m.leftLeg);
        m.rightPants.copyFrom(m.rightLeg);
    }

    private static void pose(ModelPart p, float x, float y, float z, float w) {
        p.xRot = Mth.lerp(w, p.xRot, x);
        p.yRot = Mth.lerp(w, p.yRot, y);
        p.zRot = Mth.lerp(w, p.zRot, z);
    }
}

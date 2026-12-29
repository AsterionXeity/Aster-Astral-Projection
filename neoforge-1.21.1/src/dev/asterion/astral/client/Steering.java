package dev.asterion.astral.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Which way you ask to go, for the ways of moving that are ours (flight, the way down after it, the pocket realm):
 * the walking keys, or else whatever filled in the player's movement without them. A controller's stick does that:
 * it never presses a key, and says how far it is pushed.
 */
final class Steering {
    private static final float DEAD = 0.08F;
    private static LocalPlayer who;
    private static int at;
    private static float stickForward, stickStrafe;
    private static boolean padJump, padSneak;

    /** Right after the game has read the movement, before anything of ours takes it away. */
    static void read(LocalPlayer pl, Input in, Options o) {
        who = pl;
        at = pl.tickCount;
        // the keys are asked directly when they are needed; only what they did not cause is kept
        boolean keys = o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown();
        // the game slows a crouching walk; in the air that is no concern of ours
        float slow = pl.isMovingSlowly() ? 0.3F : 1.0F;
        stickForward = keys ? 0.0F : clean(in.forwardImpulse / slow);
        stickStrafe = keys ? 0.0F : clean(in.leftImpulse / slow);
        padJump = in.jumping && !o.keyJump.isDown();
        // on the wheel sneaking picks a power's other use; it does not sink you
        padSneak = in.shiftKeyDown && !o.keyShift.isDown() && Minecraft.getInstance().screen == null;
    }

    private static float clean(float v) {
        return Math.abs(v) < DEAD ? 0.0F : Mth.clamp(v, -1.0F, 1.0F);
    }

    /** Whether what was read is from just now, and from this body. */
    private static boolean fresh(LocalPlayer pl) {
        int age = pl.tickCount - at;
        return pl == who && age >= 0 && age <= 2;
    }

    static float forward(LocalPlayer pl, Options o) {
        float keys = (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0);
        return keys != 0.0F || !fresh(pl) ? keys : stickForward;
    }

    /** To the left is positive. */
    static float strafe(LocalPlayer pl, Options o) {
        float keys = (o.keyLeft.isDown() ? 1 : 0) - (o.keyRight.isDown() ? 1 : 0);
        return keys != 0.0F || !fresh(pl) ? keys : stickStrafe;
    }

    static boolean jump(LocalPlayer pl, Options o) {
        return o.keyJump.isDown() || fresh(pl) && padJump;
    }

    static boolean sneak(LocalPlayer pl, Options o) {
        return o.keyShift.isDown() || fresh(pl) && padSneak;
    }

    static float rise(LocalPlayer pl, Options o) {
        return (jump(pl, o) ? 1 : 0) - (sneak(pl, o) ? 1 : 0);
    }

    /** A boost goes where you look: a stick pushed mostly aside does not ask for one. */
    static boolean ahead(float forward, float strafe) {
        return forward > 0.3F && forward >= Math.abs(strafe) * 0.5F;
    }
}

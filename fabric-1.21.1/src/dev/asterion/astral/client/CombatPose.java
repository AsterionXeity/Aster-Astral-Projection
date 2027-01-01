package dev.asterion.astral.client;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.WeakHashMap;
import net.bettercombat.api.MinecraftClient_BetterCombat;
import net.bettercombat.client.animation.AttackAnimationSubStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/** The part of {@link CombatCompat} that talks to Better Combat and Player Animator directly. */
final class CombatPose {
    private record Swing(AttackAnimationSubStack stack, AnimationApplier applier) {}

    private static final Map<Player, Swing> SWINGS = new WeakHashMap<>();
    private static Field attackField;

    private CombatPose() {}

    /** Another world, other players: let go of the old ones. */
    static void clear() {
        SWINGS.clear();
    }

    static boolean firstPersonPass() {
        return FirstPersonMode.isFirstPersonPass();
    }

    static void cancelSwing(Minecraft mc) {
        if (mc instanceof MinecraftClient_BetterCombat bc) bc.cancelUpswing();
    }

    private static Swing swing(Player p) throws ReflectiveOperationException {
        if (!(p instanceof AbstractClientPlayer)) return null;
        Swing s = SWINGS.get(p);
        if (s != null) return s;
        if (attackField == null) {
            // Better Combat adds it to every player; found by its type, whatever its name became
            for (Field f : AbstractClientPlayer.class.getDeclaredFields()) {
                if (f.getType() == AttackAnimationSubStack.class) attackField = f;
            }
            if (attackField == null) throw new NoSuchFieldException("attack animation");
            attackField.setAccessible(true);
        }
        if (!(attackField.get(p) instanceof AttackAnimationSubStack stack)) return null;
        s = new Swing(stack, new AnimationApplier(stack.base));
        SWINGS.put(p, s);
        return s;
    }

    static boolean attacking(Player p) throws ReflectiveOperationException {
        Swing s = swing(p);
        return s != null && s.stack.base.isActive();
    }

    static void apply(PlayerModel<?> m, Player p, float pt) throws ReflectiveOperationException {
        Swing s = swing(p);
        if (s == null || !s.stack.base.isActive()) return;
        s.applier.setTickDelta(Mth.clamp(pt, 0.0F, 1.0F));
        s.applier.updatePart("head", m.head);
        s.applier.updatePart("torso", m.body);
        s.applier.updatePart("rightArm", m.rightArm);
        s.applier.updatePart("leftArm", m.leftArm);
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
    }
}

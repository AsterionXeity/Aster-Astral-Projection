package dev.asterion.astral.client;

import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;

/**
 * Better Combat, when it is installed. With a weapon in hand it takes the attack button before the game (and so this
 * mod) hears of it, and it animates swings through Player Animator, which this mod's flight poses would cover. Here:
 * it stands back while the button belongs to a power (throwing with telekinesis, the pocket realm, a spirit that can
 * touch nothing), its swings show over the flight poses, and a first-person swing is not tipped over by the flight lean.
 *
 * Everything that names its classes sits in CombatPose, loaded only when both mods are there.
 */
public final class CombatCompat {
    private static final Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static boolean animator = present("dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode");
    private static boolean combat = animator && present("net.bettercombat.client.animation.AttackAnimationSubStack");

    /** Better Combat's own on/off switch: on once a server with it answers. */
    private static Field enabled;
    /** Its switch is off because this mod turned it off. */
    private static boolean muted;

    private CombatCompat() {}

    private static boolean present(String name) {
        try {
            Class.forName(name, false, CombatCompat.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ the attack button

    /** Before the keys are read: whose is the attack button this tick? */
    static void tick(Minecraft mc, LocalPlayer pl) {
        if (!combat) return;
        try {
            boolean ours = ClientPocket.inside() || ClientAstral.isLocalIntangible() || ClientTelekinesis.takesAttack() || Pad.triggersTaken();
            // after the last throw the button may still be down: wait for it to come up, or holding it would start a swing
            if (!ours && muted && mc.options.keyAttack.isDown() && mc.screen == null) return;
            Field f = enabledSwitch();
            if (ours && !muted && f.getBoolean(null)) {
                CombatPose.cancelSwing(mc);
                f.setBoolean(null, false);
                muted = true;
            } else if (!ours && muted) {
                f.setBoolean(null, true);
                muted = false;
            }
        } catch (Throwable t) {
            giveUp(t);
        }
    }

    /** Leaving a world: Better Combat clears its switch itself and sets it again for the next server. */
    static void reset() {
        muted = false;
        if (combat) CombatPose.clear();
    }

    private static Field enabledSwitch() throws ReflectiveOperationException {
        if (enabled == null) {
            Class<?> c;
            try {
                c = Class.forName("net.bettercombat.client.BetterCombatClientMod"); // 2.x
            } catch (ClassNotFoundException e) {
                c = Class.forName("net.bettercombat.client.BetterCombatClient"); // 1.x
            }
            enabled = c.getField("ENABLED");
        }
        return enabled;
    }

    // ------------------------------------------------------------------ swings and poses

    /** In the middle of a weapon swing. */
    static boolean attacking(Player p) {
        if (!combat) return false;
        try {
            return CombatPose.attacking(p);
        } catch (Throwable t) {
            giveUp(t);
            return false;
        }
    }

    /** After a flight pose: a swing under way goes over it, arms, chest and head, while the legs keep flying. */
    public static void swingOver(PlayerModel<?> model, Player p, float age) {
        if (!combat) return;
        try {
            CombatPose.apply(model, p, age - p.tickCount);
        } catch (Throwable t) {
            giveUp(t);
        }
    }

    /** Player Animator is drawing your own arms for the first-person view: they belong to its animation alone. */
    public static boolean firstPersonPass() {
        if (!animator) return false;
        try {
            return CombatPose.firstPersonPass();
        } catch (Throwable t) {
            animator = false;
            return false;
        }
    }

    private static void giveUp(Throwable t) {
        combat = false;
        LOGGER.warn("Better Combat could not be reached; its swings may clash with astral powers", t);
    }
}

package dev.asterion.astral.client;

import dev.asterion.astral.AstralBodyEntity;
import java.lang.reflect.Method;
import java.util.function.Function;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;

/**
 * Entity Model Features with a player model pack (Fresh Animations' FA+Player) re-animates every player-shaped model
 * after this mod has posed it, so meditating players, the vacated body and flying spirits would simply stand. EMF is
 * asked to call EmfPoseHook after each animation, which lays this mod's pose back over the pack's (the pack still
 * animates everything else). An EMF without that hook falls back to drawing those entities with the plain model.
 *
 * Looked up by name first, so EMF stays optional: without it nothing happens.
 */
final class EmfCompat {
    private static final Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private EmfCompat() {}

    static void register() {
        try {
            Class.forName("traben.entity_model_features.EMFAnimationApi");
        } catch (Throwable t) {
            return; // EMF is not installed
        }
        try {
            if (EmfPoseHook.install()) {
                PoseStash.enabled = true;
                LOGGER.info("Entity Model Features found: astral poses are laid over model pack animations");
                return;
            }
        } catch (Throwable t) {
            LOGGER.warn("Could not hook Entity Model Features animations, falling back to the plain model for astral poses", t);
        }
        try {
            Function<Object, Boolean> condition = EmfCompat::ownPose;
            Method m = Class.forName("traben.entity_model_features.EMFAnimationApi").getMethod("registerVanillaModelCondition", Function.class);
            m.invoke(null, condition);
        } catch (Throwable t) {
            LOGGER.warn("Could not hook Entity Model Features; its player animations may cover astral poses", t);
        }
    }

    private static Boolean ownPose(Object entity) {
        try {
            if (entity instanceof AstralBodyEntity) return Boolean.TRUE;
            if (AstralDoubleRenderer.isHovering(entity) || AstralDoubleRenderer.isSeated(entity)) return Boolean.TRUE;
            if (AstralDoubleRenderer.isDouble(entity)) return Boolean.FALSE;
            if (entity instanceof Player p && p.level().isClientSide()) {
                return MeditationAnimator.active(p) || ClientAstral.flightPosed(p) || ClientCast.posing(p);
            }
        } catch (Throwable ignored) {
            // never let a check break another mod's render
        }
        return Boolean.FALSE;
    }
}

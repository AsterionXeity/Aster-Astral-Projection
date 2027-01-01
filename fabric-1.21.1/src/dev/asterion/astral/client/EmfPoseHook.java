package dev.asterion.astral.client;

import traben.entity_model_features.EMFAnimationApi;
import traben.entity_model_features.models.animation.state.EMFEntityRenderState;

/**
 * Runs after Entity Model Features has animated a model (a model pack such as FA+Player) and lays this mod's pose
 * back over it, so meditation, flight, spirits, the vacated body and teleport casts win over the pack's animation.
 * Only loaded when EMF is installed (see EmfCompat).
 */
final class EmfPoseHook extends EMFAnimationApi.EMFAnimationHook {
    static boolean install() throws Exception {
        return EMFAnimationApi.registerAnimationHook(new EmfPoseHook());
    }

    @Override
    public void onAnimationEnd(EMFAnimationApi.EMFAnimationHook.AnimationContext ctx, boolean cancelled) {
        try {
            EMFEntityRenderState state = ctx.activeState();
            if (state == null || state.isFirstPersonHand()) return; // first-person arms keep the pack's look
            Object entity = state.emfEntity();
            if (entity != null) PoseStash.reapply(entity);
        } catch (Throwable ignored) {
            // never let this break another mod's render
        }
    }
}

package dev.asterion.astral.fabric.neoforge.event.entity.living;

import net.minecraft.world.entity.LivingEntity;

public final class LivingChangeTargetEvent extends LivingEvent {
    private LivingEntity target;

    public LivingChangeTargetEvent(LivingEntity entity, LivingEntity target) {
        super(entity);
        this.target = target;
    }

    public LivingEntity getNewAboutToBeSetTarget() {
        return target;
    }

    public void setNewAboutToBeSetTarget(LivingEntity to) {
        target = to;
    }
}

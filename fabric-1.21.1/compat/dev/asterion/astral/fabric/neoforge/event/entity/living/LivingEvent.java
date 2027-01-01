package dev.asterion.astral.fabric.neoforge.event.entity.living;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.world.entity.LivingEntity;

public abstract class LivingEvent extends Event {
    private final LivingEntity entity;

    protected LivingEvent(LivingEntity entity) {
        this.entity = entity;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public static final class LivingVisibilityEvent extends LivingEvent {
        private double share;

        public LivingVisibilityEvent(LivingEntity entity, double share) {
            super(entity);
            this.share = share;
        }

        public void modifyVisibility(double by) {
            share *= by;
        }

        public double share() {
            return share;
        }
    }
}

package dev.asterion.astral.fabric.neoforge.event.entity.living;

import net.minecraft.world.entity.LivingEntity;

public final class LivingDeathEvent extends LivingEvent {
    public LivingDeathEvent(LivingEntity entity) {
        super(entity);
    }
}

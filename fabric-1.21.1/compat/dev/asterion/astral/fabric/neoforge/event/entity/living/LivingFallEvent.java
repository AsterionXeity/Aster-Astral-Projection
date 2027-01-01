package dev.asterion.astral.fabric.neoforge.event.entity.living;

import net.minecraft.world.entity.LivingEntity;

public final class LivingFallEvent extends LivingEvent {
    public LivingFallEvent(LivingEntity entity) {
        super(entity);
    }
}

package dev.asterion.astral.fabric;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/** What the mod keeps on an entity, saved with it (mixin.EntityMixin). */
public interface Kept {
    CompoundTag asterian_astral$kept();

    static CompoundTag of(Entity e) {
        return ((Kept) e).asterian_astral$kept();
    }
}

package dev.asterion.astral.fabric.mixin;

import dev.asterion.astral.fabric.Kept;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import dev.asterion.astral.fabric.neoforge.event.entity.EntityMountEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin implements Kept {
    @Unique
    private CompoundTag asterian_astral$tag;

    @Override
    public CompoundTag asterian_astral$kept() {
        if (asterian_astral$tag == null) asterian_astral$tag = new CompoundTag();
        return asterian_astral$tag;
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void asterian_astral$save(CompoundTag to, CallbackInfoReturnable<CompoundTag> cir) {
        if (asterian_astral$tag != null && !asterian_astral$tag.isEmpty()) to.put("asterian_astral:kept", asterian_astral$tag.copy());
    }

    @Inject(method = "load", at = @At("RETURN"))
    private void asterian_astral$load(CompoundTag from, CallbackInfo ci) {
        if (from.contains("asterian_astral:kept", Tag.TAG_COMPOUND)) asterian_astral$tag = from.getCompound("asterian_astral:kept").copy();
    }

    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$mount(Entity on, boolean force, CallbackInfoReturnable<Boolean> cir) {
        if (NeoForge.EVENT_BUS.post(new EntityMountEvent((Entity) (Object) this)).isCanceled()) cir.setReturnValue(false);
    }
}

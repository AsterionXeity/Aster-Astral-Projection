package dev.asterion.astral.mixin;

import dev.asterion.astral.RiftLand;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Who sees a chunk through a rift is told of changes in it too. */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Shadow(remap = false)
    @Final
    ServerLevel f_140133_; // level

    @Inject(method = "m_183262_", at = @At("RETURN"), cancellable = true, remap = false)
    private void asterian_astral$throughRifts(ChunkPos pos, boolean boundary, CallbackInfoReturnable<List<ServerPlayer>> cir) {
        List<ServerPlayer> told = cir.getReturnValue(), all = RiftLand.with(f_140133_, pos, told);
        if (all != told) cir.setReturnValue(all);
    }
}

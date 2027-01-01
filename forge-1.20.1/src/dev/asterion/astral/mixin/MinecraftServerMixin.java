package dev.asterion.astral.mixin;

import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Lets a world close after much land was sent for. On its way out the game unloads chunks with no limit on the time; one
 * that is not ready to be saved is put back in the same queue, so it goes round for ever and never does the work that
 * would make it ready. Given a limit it comes back to that work in between, and the world is saved as it should be.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @ModifyArg(method = "m_7041_", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerChunkCache;m_201698_(Ljava/util/function/BooleanSupplier;Z)V", remap = false), index = 0, require = 0, remap = false)
    private BooleanSupplier asterian_astral$aWhileAtATime(BooleanSupplier on) {
        long until = System.nanoTime() + 50_000_000L;
        return () -> System.nanoTime() < until && on.getAsBoolean();
    }
}

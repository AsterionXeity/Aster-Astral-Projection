package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.FarLand;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Land seen through a rift from afar is kept beside the game's own square of chunks. (SRG names: no refmap.) */
@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheMixin {
    @Shadow(remap = false)
    @Final
    ClientLevel f_104411_; // level

    @Inject(method = "m_194116_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$farChunk(int x, int z, FriendlyByteBuf data, CompoundTag heights,
                                          Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> out, CallbackInfoReturnable<LevelChunk> cir) {
        LevelChunk taken = FarLand.receive(f_104411_, (ClientChunkCache) (Object) this, x, z, data, heights, out);
        if (taken != null) cir.setReturnValue(taken);
    }

    @Inject(method = "m_104455_", at = @At("HEAD"), remap = false)
    private void asterian_astral$dropFar(int x, int z, CallbackInfo ci) {
        FarLand.forget(f_104411_, x, z);
    }

    @Inject(method = "m_7587_(IILnet/minecraft/world/level/chunk/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/LevelChunk;", at = @At("RETURN"), cancellable = true, remap = false)
    private void asterian_astral$findFar(int x, int z, ChunkStatus status, boolean load, CallbackInfoReturnable<LevelChunk> cir) {
        LevelChunk own = cir.getReturnValue();
        if (own != null && !(own instanceof EmptyLevelChunk)) return;
        LevelChunk far = FarLand.at(f_104411_, x, z);
        if (far != null) cir.setReturnValue(far);
    }
}

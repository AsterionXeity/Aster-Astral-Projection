package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.FarLand;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Land seen through a rift from afar is kept beside the game's own square of chunks. */
@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheMixin {
    @Shadow
    @Final
    ClientLevel level;

    @Inject(method = "replaceWithPacketData", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$farChunk(int x, int z, FriendlyByteBuf data, CompoundTag heights,
                                          Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> out, CallbackInfoReturnable<LevelChunk> cir) {
        LevelChunk taken = FarLand.receive(level, (ClientChunkCache) (Object) this, x, z, data, heights, out);
        if (taken != null) cir.setReturnValue(taken);
    }

    @Inject(method = "drop", at = @At("HEAD"))
    private void asterian_astral$dropFar(ChunkPos pos, CallbackInfo ci) {
        FarLand.forget(level, pos.x, pos.z);
    }

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/LevelChunk;", at = @At("RETURN"), cancellable = true)
    private void asterian_astral$findFar(int x, int z, ChunkStatus status, boolean load, CallbackInfoReturnable<LevelChunk> cir) {
        LevelChunk own = cir.getReturnValue();
        if (own != null && !(own instanceof EmptyLevelChunk)) return;
        LevelChunk far = FarLand.at(level, x, z);
        if (far != null) cir.setReturnValue(far);
    }
}

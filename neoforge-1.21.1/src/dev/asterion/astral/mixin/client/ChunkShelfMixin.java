package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.FarLand;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The game's own square of chunks, for {@link FarLand}: how far it reaches, and putting a chunk into it. */
@Mixin(targets = "net.minecraft.client.multiplayer.ClientChunkCache$Storage")
public abstract class ChunkShelfMixin implements FarLand.Shelf {
    @Shadow
    abstract boolean inRange(int x, int z);

    @Shadow
    abstract int getIndex(int x, int z);

    @Shadow
    protected abstract LevelChunk getChunk(int index);

    @Shadow
    protected abstract void replace(int index, LevelChunk chunk);

    @Override
    public boolean asterian_astral$reaches(int x, int z) {
        return inRange(x, z);
    }

    @Override
    public void asterian_astral$put(int x, int z, LevelChunk chunk) {
        LevelChunk has = getChunk(getIndex(x, z));
        if (has == null || has.getPos().x != x || has.getPos().z != z) replace(getIndex(x, z), chunk);
    }
}

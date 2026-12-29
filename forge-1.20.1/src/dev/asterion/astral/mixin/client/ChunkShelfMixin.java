package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.FarLand;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The game's own square of chunks, for {@link FarLand}: how far it reaches, and putting a chunk into it. (SRG: inRange, getIndex, getChunk, replace.) */
@Mixin(targets = "net.minecraft.client.multiplayer.ClientChunkCache$Storage")
public abstract class ChunkShelfMixin implements FarLand.Shelf {
    @Shadow(remap = false)
    abstract boolean m_104500_(int x, int z);

    @Shadow(remap = false)
    abstract int m_104481_(int x, int z);

    @Shadow(remap = false)
    protected abstract LevelChunk m_104479_(int index);

    @Shadow(remap = false)
    protected abstract void m_104484_(int index, LevelChunk chunk);

    @Override
    public boolean asterian_astral$reaches(int x, int z) {
        return m_104500_(x, z);
    }

    @Override
    public void asterian_astral$put(int x, int z, LevelChunk chunk) {
        LevelChunk has = m_104479_(m_104481_(x, z));
        if (has == null || has.getPos().x != x || has.getPos().z != z) m_104484_(m_104481_(x, z), chunk);
    }
}

package dev.asterion.astral;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A block a black hole tore loose, tumbling in toward it. It only ever moves as the hole pulls it; left without one
 * for a couple of seconds it crumbles away. Not saved.
 */
public class HoleDebrisEntity extends Entity {
    private static final EntityDataAccessor<BlockState> BLOCK = SynchedEntityData.defineId(HoleDebrisEntity.class, EntityDataSerializers.BLOCK_STATE);

    private int idle;
    /** Client: its tumble. */
    public float spin, spinO;

    public HoleDebrisEntity(EntityType<? extends HoleDebrisEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static HoleDebrisEntity of(Level level, BlockState state, Vec3 at) {
        HoleDebrisEntity e = new HoleDebrisEntity(AstralEntities.HOLE_DEBRIS.get(), level);
        e.entityData.set(BLOCK, state);
        e.setPos(at.x, at.y - 0.45, at.z);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BLOCK, Blocks.STONE.defaultBlockState());
    }

    public BlockState getBlockState() {
        return entityData.get(BLOCK);
    }

    /** A hole has hold of it this tick. */
    void held() {
        idle = 0;
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 v = getDeltaMovement();
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        setDeltaMovement(v.scale(0.98));
        if (level().isClientSide) {
            spinO = spin;
            spin += 4.0F + (float) v.length() * 40.0F;
        } else if (++idle > 40) {
            level().levelEvent(2001, blockPosition(), Block.getId(getBlockState()));
            discard();
        }
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

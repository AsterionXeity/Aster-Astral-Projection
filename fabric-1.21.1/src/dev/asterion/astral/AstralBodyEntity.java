package dev.asterion.astral;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The body left behind while its owner projects. It hovers in meditation (drawn by the client renderer),
 * never saves to disk, and passes any harm on to its owner.
 */
public class AstralBodyEntity extends LivingEntity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(AstralBodyEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    /** Another spirit has slipped into this body and walks about in it: it is not drawn or touched, only carried along. */
    private static final EntityDataAccessor<Boolean> WORN = SynchedEntityData.defineId(AstralBodyEntity.class, EntityDataSerializers.BOOLEAN);

    private final NonNullList<ItemStack> armor = NonNullList.withSize(4, ItemStack.EMPTY);
    private final NonNullList<ItemStack> hands = NonNullList.withSize(2, ItemStack.EMPTY);

    public AstralBodyEntity(EntityType<? extends AstralBodyEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(WORN, false);
    }

    public void copyFrom(Player player) {
        entityData.set(OWNER, Optional.of(player.getUUID()));
        moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);
        yBodyRot = yBodyRotO = yHeadRot = yHeadRotO = player.getYRot();
        dress(player);
        setCustomName(Component.translatable("entity.asterian_astral.astral_body.named", player.getDisplayName()));
        setCustomNameVisible(false);
    }

    /** Puts the player's armour on it (to look at only). */
    void dress(Player player) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) armor.set(slot.getIndex(), player.getItemBySlot(slot).copy());
        }
    }

    public boolean isWorn() {
        return entityData.get(WORN);
    }

    void setWorn(boolean worn) {
        entityData.set(WORN, worn);
    }

    @Override
    public boolean isPickable() {
        return !isWorn() && super.isPickable();
    }

    public Optional<UUID> getOwnerId() {
        return entityData.get(OWNER);
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            if (!isWorn()) ambientParticles();
        } else if (tickCount % 10 == 0) {
            check();
        }
    }

    /** Now and then on the server: is it still wanted? */
    protected void check() {
        AstralManager.validateBody(this);
    }

    protected void ambientParticles() {
        // the mod's own glitter, drawn by the client: violet specks drawn into the chest, embers at the feet
        Fx.local(Fx.BODY_AMBIENT, getX(), getY(), getZ(), tickCount);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || isWorn() || isInvulnerableTo(source)) return false;
        AstralManager.onBodyHurt(this, source, amount);
        return true;
    }

    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return armor;
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return switch (slot.getType()) {
            case HAND -> hands.get(slot.getIndex());
            case HUMANOID_ARMOR -> armor.get(slot.getIndex());
            default -> ItemStack.EMPTY;
        };
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        switch (slot.getType()) {
            case HAND -> hands.set(slot.getIndex(), stack);
            case HUMANOID_ARMOR -> armor.set(slot.getIndex(), stack);
            default -> { }
        }
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) { }
    @Override public void push(double x, double y, double z) { }
    @Override public void knockback(double strength, double x, double z) { }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean canBeAffected(MobEffectInstance effect) { return false; }
    @Override public boolean isAffectedByPotions() { return false; }
    @Override public boolean shouldShowName() { return false; }
}

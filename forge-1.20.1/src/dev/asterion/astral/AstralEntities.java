package dev.asterion.astral;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class AstralEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, AstralProjection.MODID);

    public static final RegistryObject<EntityType<AstralBodyEntity>> BODY = ENTITIES.register("astral_body",
            () -> EntityType.Builder.<AstralBodyEntity>of(AstralBodyEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .updateInterval(10)
                    .noSave()
                    .noSummon()
                    .build("astral_body"));

    public static final RegistryObject<EntityType<TelekineticBlockEntity>> TK_BLOCK = ENTITIES.register("telekinetic_block",
            () -> EntityType.Builder.<TelekineticBlockEntity>of(TelekineticBlockEntity::new, MobCategory.MISC)
                    .sized(0.98F, 0.98F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .fireImmune()
                    .noSummon()
                    .build("telekinetic_block"));

    public static final RegistryObject<EntityType<BlackHoleEntity>> BLACK_HOLE = ENTITIES.register("black_hole",
            () -> EntityType.Builder.<BlackHoleEntity>of(BlackHoleEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(32)
                    .updateInterval(1)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build("black_hole"));

    public static final RegistryObject<EntityType<StarfallEntity>> STARFALL = ENTITIES.register("starfall",
            () -> EntityType.Builder.<StarfallEntity>of(StarfallEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(16)
                    .updateInterval(4)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build("starfall"));

    public static final RegistryObject<EntityType<MarvelEntity>> MARVEL = ENTITIES.register("marvel",
            () -> EntityType.Builder.<MarvelEntity>of(MarvelEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build("marvel"));

    public static final RegistryObject<EntityType<HoleDebrisEntity>> HOLE_DEBRIS = ENTITIES.register("hole_debris",
            () -> EntityType.Builder.<HoleDebrisEntity>of(HoleDebrisEntity::new, MobCategory.MISC)
                    .sized(0.9F, 0.9F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build("hole_debris"));

    public static final RegistryObject<EntityType<GravityFieldEntity>> GRAVITY_FIELD = ENTITIES.register("gravity_field",
            () -> EntityType.Builder.<GravityFieldEntity>of(GravityFieldEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(12)
                    .updateInterval(2)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build("gravity_field"));

    public static final RegistryObject<EntityType<RiftEntity>> RIFT = ENTITIES.register("rift",
            () -> EntityType.Builder.<RiftEntity>of(RiftEntity::new, MobCategory.MISC)
                    .sized(2.2F, 3.0F)
                    .clientTrackingRange(12)
                    .updateInterval(2)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build("rift"));

    public static final RegistryObject<EntityType<AstralDoubleEntity>> DOUBLE = ENTITIES.register("astral_double",
            () -> EntityType.Builder.<AstralDoubleEntity>of(AstralDoubleEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .noSave()
                    .noSummon()
                    .build("astral_double"));

    static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(DOUBLE.get(), LivingEntity.createLivingAttributes().build());
        event.put(BODY.get(), LivingEntity.createLivingAttributes().build());
    }

    private AstralEntities() {}
}

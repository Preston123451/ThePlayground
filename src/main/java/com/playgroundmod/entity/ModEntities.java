package com.playgroundmod.entity;

import com.playgroundmod.Playground;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModEntities {
    public static final EntityType<ContestantEntity> CONTESTANT = register("contestant",
            EntityType.Builder.create(ContestantEntity::new, SpawnGroup.MISC).dimensions(0.6f, 1.8f).eyeHeight(1.62f).maxTrackingRange(16));
    public static final EntityType<GuardEntity> GUARD = register("guard",
            EntityType.Builder.create(GuardEntity::new, SpawnGroup.MISC).dimensions(0.6f, 1.9f).eyeHeight(1.7f).maxTrackingRange(16));
    public static final EntityType<StaffEntity> STAFF = register("staff",
            EntityType.Builder.create(StaffEntity::new, SpawnGroup.MISC).dimensions(0.6f, 1.9f).eyeHeight(1.7f).maxTrackingRange(16));
    public static final EntityType<DollEntity> DOLL = register("doll",
            EntityType.Builder.create(DollEntity::new, SpawnGroup.MISC).dimensions(3.0f, 10.0f).eyeHeight(8.6f).maxTrackingRange(20));

    public static final EntityType<CarEntity> CAR = register("car",
            EntityType.Builder.create(CarEntity::new, SpawnGroup.MISC).dimensions(2.2f, 1.6f).eyeHeight(1.0f).maxTrackingRange(16));

    private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        return Registry.register(Registries.ENTITY_TYPE, Playground.id(name), builder.build(name));
    }

    public static void init() {
        FabricDefaultAttributeRegistry.register(CONTESTANT, ContestantEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(GUARD, GuardEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(STAFF, StaffEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(DOLL, DollEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(CAR, CarEntity.createAttributes());
    }
}

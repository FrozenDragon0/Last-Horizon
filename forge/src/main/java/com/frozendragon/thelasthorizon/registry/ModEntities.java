package com.frozendragon.thelasthorizon.registry;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.entity.MeteorEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Constants.MOD_ID);
    public static final RegistryObject<EntityType<MeteorEntity>> METEOR = TYPES.register("meteor",
            () -> EntityType.Builder.<MeteorEntity>of(MeteorEntity::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F).clientTrackingRange(12).updateInterval(1)
                    .fireImmune().build(Constants.MOD_ID + ":meteor"));

    private ModEntities() {}
}

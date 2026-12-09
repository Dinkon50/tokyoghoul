package com.animerpg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, AnimeRpg.ID);

    public static final RegistryObject<EntityType<Teacher>> TEACHER = ENTITIES.register("teacher",
            () -> EntityType.Builder.<Teacher>of(Teacher::new, MobCategory.MISC).sized(0.6F, 1.8F).clientTrackingRange(10).build("teacher"));

    @Mod.EventBusSubscriber(modid = AnimeRpg.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Events {
        @SubscribeEvent
        public static void attributes(EntityAttributeCreationEvent event) {
            event.put(TEACHER.get(), Mob.createMobAttributes().build());
        }
    }
}

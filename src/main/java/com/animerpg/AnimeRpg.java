package com.animerpg;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(AnimeRpg.ID)
public class AnimeRpg {
    public static final String ID = "animerpg";

    public AnimeRpg() {
        Net.register();
        ModEntities.ENTITIES.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}

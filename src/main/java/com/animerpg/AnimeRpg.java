package com.animerpg;

import net.minecraftforge.fml.common.Mod;

@Mod(AnimeRpg.ID)
public class AnimeRpg {
    public static final String ID = "animerpg";

    public AnimeRpg() {
        Net.register();
    }
}

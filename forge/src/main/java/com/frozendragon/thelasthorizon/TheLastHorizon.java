package com.frozendragon.thelasthorizon;

import com.frozendragon.thelasthorizon.config.ApocalypseConfig;
import net.minecraftforge.fml.ModLoadingContext;
import com.frozendragon.thelasthorizon.registry.ModEntities;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

@Mod(Constants.MOD_ID)
public final class TheLastHorizon {
    public TheLastHorizon() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ApocalypseConfig.SPEC);
        ModEntities.TYPES.register(FMLJavaModLoadingContext.get().getModEventBus());
        com.frozendragon.thelasthorizon.network.ImpactNetwork.register();
        CommonClass.init();
    }
}

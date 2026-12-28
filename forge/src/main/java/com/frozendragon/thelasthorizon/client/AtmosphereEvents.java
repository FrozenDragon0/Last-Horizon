package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.AtmospherePalette;
import com.frozendragon.thelasthorizon.config.ApocalypseConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Match the distant terrain haze to the warmer Overworld sky. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class AtmosphereEvents {
    private AtmosphereEvents() {}

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !Level.OVERWORLD.equals(level.dimension())) return;
        if (event.getCamera().getFluidInCamera() != FogType.NONE) return;
        if (event.getCamera().getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) return;

        double progress = AtmospherePalette.progress(level.getDayTime(), ApocalypseConfig.extinctionDay());
        if (progress <= 0.0 && !ImpactClientState.impacting()) return;
        var tinted = AtmospherePalette.fog(new AtmospherePalette.Color(event.getRed(), event.getGreen(), event.getBlue()), progress);
        double heat=ImpactClientState.impacting()?ImpactClientState.impactVisual((float)event.getPartialTick()).thermal()*.78:0;
        event.setRed((float)(tinted.red()*(1-heat)+1.0*heat));
        event.setGreen((float)(tinted.green()*(1-heat)+.48*heat));
        event.setBlue((float)(tinted.blue()*(1-heat)+.16*heat));
    }
}

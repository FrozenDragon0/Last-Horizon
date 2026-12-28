package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.AtmosphericDustProfile;
import com.frozendragon.thelasthorizon.config.ApocalypseConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-local ash and progressive terrain haze, never modifies world blocks. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class AtmosphericDustEvents {
    private AtmosphericDustEvents() {}

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        // Sky fog is deliberately unchanged, keeping the comet and its
        // distant streaks visible above the smoky terrestrial horizon.
        if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (!validCamera(level, event.getCamera())) return;
        double density = density(level);
        if (density <= 0) return;

        float originalNear = event.getNearPlaneDistance();
        float originalFar = event.getFarPlaneDistance();
        var fog = AtmosphericDustProfile.fog(originalNear, originalFar, density,
                ApocalypseConfig.finalFogDistance());
        if (fog.near() == originalNear && fog.far() == originalFar) return;
        event.setNearPlaneDistance(fog.near());
        event.setFarPlaneDistance(fog.far());
        // Forge 1.20.1 only applies the customized distances if cancelled.
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (minecraft.isPaused() || minecraft.player == null || level == null) return;
        Camera camera = minecraft.gameRenderer.getMainCamera();
        if (!validCamera(level, camera)) return;
        double density = density(level);
        if (density <= 0) return;

        RandomSource random = level.getRandom();
        int attempts = AtmosphericDustProfile.ashAttempts(density, ApocalypseConfig.maxAshPerTick(),
                random.nextDouble());
        Vec3 center = camera.getPosition();
        for (int i = 0; i < attempts; i++) {
            // A uniformly distributed disk around the camera, with flakes
            // falling/drifting from above. No particles inside roofs or rock.
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 12.0 * Math.sqrt(random.nextDouble());
            double x = center.x + Math.cos(angle) * radius;
            double y = center.y - 2.0 + random.nextDouble() * 12.0;
            double z = center.z + Math.sin(angle) * radius;
            BlockPos pos = BlockPos.containing(x,y,z);
            if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)
                    || !level.isEmptyBlock(pos) || !level.canSeeSky(pos)) continue;
            // Reuse vanilla ash rather than registering new textures. Most
            // flakes are gray, with occasional pale flecks in the smoke.
            level.addParticle(random.nextFloat() < .25F ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH,
                    x,y,z, .025 + random.nextDouble()*.02, -.035, .012);
        }
    }

    private static double density(ClientLevel level) {
        return AtmosphericDustProfile.density(level.getDayTime(), ApocalypseConfig.extinctionDay());
    }

    private static boolean validCamera(ClientLevel level, Camera camera) {
        if (!ApocalypseConfig.atmosphericDustEnabled() || level == null
                || !Level.OVERWORLD.equals(level.dimension()) || !camera.isInitialized()
                || camera.getFluidInCamera() != FogType.NONE) return false;
        return !(camera.getEntity() instanceof LivingEntity living)
                || (!living.hasEffect(MobEffects.BLINDNESS) && !living.hasEffect(MobEffects.DARKNESS));
    }
}

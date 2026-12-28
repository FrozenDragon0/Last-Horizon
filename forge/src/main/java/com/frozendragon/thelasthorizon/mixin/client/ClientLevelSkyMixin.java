package com.frozendragon.thelasthorizon.mixin.client;

import com.frozendragon.thelasthorizon.apocalypse.AtmospherePalette;
import com.frozendragon.thelasthorizon.config.ApocalypseConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
public abstract class ClientLevelSkyMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void thelasthorizon$tintSky(Vec3 cameraPosition, float partialTick,
                                        CallbackInfoReturnable<Vec3> cir) {
        ClientLevel level = (ClientLevel) (Object) this;
        if (!Level.OVERWORLD.equals(level.dimension())) return;
        double progress = AtmospherePalette.progress(level.getDayTime(), ApocalypseConfig.extinctionDay());
        if (progress <= 0.0) return;

        Vec3 vanilla = cir.getReturnValue();
        var tinted = AtmospherePalette.sky(new AtmospherePalette.Color(vanilla.x, vanilla.y, vanilla.z), progress);
        cir.setReturnValue(new Vec3(tinted.red(), tinted.green(), tinted.blue()));
    }
}

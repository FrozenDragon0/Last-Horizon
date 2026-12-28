package com.frozendragon.thelasthorizon.mixin.portal;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.dimension.end.DragonRespawnAnimation;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EndDragonFight.class)
public interface EndDragonFightAccessor {
    @Accessor("dragonKilled") boolean thelasthorizon$dragonKilled();
    @Accessor("needsStateScanning") boolean thelasthorizon$needsStateScanning();
    @Accessor("portalLocation") BlockPos thelasthorizon$portalLocation();
    @Accessor("respawnStage") DragonRespawnAnimation thelasthorizon$respawnStage();
}

package com.frozendragon.thelasthorizon.mixin.terrain;

import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ThreadedLevelLightEngine.class)
public interface ThreadedLightEngineAccessor {
    @Invoker("updateChunkStatus")
    void thelasthorizon$resetChunkLight(ChunkPos pos);
}

package com.frozendragon.thelasthorizon.mixin.terrain;

import com.frozendragon.thelasthorizon.apocalypse.ExtinctTerrain;
import com.frozendragon.thelasthorizon.apocalypse.ExtinctTerrainSections;
import com.mojang.datafixers.util.Either;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

/** Keep biome assignment, lighting and FULL promotion vanilla, but bypass
 * the expensive terrain and decoration stages of new post-impact chunks. */
@Mixin(ChunkStatus.class)
public abstract class ChunkStatusMixin {
    @Inject(method = "generate", at = @At("HEAD"), cancellable = true)
    private void thelasthorizon$generateExtinct(
            Executor executor, ServerLevel level, ChunkGenerator generator,
            StructureTemplateManager structures, ThreadedLevelLightEngine lightEngine,
            Function<ChunkAccess, CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> fullConverter,
            List<ChunkAccess> neighbors,
            CallbackInfoReturnable<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> cir) {
        // Called on generation workers: read only the thread-safe published
        // extinction flag, never SavedData or level chunk storage.
        if (!ExtinctTerrain.isActive(level)) return;
        ChunkStatus status = (ChunkStatus)(Object)this;
        if (status != ChunkStatus.STRUCTURE_STARTS && status != ChunkStatus.STRUCTURE_REFERENCES
                && status != ChunkStatus.NOISE && status != ChunkStatus.SURFACE
                && status != ChunkStatus.CARVERS && status != ChunkStatus.FEATURES
                && status != ChunkStatus.SPAWN) return;
        ChunkAccess center = neighbors.get(neighbors.size() / 2);
        if (!(center instanceof ProtoChunk proto) || center instanceof ImposterProtoChunk
                || center.getStatus().isOrAfter(status)) return;
        if (status == ChunkStatus.NOISE || status == ChunkStatus.FEATURES) {
            ExtinctTerrainSections.jaggedBedrock(center, level.getChunkSource().randomState());
            ExtinctTerrainSections.rebuildHeightmaps(center);
            // A partially generated chunk may have queued block entities.
            ((ChunkAccessAccessor) center).thelasthorizon$pendingBlockEntities().clear();
            for (var pos : List.copyOf(proto.getBlockEntitiesPos())) proto.removeBlockEntity(pos);
            proto.getEntities().clear();
        }
        if (status == ChunkStatus.FEATURES) proto.setLightEngine(lightEngine);
        proto.setStatus(status);
        center.setUnsaved(true);
        cir.setReturnValue(CompletableFuture.completedFuture(Either.left(center)));
    }
}

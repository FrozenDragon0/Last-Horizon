package com.frozendragon.thelasthorizon.apocalypse;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.mixin.terrain.ChunkAccessAccessor;
import com.frozendragon.thelasthorizon.mixin.terrain.ThreadedLightEngineAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks only chunks Minecraft actually loads. All world mutations are on
 * the server thread after FULL promotion, with a bounded budget each tick. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ExtinctTerrain {
    private static final int CHUNKS_PER_TICK = 12;
    // Worker threads read this flag; SavedData itself remains server-thread only.
    private static final Set<ServerLevel> ACTIVE = ConcurrentHashMap.newKeySet();
    private record Work(LevelChunk chunk, boolean newChunk) {}
    private static final class Queue {
        final Map<Long, Work> loaded = new HashMap<>();
        final LinkedHashMap<Long, Work> pending = new LinkedHashMap<>();
    }
    private static final Map<ServerLevel, Queue> QUEUES = new IdentityHashMap<>();
    private ExtinctTerrain() {}

    public static boolean isActive(ServerLevel level) { return ACTIVE.contains(level); }

    public static int pendingChunks(ServerLevel level) {
        synchronized (QUEUES) {
            Queue queue = QUEUES.get(level);
            return queue == null ? 0 : queue.pending.size();
        }
    }

    public static void activate(ServerLevel level) {
        if (!Level.OVERWORLD.equals(level.dimension()) || !ACTIVE.add(level)) return;
        synchronized (QUEUES) {
            Queue queue = QUEUES.computeIfAbsent(level, ignored -> new Queue());
            // Chunks that were present before impact preserve natural bedrock.
            queue.loaded.forEach((key, work) -> queue.pending.put(key, new Work(work.chunk(), false)));
        }
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && Level.OVERWORLD.equals(level.dimension())
                && ImpactData.get(level).extinct()) activate(level);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            ACTIVE.remove(level);
            synchronized (QUEUES) { QUEUES.remove(level); }
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !Level.OVERWORLD.equals(level.dimension())
                || !(event.getChunk() instanceof LevelChunk chunk)) return;
        synchronized (QUEUES) {
            Queue queue = QUEUES.computeIfAbsent(level, ignored -> new Queue());
            long key = chunk.getPos().toLong();
            Work work = new Work(chunk, event.isNewChunk());
            queue.loaded.put(key, work);
            if (isActive(level)) queue.pending.put(key, work);
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        synchronized (QUEUES) {
            Queue queue = QUEUES.get(level);
            if (queue == null) return;
            long key = event.getChunk().getPos().toLong();
            Work work = queue.loaded.get(key);
            if (work != null && work.chunk() == event.getChunk()) {
                queue.loaded.remove(key);
                queue.pending.remove(key);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || !Level.OVERWORLD.equals(level.dimension()) || !ImpactData.get(level).extinct()) return;
        activate(level);
        List<Work> batch = new ArrayList<>(CHUNKS_PER_TICK);
        synchronized (QUEUES) {
            Queue queue = QUEUES.get(level);
            if (queue == null) return;
            var iterator = queue.pending.values().iterator();
            for (int n = 0; n < CHUNKS_PER_TICK && iterator.hasNext(); n++) {
                batch.add(iterator.next());
                iterator.remove();
            }
        }
        for (Work work : batch) {
            LevelChunk chunk = work.chunk();
            // Never obtain/generate a missing chunk or touch a stale instance.
            if (level.getChunkSource().getChunkNow(chunk.getPos().x, chunk.getPos().z) != chunk) {
                synchronized (QUEUES) {
                    Queue queue = QUEUES.get(level);
                    if (queue != null && queue.loaded.get(chunk.getPos().toLong()) != null
                            && queue.loaded.get(chunk.getPos().toLong()).chunk() == chunk) {
                        queue.pending.putIfAbsent(chunk.getPos().toLong(), work);
                    }
                }
                continue;
            }
            erase(level, chunk, work.newChunk());
        }
    }

    private static void erase(ServerLevel level, LevelChunk chunk, boolean newChunk) {
        // Remove live and deferred block entities before swapping sections;
        // this detaches tickers and listeners without running block-break loot.
        boolean hadBlockEntities = !chunk.getBlockEntitiesPos().isEmpty();
        for (BlockPos pos : List.copyOf(chunk.getBlockEntitiesPos())) chunk.removeBlockEntity(pos);
        chunk.clearAllBlockEntities();
        ((ChunkAccessAccessor) chunk).thelasthorizon$pendingBlockEntities().clear();

        boolean changed = newChunk ? ExtinctTerrainSections.jaggedBedrock(chunk, level.getChunkSource().randomState())
                : ExtinctTerrainSections.preserveBedrock(chunk);
        if (!changed && !hadBlockEntities) return;

        // Points of interest (beds, workstations, portals) are stored outside
        // the block palettes. Remove the records without contacting neighbors.
        var poi = level.getPoiManager();
        var obsolete = poi.getInChunk(type -> true, chunk.getPos(), PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos).toList();
        obsolete.forEach(poi::remove);
        chunk.setAllStarts(Map.of());
        chunk.setAllReferences(Map.of());

        // Convert not-yet-unpacked saved ticks, then remove them from their
        // chunk-local queues rather than querying/ticking individual blocks.
        chunk.unpackTicks(level.getGameTime());
        if (chunk.getBlockTicks() instanceof LevelChunkTicks<?> ticks) ticks.removeIf(tick -> true);
        if (chunk.getFluidTicks() instanceof LevelChunkTicks<?> ticks) ticks.removeIf(tick -> true);
        ExtinctTerrainSections.rebuildHeightmaps(chunk);
        chunk.initializeLightSources();
        chunk.setLightCorrect(false);

        // Reuse the vanilla threaded light engine's reset/rebuild path.
        // No synchronous wait on light workers or chunk-loading calls.
        ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
        ((ThreadedLightEngineAccessor) light).thelasthorizon$resetChunkLight(chunk.getPos());
        light.initializeLight(chunk, false)
                .thenCompose(c -> light.lightChunk(c, false))
                .whenComplete((result, error) -> level.getServer().execute(() -> {
                    if (error != null) {
                        Constants.LOG.error("Failed to relight extinct Overworld chunk {}", chunk.getPos(), error);
                        return;
                    }
                    if (!isActive(level)
                            || level.getChunkSource().getChunkNow(chunk.getPos().x, chunk.getPos().z) != chunk) return;
                    chunk.setUnsaved(true);
                    resend(level, chunk, light);
                }));
        // Send clean terrain immediately; the relight callback sends the
        // final lighting snapshot, including empty light sections.
        resend(level, chunk, light);
    }

    private static void resend(ServerLevel level, LevelChunk chunk, ThreadedLevelLightEngine light) {
        var players = level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false);
        if (players.isEmpty()) return;
        var packet = new ClientboundLevelChunkWithLightPacket(chunk, light, null, null);
        for (ServerPlayer player : players) player.connection.send(packet);
    }
}

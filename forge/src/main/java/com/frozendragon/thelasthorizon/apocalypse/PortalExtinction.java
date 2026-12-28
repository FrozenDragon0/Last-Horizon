package com.frozendragon.thelasthorizon.apocalypse;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.config.ApocalypseConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** At first contact, permanently seal travel into the Overworld and extinguish
 * registered return portals in the dimensions that contain them. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PortalExtinction {
    private static final int REMOVAL_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
            | Block.UPDATE_SUPPRESS_DROPS;
    private static final class Chunks {
        final Map<Long, LevelChunk> loaded = new HashMap<>();
        final LinkedHashMap<Long, LevelChunk> pending = new LinkedHashMap<>();
    }
    private static final Map<ServerLevel, Chunks> TRACKED = new IdentityHashMap<>();
    // Safe for lookup from a LevelChunk mutation hook. No SavedData access
    // or destination guessing from within that hook.
    private static final Map<MinecraftServer, Map<ResourceLocation, Set<Block>>> ACTIVE = new ConcurrentHashMap<>();
    private PortalExtinction() {}

    /** Called on the server thread when the irreversible IMPACTING phase starts.
     * Also invoked on the first Overworld tick after reloading an extinct save. */
    public static void activate(MinecraftServer server) {
        if (ACTIVE.containsKey(server)) return;
        Map<ResourceLocation, Set<Block>> known = new HashMap<>();
        for (String entry : ApocalypseConfig.overworldBoundPortals()) {
            PortalRoute.parse(entry).ifPresent(route -> {
                if (route.isEndExit()) return; // redirected rather than destroyed
                ResourceLocation id = new ResourceLocation(route.block());
                if (!ForgeRegistries.BLOCKS.containsKey(id)) return; // optional mod absent
                Block block = ForgeRegistries.BLOCKS.getValue(id);
                if (block == null || block == Blocks.AIR || block == Blocks.CAVE_AIR || block == Blocks.VOID_AIR) return;
                known.computeIfAbsent(new ResourceLocation(route.dimension()), ignored -> new HashSet<>()).add(block);
            });
        }
        Map<ResourceLocation, Set<Block>> immutable = new HashMap<>();
        known.forEach((dimension, blocks) -> immutable.put(dimension, Set.copyOf(blocks)));
        ACTIVE.put(server, Map.copyOf(immutable));

        // Queue every already loaded chunk in dimensions with declared routes.
        // The palette scan runs now, on the impact tick, not over later days.
        List<ServerLevel> dimensions = new ArrayList<>();
        synchronized (TRACKED) {
            TRACKED.forEach((level, state) -> {
                if (level.getServer() == server && !returnBlocks(level).isEmpty()) {
                    state.pending.putAll(state.loaded);
                    dimensions.add(level);
                }
            });
        }
        int removed = 0;
        for (ServerLevel level : dimensions) removed += clearPending(level);
        Constants.LOG.info("The Last Horizon sealed the Overworld; removed {} loaded return portal blocks.", removed);
    }

    private static Set<Block> returnBlocks(ServerLevel level) {
        var map = ACTIVE.get(level.getServer());
        return map == null ? Set.of() : map.getOrDefault(level.dimension().location(), Set.of());
    }

    /** Only the irreversible clock state closes travel, never a client clock. */
    public static boolean isSealed(ServerLevel level) {
        if (ACTIVE.containsKey(level.getServer())) return true;
        ServerLevel overworld = level.getServer().overworld();
        return overworld != null && ImpactData.get(overworld).inProgress();
    }

    /** Block creation of declared return portals. The redirected End exit
     * portal is exempt, including dragon exit generation. */
    public static boolean rejectsPlacement(Level level, BlockState state) {
        return level instanceof ServerLevel serverLevel && returnBlocks(serverLevel).contains(state.getBlock());
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || Level.OVERWORLD.equals(level.dimension())
                || !(event.getChunk() instanceof LevelChunk chunk)) return;
        synchronized (TRACKED) {
            Chunks state = TRACKED.computeIfAbsent(level, ignored -> new Chunks());
            long key = chunk.getPos().toLong();
            state.loaded.put(key, chunk);
            // The event may fire before FULL, so never touch the level here.
            if (!returnBlocks(level).isEmpty()) state.pending.put(key, chunk);
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        synchronized (TRACKED) {
            Chunks state = TRACKED.get(level);
            if (state == null) return;
            long key = event.getChunk().getPos().toLong();
            if (state.loaded.get(key) == event.getChunk()) {
                state.loaded.remove(key);
                state.pending.remove(key);
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            synchronized (TRACKED) { TRACKED.remove(level); }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.remove(event.getServer());
        synchronized (TRACKED) {
            TRACKED.keySet().removeIf(level -> level.getServer() == event.getServer());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || returnBlocks(level).isEmpty()) return;
        clearPending(level);
    }

    private static int clearPending(ServerLevel level) {
        List<LevelChunk> work;
        synchronized (TRACKED) {
            Chunks state = TRACKED.get(level);
            if (state == null || state.pending.isEmpty()) return 0;
            work = new ArrayList<>(state.pending.values());
            state.pending.clear();
        }
        Set<Block> blocks = returnBlocks(level);
        int removed = 0;
        for (LevelChunk chunk : work) {
            long key = chunk.getPos().toLong();
            // Never request a missing chunk. A newly promoted chunk is retried
            // on the next level tick if its holder is not visible yet.
            if (level.getChunkSource().getChunkNow(chunk.getPos().x, chunk.getPos().z) != chunk) {
                synchronized (TRACKED) {
                    Chunks state = TRACKED.get(level);
                    if (state != null && state.loaded.get(key) == chunk) state.pending.putIfAbsent(key, chunk);
                }
                continue;
            }
            for (var pos : PortalChunkScanner.find(chunk, blocks)) {
                if (!blocks.contains(chunk.getBlockState(pos).getBlock())) continue;
                // Portal interiors only: normal block removal handles lighting,
                // POI bookkeeping and client updates. No drops or frame damage.
                if (level.setBlock(pos, Blocks.AIR.defaultBlockState(), REMOVAL_FLAGS)) {
                    removed++;
                    // Vanilla can defer block-update packets in view-only
                    // chunks; explicitly clear the portal on tracking clients.
                    if (chunk.getFullStatus() == null
                            || !chunk.getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING)) {
                        var packet = new ClientboundBlockUpdatePacket(pos, Blocks.AIR.defaultBlockState());
                        for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false)) {
                            player.connection.send(packet);
                        }
                    }
                }
            }
        }
        return removed;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIgnition(BlockEvent.PortalSpawnEvent event) {
        if (event.getLevel() instanceof ServerLevel level
                && isSealed(level) && returnBlocks(level).contains(Blocks.NETHER_PORTAL)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTravel(EntityTravelToDimensionEvent event) {
        if (!Level.OVERWORLD.equals(event.getDimension())
                || !(event.getEntity().level() instanceof ServerLevel source)
                || Level.OVERWORLD.equals(source.dimension()) || !isSealed(source)) return;
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("message.thelasthorizon.overworld_extinct"), true);
        }
    }
}

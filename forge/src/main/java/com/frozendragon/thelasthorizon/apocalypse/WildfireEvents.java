package com.frozendragon.thelasthorizon.apocalypse;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.config.ApocalypseConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/** Ignites natural tree canopies only when brand-new Overworld chunks appear.
 * World access is deferred out of the potentially incomplete chunk-load event. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WildfireEvents {
    private static final int MAX_PENDING = 2048;
    private static final int MAX_PER_TICK = 3;
    private static final int MAX_CHECKS_PER_TICK = 24;
    private static final int SEARCH_DEPTH = 20;
    private record Pending(ChunkPos pos, long readyAt, long expiresAt, WildfireProfile.Decision decision) {}
    private static final Map<ServerLevel, LinkedHashMap<Long, Pending>> PENDING = new WeakHashMap<>();

    private WildfireEvents() {}

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)
                || !Level.OVERWORLD.equals(level.dimension())
                || !ApocalypseConfig.wildfiresEnabled()
                || !level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) return;

        ChunkPos pos = event.getChunk().getPos();
        var decision = WildfireProfile.decide(level.getDayTime(), ApocalypseConfig.extinctionDay(),
                ApocalypseConfig.wildfireMaxChance(), level.getSeed(), pos.x, pos.z);
        if (decision == null) return;

        // Do not query or change blocks here: a new chunk may not yet be FULL.
        long now = level.getGameTime();
        enqueue(level, new Pending(pos, now + 1, now + 200, decision));
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        synchronized (PENDING) {
            var queue = PENDING.get(level);
            if (queue != null) queue.remove(event.getChunk().getPos().toLong());
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || !Level.OVERWORLD.equals(level.dimension())) return;
        if (ImpactData.get(level).inProgress() || !ApocalypseConfig.wildfiresEnabled()
                || !level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)
                || ApocalypseClock.hasReachedExtinction(level.getDayTime(), ApocalypseConfig.extinctionDay())) {
            synchronized (PENDING) { PENDING.remove(level); }
            return;
        }

        int checks;
        synchronized (PENDING) {
            var queue = PENDING.get(level);
            checks = queue == null ? 0 : Math.min(MAX_CHECKS_PER_TICK, queue.size());
        }
        long now = level.getGameTime();
        int processed = 0;
        for (int i = 0; i < checks && processed < MAX_PER_TICK; i++) {
            Pending next = poll(level);
            if (next == null) break;
            if (now > next.expiresAt()) continue;
            if (now < next.readyAt()) {
                enqueue(level, next);
                continue;
            }

            // Only use existing full chunks. Neighbor availability prevents
            // fire placement/updates from touching an unloaded chunk border.
            LevelChunk chunk = readyChunk(level, next.pos());
            if (chunk == null) {
                enqueue(level, next);
                continue;
            }
            igniteTrees(level, chunk, next.decision());
            processed++;
        }
    }

    private static void enqueue(ServerLevel level, Pending pending) {
        synchronized (PENDING) {
            var queue = PENDING.computeIfAbsent(level, ignored -> new LinkedHashMap<>());
            if (queue.size() < MAX_PENDING) queue.putIfAbsent(pending.pos().toLong(), pending);
        }
    }

    private static Pending poll(ServerLevel level) {
        synchronized (PENDING) {
            var queue = PENDING.get(level);
            if (queue == null || queue.isEmpty()) return null;
            var iterator = queue.values().iterator();
            Pending pending = iterator.next();
            iterator.remove();
            return pending;
        }
    }

    private static LevelChunk readyChunk(ServerLevel level, ChunkPos pos) {
        LevelChunk center = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (center == null || !center.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)) return null;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (level.getChunkSource().getChunkNow(pos.x + dx, pos.z + dz) == null) return null;
            }
        }
        return center;
    }

    /** Bounded canopy/trunk scan. Treeless chunks, lawns, isolated wood
     * structures and player-style persistent leaves do not qualify. */
    static int igniteTrees(ServerLevel level, LevelChunk chunk, WildfireProfile.Decision decision) {
        List<BlockPos> trunks = new ArrayList<>();
        List<BlockPos> leaves = new ArrayList<>();
        ChunkPos cp = chunk.getPos();
        int minX = cp.getMinBlockX(), minZ = cp.getMinBlockZ();
        int minY = level.getMinBuildHeight(), maxY = level.getMaxBuildHeight() - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int top = Math.min(maxY, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z));
                int bottom = Math.max(minY, top - SEARCH_DEPTH);
                for (int y = top; y >= bottom; y--) {
                    pos.set(minX + x, y, minZ + z);
                    BlockState state = chunk.getBlockState(pos);
                    if (state.is(BlockTags.LOGS) && y > minY
                            && chunk.getBlockState(pos.below()).is(BlockTags.LOGS)) {
                        trunks.add(pos.immutable());
                    }
                    // Leave one block of padding at the chunk edges. Canopy
                    // wood may extend to the edge, but fire starts inside it.
                    if (x > 0 && x < 15 && z > 0 && z < 15 && y < maxY
                            && naturalLeaves(state) && chunk.getBlockState(pos.above()).isAir()) {
                        leaves.add(pos.immutable());
                    }
                }
            }
        }
        if (trunks.isEmpty() || leaves.isEmpty()) return 0;

        Collections.shuffle(leaves, new Random(decision.siteSeed()));
        List<BlockPos> lit = new ArrayList<>(decision.ignitions());
        for (BlockPos fuel : leaves) {
            if (lit.size() >= decision.ignitions()) break;
            if (lit.stream().anyMatch(p -> horizontalDistanceSqr(p, fuel) < 25)) continue;
            if (trunks.stream().noneMatch(log -> WildfireProfile.nearTrunk(
                    fuel.getX(), fuel.getY(), fuel.getZ(), log.getX(), log.getY(), log.getZ()))) continue;

            // Recheck the actual leaf and exposed air before committing.
            BlockPos fire = fuel.above();
            BlockState leaf = level.getBlockState(fuel);
            if (!naturalLeaves(leaf) || !leaf.isFlammable(level, fuel, Direction.UP)
                    || !level.isInWorldBounds(fire) || !level.isEmptyBlock(fire)) continue;
            BlockState state = BaseFireBlock.getState(level, fire);
            if (state.canSurvive(level, fire) && level.setBlockAndUpdate(fire, state)) lit.add(fuel);
        }
        return lit.size();
    }

    private static boolean naturalLeaves(BlockState state) {
        return state.is(BlockTags.LEAVES)
                && (!state.hasProperty(BlockStateProperties.PERSISTENT)
                || !state.getValue(BlockStateProperties.PERSISTENT));
    }

    private static int horizontalDistanceSqr(BlockPos a, BlockPos b) {
        int dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }
}

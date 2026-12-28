package com.frozendragon.thelasthorizon.apocalypse;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.mixin.portal.EndDragonFightAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class EndExitEvents {
    private EndExitEvents() {}

    private static void record(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server != null && server.overworld() != null) VisitedDimensionsData.get(server).record(player);
    }
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) record(player);
    }
    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) record(player);
    }
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) record(player);
    }
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.isAlive() && player.tickCount % 100 == 0) record(player);
    }

    private record Destination(ServerLevel level, Vec3 pos, float yaw) {}
    private static ServerLevel level(MinecraftServer server, String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null || !EndExitPolicy.surviving(id)) return null;
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, location));
    }

    private static Optional<Destination> destination(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return Optional.empty();

        // Use vanilla bed/anchor/forced-spawn validation, without consuming an
        // anchor charge (the player is returning alive, not respawning).
        BlockPos respawn = player.getRespawnPosition();
        ServerLevel respawnLevel = level(server, player.getRespawnDimension().location().toString());
        if (respawn != null && respawnLevel != null) {
            Optional<Vec3> valid = Player.findRespawnPositionAndUseSpawnBlock(respawnLevel, respawn,
                    player.getRespawnAngle(), player.isRespawnForced(), true);
            if (valid.isPresent() && respawnLevel.getWorldBorder().isWithinBounds(BlockPos.containing(valid.get()))) {
                return Optional.of(new Destination(respawnLevel, valid.get(), player.getRespawnAngle()));
            }
        }

        Map<String, BlockPos> visited = VisitedDimensionsData.get(server).visited(player.getUUID());
        List<String> candidates = EndExitPolicy.candidates(visited.keySet(), id -> level(server, id) != null,
                new Random(player.getRandom().nextLong()));
        for (String id : candidates) {
            ServerLevel target = level(server, id);
            if (target == null) continue;
            BlockPos preferred = visited.getOrDefault(id, target.getSharedSpawnPos());
            Optional<Vec3> arrival = SafeEndArrival.find(target, preferred);
            if (arrival.isPresent()) return Optional.of(new Destination(target, arrival.get(), player.getYRot()));
        }
        return Optional.empty();
    }

    /** Called solely by an actual End portal collision, after the clock seals
     * the Overworld. Do not intercept other modded teleport mechanisms. */
    public static void leaveEnd(ServerPlayer player) {
        if (player.getPortalCooldown() > 0) return;
        player.setPortalCooldown();
        Optional<Destination> found = destination(player);
        if (found.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.thelasthorizon.no_safe_exit"), true);
            return;
        }
        Destination target = found.get();
        Vec3 p = target.pos();
        player.teleportTo(target.level(), p.x, p.y, p.z, target.yaw(), 0);
        if (player.serverLevel() == target.level()) {
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0;
            record(player);
        }
    }

    /** Repair the empty interior of an already-defeated End fountain in saves
     * that ran v0.6.3. No new fountain/dragon generation or terrain destruction. */
    @SubscribeEvent
    public static void repairLegacyFountain(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || !Level.END.equals(level.dimension()) || level.getGameTime() % 20 != 0
                || !PortalExtinction.isSealed(level) || level.getDragonFight() == null) return;
        var fight = (EndDragonFightAccessor) level.getDragonFight();
        if (!fight.thelasthorizon$dragonKilled() || fight.thelasthorizon$needsStateScanning()
                || fight.thelasthorizon$respawnStage() != null) return;
        BlockPos center = fight.thelasthorizon$portalLocation();
        if (center == null) return;
        List<BlockPos> missing = new ArrayList<>();
        // Vanilla's bowl interior at the portal layer: horizontal radius 2.5,
        // excluding the central bedrock pillar.
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if ((x == 0 && z == 0) || x*x + z*z >= 6.25) continue;
            BlockPos pos = center.offset(x, 0, z);
            if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) return;
            var current = level.getBlockState(pos);
            if (!level.getBlockState(pos.below()).is(Blocks.BEDROCK)
                    || (!current.isAir() && !current.is(Blocks.END_PORTAL))) return;
            if (current.isAir()) missing.add(pos);
        }
        for (BlockPos pos : missing) level.setBlock(pos, Blocks.END_PORTAL.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}

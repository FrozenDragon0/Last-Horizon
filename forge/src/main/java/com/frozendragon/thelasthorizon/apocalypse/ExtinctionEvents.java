package com.frozendragon.thelasthorizon.apocalypse;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.config.ApocalypseConfig;
import com.frozendragon.thelasthorizon.network.ImpactNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** No chunks are force-loaded; the permanent join gate also covers later loads. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ExtinctionEvents {
    private ExtinctionEvents() {}
    private static boolean overworld(ServerLevel level) {
        return Level.OVERWORLD.equals(level.dimension());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || !overworld(level)) return;
        ImpactData data = ImpactData.get(level);
        ImpactSequence.Snapshot before = data.snapshot();
        ImpactSequence.Snapshot state = data.advance(level.getDayTime(), ApocalypseConfig.extinctionDay());
        boolean changed = before.phase() != state.phase();
        if (changed) {
            // Persist the irreversible phase before carrying out any casualties.
            level.getDataStorage().save();
        }
        if (data.inProgress()) PortalExtinction.activate(level.getServer());
        if (changed || (state.phase() == ImpactSequence.Phase.IMPACTING && state.elapsed() % 10 == 0)) {
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                ImpactNetwork.send(player, state);
            }
        }
        if (state.phase() != ImpactSequence.Phase.EXTINCT) return;
        ExtinctTerrain.activate(level);

        // Initial impact includes creative and spectator players. On later
        // ticks, spectators may observe without entering an endless death loop.
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (player.isAlive() && (changed || !player.isSpectator())) forceKill(player);
        }
        if (changed || level.getGameTime() % 20 == 0) {
            List<Entity> loaded = new ArrayList<>();
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof ServerPlayer)) loaded.add(entity);
            }
            for (Entity entity : loaded) {
                if (entity.isRemoved()) continue;
                entity.kill();
                // Non-living entities and modded entities overriding kill
                // must also be removed; no drops survive the join gate.
                if (!entity.isRemoved()) entity.discard();
            }
        }
    }

    private static void forceKill(ServerPlayer player) {
        player.kill();
        if (player.isAlive()) {
            player.setHealth(0);
            player.die(player.damageSources().genericKill());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !overworld(level)) return;
        // Player joins cannot be canceled: that would break login/respawn.
        // They are handled by the server tick and respawn hook instead.
        if (!(event.getEntity() instanceof ServerPlayer) && ImpactData.get(level).extinct()) {
            event.setCanceled(true);
        }
    }

    private static void sync(ServerPlayer player) {
        ServerLevel level = player.getServer().overworld();
        ImpactNetwork.send(player, ImpactData.get(level).snapshot());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (overworld(player.serverLevel()) && ImpactData.get(player.serverLevel()).extinct()) {
            player.setGameMode(GameType.SPECTATOR);
        }
        sync(player);
    }
}

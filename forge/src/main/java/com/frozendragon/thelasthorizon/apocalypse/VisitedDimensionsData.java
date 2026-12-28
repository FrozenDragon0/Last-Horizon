package com.frozendragon.thelasthorizon.apocalypse;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/** Per-player dimension visits, including a recent position for safe arrival
 * searches. Stored independently of player entities, so deaths don't reset it. */
public final class VisitedDimensionsData extends SavedData {
    private static final String NAME = "thelasthorizon_visited_dimensions";
    private final Map<UUID, Map<String, BlockPos>> visits = new HashMap<>();

    public static VisitedDimensionsData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(VisitedDimensionsData::load, VisitedDimensionsData::new, NAME);
    }

    public void record(ServerPlayer player) {
        String dimension = player.level().dimension().location().toString();
        if (!EndExitPolicy.surviving(dimension)) return;
        BlockPos position = player.blockPosition().immutable();
        var playerVisits = visits.computeIfAbsent(player.getUUID(), key -> new HashMap<>());
        if (!position.equals(playerVisits.put(dimension, position))) setDirty();
    }

    public Map<String, BlockPos> visited(UUID player) {
        return Map.copyOf(visits.getOrDefault(player, Map.of()));
    }

    public static VisitedDimensionsData load(CompoundTag tag) {
        VisitedDimensionsData data = new VisitedDimensionsData();
        ListTag players = tag.getList("Players", Tag.TAG_COMPOUND);
        for (int i = 0; i < players.size(); i++) {
            CompoundTag entry = players.getCompound(i);
            if (!entry.hasUUID("Player")) continue;
            Map<String, BlockPos> dimensions = new HashMap<>();
            ListTag locations = entry.getList("Dimensions", Tag.TAG_COMPOUND);
            for (int j = 0; j < locations.size(); j++) {
                CompoundTag location = locations.getCompound(j);
                String dimension = location.getString("Dimension");
                if (EndExitPolicy.surviving(dimension) && location.contains("Position", Tag.TAG_LONG)) {
                    dimensions.put(dimension, BlockPos.of(location.getLong("Position")));
                }
            }
            data.visits.put(entry.getUUID("Player"), dimensions);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag players = new ListTag();
        visits.forEach((uuid, dimensions) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", uuid);
            ListTag locations = new ListTag();
            dimensions.forEach((dimension, position) -> {
                CompoundTag location = new CompoundTag();
                location.putString("Dimension", dimension);
                location.putLong("Position", position.asLong());
                locations.add(location);
            });
            entry.put("Dimensions", locations);
            players.add(entry);
        });
        tag.put("Players", players);
        return tag;
    }
}

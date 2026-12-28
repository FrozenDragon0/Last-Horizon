package com.frozendragon.thelasthorizon.apocalypse;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Persist the last evaluated clock so a reconnect never repeats a shower tick. */
final class MeteorShowerData extends SavedData {
    private long lastTick = -1;

    static MeteorShowerData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(MeteorShowerData::load,
                MeteorShowerData::new, "thelasthorizon_meteor_showers");
    }

    static MeteorShowerData load(CompoundTag tag) {
        MeteorShowerData result = new MeteorShowerData();
        if (tag.contains("LastTick")) result.lastTick = tag.getLong("LastTick");
        return result;
    }

    long advance(long now) {
        long previous = lastTick;
        if (lastTick != now) {
            lastTick = now;
            setDirty();
        }
        return previous;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        tag.putLong("LastTick", lastTick);
        return tag;
    }
}

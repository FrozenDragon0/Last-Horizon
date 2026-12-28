package com.frozendragon.thelasthorizon.apocalypse;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** One permanent, world-scoped extinction record in the Overworld data folder. */
public final class ImpactData extends SavedData {
    private static final String NAME = "thelasthorizon_extinction";
    private ImpactSequence.Snapshot snapshot = ImpactSequence.INITIAL;

    public static ImpactData get(ServerLevel level) {
        return level.getDataStorage()
                .computeIfAbsent(ImpactData::load, ImpactData::new, NAME);
    }

    public static ImpactData load(CompoundTag tag) {
        ImpactData data = new ImpactData();
        try {
            data.snapshot = new ImpactSequence.Snapshot(
                    ImpactSequence.Phase.valueOf(tag.getString("Phase")), tag.getInt("Elapsed"));
        } catch (IllegalArgumentException ignored) {
            // A missing or unknown phase belongs to a fresh/older record.
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putString("Phase", snapshot.phase().name());
        tag.putInt("Elapsed", snapshot.elapsed());
        return tag;
    }

    public ImpactSequence.Snapshot snapshot() { return snapshot; }
    public boolean inProgress() { return snapshot.phase() != ImpactSequence.Phase.APPROACHING; }
    public boolean extinct() { return snapshot.phase() == ImpactSequence.Phase.EXTINCT; }

    public ImpactSequence.Snapshot advance(long dayTime, int extinctionDay) {
        ImpactSequence.Snapshot next = ImpactSequence.advance(snapshot, dayTime, extinctionDay);
        if (!next.equals(snapshot)) {
            snapshot = next;
            setDirty();
        }
        return snapshot;
    }
}

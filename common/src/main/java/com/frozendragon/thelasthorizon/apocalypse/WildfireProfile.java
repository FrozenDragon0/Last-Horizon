package com.frozendragon.thelasthorizon.apocalypse;

import java.util.Random;

/** New-chunk wildfire selection follows the same saved day clock as the comet. */
public final class WildfireProfile {
    public static final double START_PROGRESS = 27.0 / 30.0;
    public static final double DEFAULT_MAX_CHANCE = .80;

    private WildfireProfile() {}

    public record Decision(int ignitions, long siteSeed) {}

    public static double progress(long dayTime, int extinctionDay) {
        long extinction = ApocalypseClock.extinctionTick(extinctionDay);
        if (dayTime < 0 || dayTime >= extinction) return 0.0;
        long start = Math.round(extinction * START_PROGRESS);
        if (dayTime <= start) return 0.0;
        return (dayTime - start) / (double)(extinction - start);
    }

    public static double chance(long dayTime, int extinctionDay, double maxChance) {
        return progress(dayTime, extinctionDay) * Math.max(0.0, Math.min(1.0, maxChance));
    }

    /** Stable per-coordinate roll: no dependence on chunk generation order. */
    public static Decision decide(long dayTime, int extinctionDay, double maxChance,
                                  long worldSeed, int chunkX, int chunkZ) {
        double stage = progress(dayTime, extinctionDay);
        if (stage <= 0 || maxChance <= 0) return null;
        long seed = worldSeed ^ 0xa676f8c0bd6f5c47L
                ^ (long)chunkX * 0x9e3779b97f4a7c15L
                ^ (long)chunkZ * 0xc2b2ae3d27d4eb4fL;
        Random random = new Random(seed ^ (seed >>> 33));
        if (random.nextDouble() >= chance(dayTime, extinctionDay, maxChance)) return null;
        int ignitions = 1 + (int)Math.floor(3.0 * stage);
        return new Decision(ignitions, random.nextLong());
    }

    /** Canopy evidence must be close to trunk wood, not isolated foliage. */
    public static boolean nearTrunk(int leafX, int leafY, int leafZ, int logX, int logY, int logZ) {
        int dx = leafX - logX, dz = leafZ - logZ, dy = leafY - logY;
        return dx * dx + dz * dz <= 36 && dy >= -2 && dy <= 8;
    }
}

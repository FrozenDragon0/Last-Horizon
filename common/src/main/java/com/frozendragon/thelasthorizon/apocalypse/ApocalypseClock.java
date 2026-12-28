package com.frozendragon.thelasthorizon.apocalypse;

/**
 * Pure world-time calculations. The Overworld's saved dayTime is the only
 * clock: no independent tick counter, wall time, or gameTime is used.
 */
public final class ApocalypseClock {
    public static final long TICKS_PER_DAY = 24_000L;
    public static final int DEFAULT_EXTINCTION_DAY = 30;

    private ApocalypseClock() {}

    public static long extinctionTick(int extinctionDay) {
        return Math.max(1L, extinctionDay) * TICKS_PER_DAY;
    }

    public static double day(long dayTime) {
        return Math.max(0L, dayTime) / (double) TICKS_PER_DAY;
    }

    public static double progress(long dayTime, int extinctionDay) {
        return Math.min(1.0, Math.max(0L, dayTime) / (double) extinctionTick(extinctionDay));
    }

    public static long remainingTicks(long dayTime, int extinctionDay) {
        return Math.max(0L, extinctionTick(extinctionDay) - Math.max(0L, dayTime));
    }

    public static boolean hasReachedExtinction(long dayTime, int extinctionDay) {
        return dayTime >= extinctionTick(extinctionDay);
    }
}

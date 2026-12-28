package com.frozendragon.thelasthorizon.apocalypse;

/** Smooth, dayTime-driven visibility and airborne dust density. */
public final class AtmosphericDustProfile {
    public static final double START_PROGRESS = 26.0 / 30.0;
    public static final int DEFAULT_FINAL_FOG_DISTANCE = 36;
    public static final int DEFAULT_MAX_ASH_PER_TICK = 6;

    private AtmosphericDustProfile() {}

    public record Fog(float near, float far) {}

    public static double density(long dayTime, int extinctionDay) {
        long end = ApocalypseClock.extinctionTick(extinctionDay);
        long start = Math.round(end * START_PROGRESS);
        return Math.max(0.0, Math.min(1.0, (dayTime - (double)start) / (end - start)));
    }

    public static Fog fog(float originalNear, float originalFar, double density, double finalDistance) {
        if (!Float.isFinite(originalNear) || !Float.isFinite(originalFar)
                || originalFar <= 0 || originalNear >= originalFar || density <= 0) {
            return new Fog(originalNear, originalFar);
        }
        double t = Math.max(0.0, Math.min(1.0, density));
        double cap = Math.max(1.0, Math.min(originalFar, finalDistance));
        // Geometric interpolation gives a smooth, increasingly visible haze
        // at both low and high client render distances. Never extend fog.
        float far = (float)Math.min(originalFar, originalFar * Math.pow(cap / originalFar, t));
        float near = originalNear <= 0 ? originalNear
                : (float)(originalNear * (far / originalFar) * (1.0 - .80 * t));
        return new Fog(near, far);
    }

    /** Expected particle attempts per client tick; stochastic rounding avoids
     * a sudden increase from zero to one particle at the start of the phase. */
    public static int ashAttempts(double density, int maximum, double roll) {
        double expected = Math.max(0, maximum) * Math.pow(Math.max(0, Math.min(1, density)), 1.35);
        int count = (int)Math.floor(expected);
        return count + (roll < expected - count ? 1 : 0);
    }
}

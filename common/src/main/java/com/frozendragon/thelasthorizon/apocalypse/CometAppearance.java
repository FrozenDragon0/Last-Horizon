package com.frozendragon.thelasthorizon.apocalypse;

/**
 * Deterministic visual profile. Progress is a fraction of the configured
 * world-clock time to impact, not a fraction of real elapsed time.
 *
 * The head expands nonlinearly as distance closes; the more extended coma
 * and tail have independent scales. The initial profile matches v0.2.1.
 */
public record CometAppearance(float tailScale, float comaScale, float nucleusScale,
                              float nucleusOpacity, float daylightOpacity) {
    public static CometAppearance at(double progress) {
        double p = Math.max(0.0, Math.min(1.0, progress));

        // At day 0 the coma is a pinprick and the rocky body is hidden.
        // At impact the nucleus spans approximately 46 degrees of sky.
        float tailScale = (float) (0.82 + 2.38 * p * p);
        float comaScale = (float) (0.12 + 7.88 * p * p * p);
        float nucleusScale = (float) (0.12 + 17.88 * p * p * p * p);
        float nucleusOpacity = smoothstep(0.28, 0.85, p);
        float daylightOpacity = (float) (0.62 + 0.27 * p);

        return new CometAppearance(tailScale, comaScale, nucleusScale,
                nucleusOpacity, daylightOpacity);
    }

    /**
     * Entry heating begins after 80% of the configured approach and reaches
     * full intensity at 98%. This uses the same day clock as the comet size.
     */
    public static float atmosphericHeat(double progress) {
        return smoothstep(0.80, 0.98, progress);
    }

    private static float smoothstep(double start, double end, double value) {
        double t = Math.max(0.0, Math.min(1.0, (value - start) / (end - start)));
        return (float) (t * t * (3.0 - 2.0 * t));
    }
}

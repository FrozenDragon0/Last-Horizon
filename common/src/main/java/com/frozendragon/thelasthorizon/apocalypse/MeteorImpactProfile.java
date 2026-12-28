package com.frozendragon.thelasthorizon.apocalypse;

/** Shared, bounded physical impact parameters. Strong impacts are rarer. */
public final class MeteorImpactProfile {
    public static final float MIN_POWER = 3.5F;
    public static final float MAX_POWER = 12.0F;

    private MeteorImpactProfile() {}

    public static float power(double roll) {
        double t = Math.max(0.0, Math.min(1.0, roll));
        return (float)(MIN_POWER + (MAX_POWER - MIN_POWER) * Math.pow(t, 2.2));
    }

    public static float clampPower(float power) {
        if (!Float.isFinite(power)) return MIN_POWER;
        return Math.max(MIN_POWER, Math.min(MAX_POWER, power));
    }

    public static float size(float power) {
        return .85F + 1.25F * (clampPower(power) - MIN_POWER) / (MAX_POWER - MIN_POWER);
    }

    /** Covers the blast's entity radius, block rays and neighbor updates. */
    public static int padding(float power) {
        return (int)Math.ceil(2.0 * clampPower(power)) + 4;
    }
}

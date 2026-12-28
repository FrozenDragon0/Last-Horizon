package com.frozendragon.thelasthorizon.apocalypse;

/** World-clock-only color styling; does not alter weather, lighting or biomes. */
public final class AtmospherePalette {
    // 25 / 30: keep the last sixth of any configured apocalypse for discoloration.
    public static final double START_PROGRESS = 25.0 / 30.0;

    private AtmospherePalette() {}

    public record Color(double red, double green, double blue) {}

    public static double progress(long dayTime, int extinctionDay) {
        double approach = ApocalypseClock.progress(dayTime, extinctionDay);
        return Math.max(0.0, Math.min(1.0, (approach - START_PROGRESS) / (1.0 - START_PROGRESS)));
    }

    public static Color sky(Color original, double progress) {
        double t = clamp(progress);
        return tint(original, t, lerp(.91, .54, t), lerp(.52, .15, t), 1.0);
    }

    public static Color fog(Color original, double progress) {
        double t = clamp(progress);
        // A softer, dustier gold than the sky overhead.
        return tint(original, t, lerp(.94, .70, t), lerp(.64, .34, t), .92);
    }

    private static Color tint(Color original, double t, double green, double blue, double maxStrength) {
        if (t <= 0.0) return original;
        // Keep the original peak brightness: nighttime stays dark, rainfall
        // still dims the sky and the effect cannot create light in caves.
        double brightness = Math.max(original.red(), Math.max(original.green(), original.blue()));
        // Let the initial golden haze become apparent within the first day.
        double strength = maxStrength * (1.0 - Math.pow(1.0 - t, 4.0));
        return new Color(clamp(lerp(original.red(), brightness, strength)),
                clamp(lerp(original.green(), brightness * green, strength)),
                clamp(lerp(original.blue(), brightness * blue, strength)));
    }

    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static double clamp(double v) { return Math.max(0.0, Math.min(1.0, v)); }
}

package com.frozendragon.thelasthorizon.apocalypse;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleFunction;

/**
 * Deterministic, short-lived meteor streaks and far-horizon impacts.
 * Coordinates are in the same local sky-plane units as the main comet.
 * No entities, physical explosions, terrain changes or real-time timers.
 */
public final class FragmentSchedule {
    private static final long STREAK_SLOT_TICKS = 600L;
    private static final double FIRST_STREAKS = 0.43;
    private static final double NOMINAL_RADIUS = 2.35;

    /** Direction points along the path; the luminous trail follows behind. */
    public record Fragment(double x, double y, double direction, double radius,
                           double trailLength, double opacity, double heat) {}

    /** Final parent-plane position is shared by the incoming head and glow. */
    public record ImpactGlow(double x, double y, double size, double flash, double glow,
                             double dust, double dustRise) {}

    public record Scene(List<Fragment> fragments, List<ImpactGlow> impacts) {}

    /** A straight descending ray. Time changes speed, never the heading. */
    private record Path(double x0, double y0, double x1, double y1) {
        double x(double t) { return x0 + (x1 - x0) * t; }
        double y(double t) { return y0 + (y1 - y0) * t; }
        double direction() { return Math.atan2(y1-y0,x1-x0); }
    }

    private FragmentSchedule() {}

    public static List<Fragment> sample(long dayTime, int extinctionDay) {
        return scene(dayTime, extinctionDay).fragments();
    }

    public static Scene scene(long dayTime, int extinctionDay) {
        return scene(dayTime, extinctionDay, x -> new CometSkyLayout.Target(x, CometSkyLayout.HORIZON_Y));
    }

    /** Client may adjust only the visual endpoints; all timing stays authoritative. */
    public static Scene scene(long dayTime, int extinctionDay,
                              DoubleFunction<CometSkyLayout.Target> horizon) {
        if (dayTime < 0) return new Scene(List.of(), List.of());
        long extinction = ApocalypseClock.extinctionTick(extinctionDay);
        double p = ApocalypseClock.progress(dayTime, extinctionDay);
        if (p < FIRST_STREAKS) return new Scene(List.of(), List.of());

        List<Fragment> visible = new ArrayList<>();
        List<ImpactGlow> impacts = new ArrayList<>();
        // A short-lived meteor occasionally peels off. Check the current and
        // two preceding slots so its afterglow can survive a slot boundary.
        if (dayTime <= extinction + 900L) {
            long slot = dayTime / STREAK_SLOT_TICKS;
            for (int i = 0; i < 3 && slot >= i; i++) {
                addStreak(visible, impacts, dayTime, extinctionDay, slot - i, horizon);
            }
        }
        return new Scene(List.copyOf(visible), List.copyOf(impacts));
    }

    private static void addStreak(List<Fragment> visible, List<ImpactGlow> impacts,
                                  long dayTime, int extinctionDay, long slot,
                                  DoubleFunction<CometSkyLayout.Target> horizon) {
        Random random = new Random(970321L ^ slot * 0x9e3779b97f4a7c15L);
        long start = slot * STREAK_SLOT_TICKS + 40 + random.nextInt(400);
        long duration = 140 + random.nextInt(100);
        long impact = start + duration;
        long elapsed = dayTime - start;
        if (elapsed <= 0 || elapsed > duration + 300L) return;

        double releaseProgress = ApocalypseClock.progress(start, extinctionDay);
        if (releaseProgress < FIRST_STREAKS || impact > ApocalypseClock.extinctionTick(extinctionDay)) return;
        double chance = 0.14 + 0.86 * smoothstep(FIRST_STREAKS, 0.94, releaseProgress);
        if (random.nextDouble() > chance) return;

        double angle = Math.toRadians(-165 + random.nextDouble() * 155.0);
        double parentRadius = NOMINAL_RADIUS * CometAppearance.at(releaseProgress).nucleusScale();
        double travel = 28.0 + 44.0 * releaseProgress;
        Path path = path(angle, parentRadius, travel, horizon);
        if (elapsed >= duration) {
            addGlow(impacts, elapsed - duration, path, .66 + .65 * releaseProgress,
                    220L, .70 + .30 * releaseProgress);
            return;
        }

        double age = elapsed / (double) duration;
        double t = 0.52 * age + 0.48 * age * age;
        double radius = (0.11 + 0.62 * releaseProgress) * (1.0 - age * 0.23);
        double alpha = smoothstep(0.0, 0.11, age);
        double trailLength = (4.0 + 13.0 * releaseProgress)
                * (0.40 + 0.60 * smoothstep(0.0, 0.30, age));
        double heat = Math.max(0.38 + 0.62 * smoothstep(FIRST_STREAKS, 0.91, releaseProgress),
                smoothstep(0.45, 1.0, age));
        visible.add(new Fragment(path.x(t), path.y(t), path.direction(), radius, trailLength,
                alpha, heat));
    }

    private static Path path(double angle, double radius, double travel,
                             DoubleFunction<CometSkyLayout.Target> horizon) {
        double c=Math.cos(angle),s=Math.sin(angle);
        double x0=.90*radius*c, y0=.90*radius*s;
        double nominalX=c*(32.0+.86*travel);
        CometSkyLayout.Target target=horizon.apply(nominalX);
        // A cap protects against extreme render/height settings. Even a
        // fragment from the very bottom of the nucleus must descend.
        double y1=Math.min(target.y(),y0-1.0);
        return new Path(x0,y0,target.x(),y1);
    }

    private static void addGlow(List<ImpactGlow> impacts, long elapsed, Path path, double size,
                                long duration, double strength) {
        if (elapsed < 0 || elapsed >= duration) return;
        double age = elapsed / (double) duration;
        double flash = strength * Math.exp(-elapsed / 9.0);
        double glow = strength * (0.38 + .62 * smoothstep(0, 12, elapsed))
                * Math.pow(1.0 - age, 1.4);
        double expansion = .86 + .52 * smoothstep(0, .52, age);
        // Dust follows the impact rather than appearing at peak brightness.
        double dust = strength * smoothstep(8, 65, elapsed) * Math.pow(1.0-age,1.25);
        double dustRise = .7 + 5.5 * Math.pow(age,.65);
        impacts.add(new ImpactGlow(path.x1, path.y1, size*expansion, flash, glow, dust, dustRise));
    }

    private static double smoothstep(double a, double b, double value) {
        double t = Math.max(0.0, Math.min(1.0, (value - a) / (b - a)));
        return t * t * (3.0 - 2.0 * t);
    }
}

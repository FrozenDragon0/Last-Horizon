package com.frozendragon.thelasthorizon.apocalypse;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Deterministic bursts evolving into near-continuous bombardment on dayTime. */
public final class MeteorShowerSchedule {
    public static final double START_PROGRESS = 25.0 / 30.0;
    public static final long SLOT_TICKS = 1200;
    public static final int MAX_REPLAY_TICKS = 20;
    public record Strike(long tick, long seed) {}

    private MeteorShowerSchedule() {}

    public static List<Strike> between(long previous, long now, int extinctionDay, long worldSeed) {
        if (now <= previous || now < 0) return List.of();
        long extinction = ApocalypseClock.extinctionTick(extinctionDay);
        long start = Math.round(extinction * START_PROGRESS);
        if (now < start || now >= extinction) return List.of();
        // Large clock changes (sleep or commands) discard missed launches.
        long from = Math.max(start, previous < 0 || now - previous > MAX_REPLAY_TICKS ? now : previous + 1);
        List<Strike> result = new ArrayList<>();
        for (long slot = from / SLOT_TICKS; slot <= now / SLOT_TICKS; slot++) {
            Random random = new Random(worldSeed ^ 0x47b1a91c73f4e291L ^ slot * 0x9e3779b97f4a7c15L);
            long slotStart = slot * SLOT_TICKS;
            double progress = Math.max(0.0, Math.min(1.0,
                    (slotStart - start) / (double)(extinction - start)));
            // Ensure the final window is continuous even for very short
            // custom deadlines where the phase boundary bisects a slot.
            long continuousStart = start + Math.round(.80 * (extinction - start));
            if (slotStart + SLOT_TICKS > continuousStart) progress = Math.max(.80, progress);
            // The final day (last fifth of the bombardment phase) has no
            // skipped windows. Earlier windows increasingly often run.
            if (random.nextDouble() >= .20 + .80 * smoothstep(0.0, .80, progress)) continue;
            double continuous = smoothstep(.35, .80, progress);

            // Early bursts begin at random points in a window. In the last
            // day, start almost immediately and continue to its end.
            long tick = slotStart + 8 + random.nextInt(9)
                    + Math.round((40 + random.nextInt(440)) * (1.0 - continuous));
            long end = Math.min(extinction, slotStart + SLOT_TICKS - 8);
            int initialCount = 12 + (int)Math.floor(19 * progress) + random.nextInt(7);
            int count = initialCount + (int)Math.round(100 * continuous);
            for (int i = 0; i < count && tick < end; i++) {
                long seed = random.nextLong();
                if (tick >= from && tick <= now) result.add(new Strike(tick, seed));
                // One meteor at a time, with an irregular gap. The long
                // lulls replace the old minute-long breaks near extinction.
                int gap = 10 + random.nextInt(16);
                if (random.nextDouble() < .065 * continuous) gap += 55 + random.nextInt(65);
                tick += gap;
            }
        }
        return List.copyOf(result);
    }

    /** Test showers always stagger their launches, even with dayTime frozen. */
    public static List<Strike> manual(long firstGameTick, int count, long seed) {
        if (count < 1 || count > 64) throw new IllegalArgumentException("Invalid test shower size");
        Random random = new Random(seed);
        List<Strike> result = new ArrayList<>(count);
        long tick = firstGameTick;
        for (int i = 0; i < count; i++) {
            result.add(new Strike(tick, random.nextLong()));
            tick += 10 + random.nextInt(16);
            if (i % 8 == 7) tick += 35 + random.nextInt(31);
        }
        return List.copyOf(result);
    }

    /** At most the latest due launch is used after small dayTime jumps. */
    public static Strike latest(List<Strike> strikes) {
        return strikes.isEmpty() ? null : strikes.get(strikes.size() - 1);
    }

    private static double smoothstep(double from, double to, double value) {
        double t = Math.max(0, Math.min(1, (value - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }
}

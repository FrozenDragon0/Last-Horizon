package com.frozendragon.thelasthorizon.apocalypse;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.config.ApocalypseConfig;
import com.frozendragon.thelasthorizon.entity.MeteorEntity;
import com.frozendragon.thelasthorizon.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Natural showers, scoped to populated Overworld areas. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MeteorShowers {
    // Temporary operator tests are world-scoped and never persisted.
    private record ManualShower(Vec3 center, ArrayDeque<MeteorShowerSchedule.Strike> pending) {}
    private static final Map<ServerLevel, ManualShower> TEST_SHOWERS = new WeakHashMap<>();

    private MeteorShowers() {}

    public static void startTestShower(ServerLevel level, Vec3 center) {
        var strikes = MeteorShowerSchedule.manual(level.getGameTime() + 1, 24, level.getRandom().nextLong());
        TEST_SHOWERS.put(level, new ManualShower(center, new ArrayDeque<>(strikes)));
    }

    /** A test burst takes precedence so its pauses are visible and neither
     * scheduler can create a double launch. Reissuing the command replaces it. */
    private static boolean tickTestShower(ServerLevel level) {
        ManualShower shower = TEST_SHOWERS.get(level);
        if (shower == null) return false;
        long now = level.getGameTime();
        MeteorShowerSchedule.Strike due = null;
        while (!shower.pending().isEmpty() && shower.pending().peekFirst().tick() <= now) {
            due = shower.pending().removeFirst();
        }
        if (due != null) {
            RandomSource random = RandomSource.create(due.seed());
            // Alternate types, preserving the prior test command's 50/50 mix.
            spawnNear(level, shower.center(), (shower.pending().size() & 1) == 1, random);
        }
        if (shower.pending().isEmpty()) TEST_SHOWERS.remove(level);
        return true;
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || !Level.OVERWORLD.equals(level.dimension())) return;
        long now = level.getDayTime();
        long previous = MeteorShowerData.get(level).advance(now);
        if (ImpactData.get(level).inProgress()) {
            TEST_SHOWERS.remove(level);
            return;
        }
        if (tickTestShower(level)) return;
        if (!ApocalypseConfig.meteorShowersEnabled() || now <= previous) return;
        // Time-altering mods may advance several day ticks at once. Never
        // turn skipped scheduled launches into a simultaneous volley.
        var strike = MeteorShowerSchedule.latest(MeteorShowerSchedule.between(
                previous, now, ApocalypseConfig.extinctionDay(), level.getSeed()));
        if (strike == null) return;

        // One burst per group, rather than multiplying danger for every
        // nearby player. Disconnected or spectator-only areas get none.
        List<Vec3> groups = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            Vec3 center = player.position();
            if (groups.stream().anyMatch(p -> horizontalDistanceSqr(p, center) < 128 * 128)) continue;
            groups.add(center);
        }
        for (int i = 0; i < groups.size(); i++) {
            RandomSource random = RandomSource.create(strike.seed() ^ ((long)i * 0x9e3779b97f4a7c15L));
            spawnNear(level, groups.get(i), random.nextDouble() < ApocalypseConfig.explosiveMeteorChance(), random);
        }
    }

    private static double horizontalDistanceSqr(Vec3 a, Vec3 b) {
        double x=a.x-b.x, z=a.z-b.z;
        return x*x + z*z;
    }

    /** Natural and operator test meteors share the same safe spawn checks. */
    public static boolean spawnNear(ServerLevel level, Vec3 center, boolean explosive, RandomSource random) {
        return spawnNear(level, center, explosive, random, null);
    }

    /** Optional fixed explosive power for reproducible operator testing. */
    public static boolean spawnNear(ServerLevel level, Vec3 center, boolean explosive, RandomSource random,
                                    Float fixedPower) {
        if (!Level.OVERWORLD.equals(level.dimension()) || ImpactData.get(level).inProgress()) return false;
        float power = fixedPower == null ? MeteorImpactProfile.power(random.nextDouble())
                : MeteorImpactProfile.clampPower(fixedPower);
        int padding = explosive ? MeteorImpactProfile.padding(power) : 5;
        for (int attempt = 0; attempt < 12; attempt++) {
            // Aim near players, never deliberately at the player's position.
            double angle = random.nextDouble() * Math.PI * 2;
            double radius = 22 + random.nextDouble() * 42;
            int x = (int)Math.floor(center.x + Math.cos(angle) * radius);
            int z = (int)Math.floor(center.z + Math.sin(angle) * radius);
            Vec3 column = new Vec3(x + .5, level.getSeaLevel(), z + .5);
            if (!MeteorEntity.loaded(level, column, padding)
                    || !level.isPositionEntityTicking(BlockPos.containing(column.x, column.y, column.z))) continue;
            int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            if (y <= level.getMinBuildHeight()) continue;
            Vec3 target = new Vec3(x+.5, y-.6, z+.5);

            // Enter from roughly the north-west, the parent comet's direction.
            double drift = Math.toRadians(-45 + (random.nextDouble()-.5)*45);
            double horizontal = 18 + random.nextDouble()*20;
            double height = 65 + random.nextDouble()*35;
            Vec3 origin = target.add(Math.sin(drift)*horizontal, height, -Math.cos(drift)*horizontal);
            if (!safeFlight(level, origin, target)) continue;

            MeteorEntity meteor = ModEntities.METEOR.get().create(level);
            if (meteor == null) return false;
            float size = explosive ? MeteorImpactProfile.size(power) : .75F + random.nextFloat()*.65F;
            meteor.configure(explosive, size, power);
            meteor.setPos(origin.x, origin.y, origin.z);
            meteor.setDeltaMovement(target.subtract(origin).normalize().scale(1.7 + random.nextDouble()*.7));
            return level.addFreshEntity(meteor);
        }
        return false;
    }

    private static boolean safeFlight(ServerLevel level, Vec3 from, Vec3 to) {
        // No forced chunks and no projectiles left hanging in unticked chunks.
        for (int i = 0; i <= 8; i++) {
            Vec3 p = from.lerp(to, i/8.0);
            if (!MeteorEntity.loaded(level, p, 2)
                    || !level.isPositionEntityTicking(BlockPos.containing(p.x, level.getSeaLevel(), p.z))) return false;
        }
        return true;
    }
}

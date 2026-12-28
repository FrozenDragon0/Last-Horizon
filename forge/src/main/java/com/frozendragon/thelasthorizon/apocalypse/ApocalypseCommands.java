package com.frozendragon.thelasthorizon.apocalypse;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.config.ApocalypseConfig;
import com.mojang.brigadier.arguments.FloatArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/** Operator-only diagnostic; always reads the actual server Overworld clock. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ApocalypseCommands {
    private ApocalypseCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(Constants.MOD_ID)
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("meteor")
                        .then(Commands.literal("explosive")
                                .executes(ctx -> testMeteor(ctx.getSource(), true, null))
                                .then(Commands.argument("power", FloatArgumentType.floatArg(MeteorImpactProfile.MIN_POWER, MeteorImpactProfile.MAX_POWER))
                                        .executes(ctx -> testMeteor(ctx.getSource(), true, FloatArgumentType.getFloat(ctx, "power")))))
                        .then(Commands.literal("incendiary").executes(ctx -> testMeteor(ctx.getSource(), false, null))))
                .then(Commands.literal("shower").executes(ctx -> startTestShower(ctx.getSource())))
                .then(Commands.literal("status").executes(context -> {
                    var source = context.getSource();
                    long dayTime = source.getServer().overworld().getDayTime();
                    int extinctionDay = ApocalypseConfig.extinctionDay();
                    double day = ApocalypseClock.day(dayTime);
                    double progress = ApocalypseClock.progress(dayTime, extinctionDay);
                    long remaining = ApocalypseClock.remainingTicks(dayTime, extinctionDay);
                    String message = String.format(Locale.ROOT,
                            "The Last Horizon | Day %.3f / %d | Approach: %.2f%% | Remaining: %.3f days | Day time: %d",
                            day, extinctionDay, progress * 100.0,
                            remaining / (double) ApocalypseClock.TICKS_PER_DAY, dayTime);
                    var scene = FragmentSchedule.scene(dayTime, extinctionDay);
                    message += String.format(Locale.ROOT, " | Meteor streaks: %d | Horizon glows: %d",
                            scene.fragments().size(), scene.impacts().size());
                    var impact = ImpactData.get(source.getServer().overworld()).snapshot();
                    message += " | Extinction: " + impact.phase();
                    if (impact.phase() == ImpactSequence.Phase.IMPACTING)
                        message += " (" + impact.elapsed() + "/" + ImpactSequence.IMPACT_TICKS + " ticks)";

                    if (impact.phase() == ImpactSequence.Phase.EXTINCT)
                        message += " | Pending terrain chunks: " + ExtinctTerrain.pendingChunks(source.getServer().overworld());
                    final Component result = Component.literal(message);
                    source.sendSuccess(() -> result, false);
                    return 1;
                })));
    }

    private static int startTestShower(CommandSourceStack source) {
        var level = source.getLevel();
        if (!Level.OVERWORLD.equals(level.dimension())) {
            source.sendFailure(Component.literal("Meteor tests are Overworld-only."));
            return 0;
        }
        if (ImpactData.get(level).inProgress()) {
            source.sendFailure(Component.literal("The final impact has begun; meteor tests are unavailable."));
            return 0;
        }
        MeteorShowers.startTestShower(level, source.getPosition());
        source.sendSuccess(() -> Component.literal("Scheduled a staggered shower of up to 24 meteors nearby."), false);
        return 24;
    }

    private static int testMeteor(CommandSourceStack source, boolean explosive, Float power) {
        var level = source.getLevel();
        if (!Level.OVERWORLD.equals(level.dimension())) {
            source.sendFailure(Component.literal("Meteor tests are Overworld-only."));
            return 0;
        }
        if (ImpactData.get(level).inProgress()) {
            source.sendFailure(Component.literal("The final impact has begun; meteor tests are unavailable."));
            return 0;
        }
        if (!MeteorShowers.spawnNear(level, source.getPosition(), explosive, level.getRandom(), power)) {
            source.sendFailure(Component.literal("No suitable loaded meteor flight path. Try an open area."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Spawned a physical meteor."), false);
        return 1;
    }
}

package com.frozendragon.thelasthorizon.config;

import com.frozendragon.thelasthorizon.apocalypse.ApocalypseClock;
import com.frozendragon.thelasthorizon.apocalypse.AtmosphericDustProfile;
import com.frozendragon.thelasthorizon.apocalypse.WildfireProfile;
import com.frozendragon.thelasthorizon.apocalypse.PortalRoute;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

/** Per-world Forge SERVER config, synchronized to clients on login. */
public final class ApocalypseConfig {
    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.IntValue EXTINCTION_DAY;
    private static final ForgeConfigSpec.BooleanValue METEOR_SHOWERS_ENABLED;
    private static final ForgeConfigSpec.DoubleValue EXPLOSIVE_METEOR_CHANCE;
    private static final ForgeConfigSpec.BooleanValue WILDFIRES_ENABLED;
    private static final ForgeConfigSpec.DoubleValue WILDFIRE_MAX_CHANCE;
    private static final ForgeConfigSpec.BooleanValue ATMOSPHERIC_DUST_ENABLED;
    private static final ForgeConfigSpec.IntValue FINAL_FOG_DISTANCE;
    private static final ForgeConfigSpec.IntValue MAX_ASH_PER_TICK;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> OVERWORLD_BOUND_PORTALS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("apocalypse");
        EXTINCTION_DAY = builder
                .comment("Overworld day on which the comet reaches the world.",
                        "Day 0 starts at world dayTime 0; day 30 begins at 720000 day ticks.",
                        "Uses the saved day/night clock, so sleeping, time commands,",
                        "and other mods which change actual Overworld dayTime affect the approach.",
                        "Impact permanently eliminates Overworld entities and reduces terrain to bedrock. Use a disposable world for tests.")
                .defineInRange("extinctionDay", ApocalypseClock.DEFAULT_EXTINCTION_DAY, 1, 1_000_000);
        builder.pop();
        builder.push("meteorShowers");
        METEOR_SHOWERS_ENABLED = builder.comment("Enable physical meteor showers in the last sixth of the approach (day 25 by default).")
                .define("enabled", true);
        EXPLOSIVE_METEOR_CHANCE = builder.comment("Fraction of physical meteors that explode. The others ignite fires without an explosion.")
                .defineInRange("explosiveChance", .35, 0.0, 1.0);
        builder.pop();
        builder.push("wildfires");
        WILDFIRES_ENABLED = builder.comment("Allow naturally generated Overworld tree canopies to catch fire during the final tenth of the countdown.")
                .define("enabled", true);
        WILDFIRE_MAX_CHANCE = builder.comment("Maximum new-chunk wildfire chance near extinction. Treeless chunks are always unaffected.")
                .defineInRange("maxChunkChance", WildfireProfile.DEFAULT_MAX_CHANCE, 0.0, 1.0);
        builder.pop();
        builder.push("atmosphericDust");
        ATMOSPHERIC_DUST_ENABLED = builder.comment("Enable increasing Overworld ash and terrain fog from day 26 (26/30 of the configured deadline).")
                .define("enabled", true);
        FINAL_FOG_DISTANCE = builder.comment("Terrain fog end distance in blocks at extinction. Never extends shorter existing fog.")
                .defineInRange("finalFogDistance", AtmosphericDustProfile.DEFAULT_FINAL_FOG_DISTANCE, 16, 128);
        MAX_ASH_PER_TICK = builder.comment("Maximum local ash particle spawn attempts per client tick near extinction. Set 0 to disable particles alone.")
                .defineInRange("maxAshPerTick", AtmosphericDustProfile.DEFAULT_MAX_ASH_PER_TICK, 0, 12);
        builder.pop();
        builder.push("portals");
        OVERWORLD_BOUND_PORTALS = builder
                .comment("Return portal interiors to destroy when the Overworld reaches extinction.",
                        "Each entry is source_dimension|portal_block, using full registry IDs.",
                        "Only list portals that actually return to the Overworld in your modpack.",
                        "Default vanilla route: Nether portal in the Nether. The End exit is redirected, never destroyed.",
                        "Examples for default modded routes: aether:the_aether|aether:aether_portal",
                        "and twilightforest:twilight_forest|twilightforest:twilight_portal.",
                        "Remove or change routes if another mod redirects them. Unlisted travel into the Overworld is still denied.",
                        "Changes take effect after restarting the server.")
                .defineListAllowEmpty("overworldBoundPortals", PortalRoute.DEFAULTS,
                        value -> value instanceof String entry && PortalRoute.parse(entry).isPresent());
        builder.pop();
        SPEC = builder.build();
    }

    private ApocalypseConfig() {}

    public static List<? extends String> overworldBoundPortals() {
        return SPEC.isLoaded() ? OVERWORLD_BOUND_PORTALS.get() : PortalRoute.DEFAULTS;
    }

    public static int extinctionDay() {
        // During early client connection the world may exist before its
        // server config arrives. Use the default until Forge loads/syncs it.
        return SPEC.isLoaded() ? EXTINCTION_DAY.get() : ApocalypseClock.DEFAULT_EXTINCTION_DAY;
    }

    public static boolean meteorShowersEnabled() {
        return !SPEC.isLoaded() || METEOR_SHOWERS_ENABLED.get();
    }

    public static double explosiveMeteorChance() {
        return SPEC.isLoaded() ? EXPLOSIVE_METEOR_CHANCE.get() : .35;
    }

    public static boolean wildfiresEnabled() {
        return !SPEC.isLoaded() || WILDFIRES_ENABLED.get();
    }

    public static double wildfireMaxChance() {
        return SPEC.isLoaded() ? WILDFIRE_MAX_CHANCE.get() : WildfireProfile.DEFAULT_MAX_CHANCE;
    }

    public static boolean atmosphericDustEnabled() {
        return !SPEC.isLoaded() || ATMOSPHERIC_DUST_ENABLED.get();
    }

    public static int finalFogDistance() {
        return SPEC.isLoaded() ? FINAL_FOG_DISTANCE.get() : AtmosphericDustProfile.DEFAULT_FINAL_FOG_DISTANCE;
    }

    public static int maxAshPerTick() {
        return SPEC.isLoaded() ? MAX_ASH_PER_TICK.get() : AtmosphericDustProfile.DEFAULT_MAX_ASH_PER_TICK;
    }
}

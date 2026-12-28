package com.frozendragon.thelasthorizon.apocalypse;

import java.util.*;
import java.util.function.Predicate;

/** Candidate order after a missing/invalid surviving respawn point. */
public final class EndExitPolicy {
    public static final String OVERWORLD = "minecraft:overworld";
    public static final String END = "minecraft:the_end";
    public static final String NETHER = "minecraft:the_nether";
    private EndExitPolicy() {}

    public static boolean surviving(String dimension) {
        return dimension != null && !OVERWORLD.equals(dimension) && !END.equals(dimension);
    }

    public static List<String> candidates(Collection<String> visited, Predicate<String> available, Random random) {
        List<String> choices = new ArrayList<>();
        for (String id : new LinkedHashSet<>(visited)) {
            if (surviving(id) && !NETHER.equals(id) && available.test(id)) choices.add(id);
        }
        // Random among visited, installed non-vanilla destinations. Nether is
        // reserved as a fallback, not mixed in with the unlocked choices.
        Collections.shuffle(choices, random);
        if (available.test(NETHER)) choices.add(NETHER);
        return choices;
    }
}

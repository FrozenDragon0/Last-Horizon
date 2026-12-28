package com.frozendragon.thelasthorizon.apocalypse;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** A declared portal block whose destination is the Overworld, scoped to
 * the dimension containing that block. Never guess by the block's name. */
public record PortalRoute(String dimension, String block) {
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    public static final List<String> DEFAULTS = List.of(
            "minecraft:the_nether|minecraft:nether_portal");

    public static Optional<PortalRoute> parse(String entry) {
        if (entry == null) return Optional.empty();
        String[] parts = entry.split("\\|", -1);
        if (parts.length != 2) return Optional.empty();
        String dimension = parts[0].trim(), block = parts[1].trim();
        if (!ID.matcher(dimension).matches() || !ID.matcher(block).matches()
                || dimension.equals("minecraft:overworld") || block.equals("minecraft:air")) return Optional.empty();
        return Optional.of(new PortalRoute(dimension, block));
    }
    /** Also ignore an old v0.6.3 config entry; the redirected exit must survive. */
    public boolean isEndExit() {
        return matches("minecraft:the_end", "minecraft:end_portal");
    }
    public boolean matches(String dimensionId, String blockId) {
        return dimension.equals(dimensionId) && block.equals(blockId);
    }
}

package com.frozendragon.thelasthorizon.apocalypse;

/** Shared parent sky orientation and plane-to-horizon intersection. */
public final class CometSkyLayout {
    public static final double AZIMUTH_DEGREES = 315.0;
    public static final double ELEVATION_DEGREES = 38.0;
    public static final double SKY_DISTANCE = 100.0;

    // In the parent plane, world height = distance*sin(elevation)
    // + localY*cos(elevation). Zero is the geometric horizon.
    public static final double HORIZON_Y =
            -SKY_DISTANCE * Math.tan(Math.toRadians(ELEVATION_DEGREES));

    public record Target(double x, double y) {}

    /** Horizontal bearing of a nominal horizon target, in world radians. */
    public static double bearing(double nominalX) {
        double horizontalForward = SKY_DISTANCE / Math.cos(Math.toRadians(ELEVATION_DEGREES));
        return Math.toRadians(AZIMUTH_DEGREES) + Math.atan2(nominalX, horizontalForward);
    }

    /**
     * Project a distant surface ray back onto the parent plane. Its bearing
     * stays identical even when the camera rises or the render distance changes.
     * Clamp extreme slopes to keep the ray on the forward celestial hemisphere.
     */
    public static Target terrainTarget(double nominalX, double heightDifference, double distance) {
        double elevation = Math.toRadians(ELEVATION_DEGREES);
        double ce = Math.cos(elevation), se = Math.sin(elevation);
        double horizontalForward = SKY_DISTANCE / ce;
        double length = Math.hypot(horizontalForward, nominalX);
        double h = horizontalForward / length, r = nominalX / length;
        double minSlope = Math.max(-1.0, (.22 - h * ce) / se);
        double slope = Math.max(minSlope, Math.min(.22, heightDifference / Math.max(16.0, distance)));
        double projection = SKY_DISTANCE / (h * ce + slope * se);
        return new Target(projection * r, projection * (-h * se + slope * ce));
    }

    private CometSkyLayout() {}
}

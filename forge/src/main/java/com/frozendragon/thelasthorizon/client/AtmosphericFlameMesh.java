package com.frozendragon.thelasthorizon.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Scale-independent animated plasma geometry, expressed in nucleus radii.
 * Outer wake and shock envelope go behind the rock, and a thin translucent
 * hot rim goes in front of it. Nothing is an entity or an external asset.
 */
final class AtmosphericFlameMesh {
    record Vertex(float x, float y, float red, float green, float blue,
                  float alpha, float wobble, float phase) {}

    static final double TAIL_ANGLE = Math.toRadians(28.0);
    private static final double C = Math.cos(TAIL_ANGLE), S = Math.sin(TAIL_ANGLE);
    private static final int SIDES = 128;

    static final List<Vertex> BACK = createBack();
    static final List<Vertex> FRONT = createFront();

    private AtmosphericFlameMesh() {}

    private static List<Vertex> createBack() {
        List<Vertex> mesh = new ArrayList<>();
        // The wake grows with the rock, not with the distant dust tail.
        // Red outer plasma, orange body, hot yellow/white axial stream.
        wake(mesh, 6.4, 1.34, 0.24, 0.0, 1.0F, 0.09F, 0.025F, 0.42F, 8, 54);
        wake(mesh, 5.7, 1.06, 0.19, -0.08, 1.0F, 0.30F, 0.025F, 0.70F, 10, 54);
        wake(mesh, 4.8, 0.78, 0.10, 0.04, 1.0F, 0.65F, 0.075F, 0.84F, 10, 48);
        wake(mesh, 3.8, 0.43, -0.04, 0.0, 1.0F, 0.90F, 0.47F, 0.83F, 8, 42);
        wake(mesh, 2.9, 0.22, 0.04, 0.0, 1.0F, 0.98F, 0.82F, 0.78F, 6, 36);

        Random random = new Random(74082L);
        for (int i = 0; i < 15; i++) {
            // Start diverse flames on either side of the body; the plume
            // becomes turbulent farther downstream.
            double offset = (random.nextDouble() - 0.5) * 2.1;
            double length = 2.5 + random.nextDouble() * 3.8;
            double width = 0.055 + random.nextDouble() * 0.15;
            double bend = (random.nextDouble() - 0.5) * 1.1;
            boolean hot = i % 3 == 0;
            wake(mesh, length, width, bend, offset, 1.0F,
                    hot ? 0.86F : 0.43F, hot ? 0.43F : 0.055F,
                    0.25F + random.nextFloat() * 0.37F, 4, 34);
        }
        ring(mesh, false);
        return List.copyOf(mesh);
    }

    private static List<Vertex> createFront() {
        List<Vertex> mesh = new ArrayList<>();
        ring(mesh, true);
        return List.copyOf(mesh);
    }

    private static void wake(List<Vertex> mesh, double length, double width, double bend,
                             double offset, float r, float g, float b, float opacity,
                             int bands, int steps) {
        Vertex[][] grid = new Vertex[steps + 1][bands + 1];
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double along = 0.15 + t * length;
            // Wide root and expanding shoulders wrap around the rocky body.
            // Downstream plasma then tapers to a transparent end.
            double spread = (0.82 + 0.70 * Math.sin(Math.PI * t)) * Math.pow(1.0 - t, 0.63);
            double halfWidth = 0.008 + width * spread;
            double acrossCenter = offset * (0.72 + t * 0.48)
                    + bend * t * t + 0.08 * Math.sin(t * 12.0 + offset * 3.0) * t;
            double fade = opacity * Math.pow(1.0 - t, 0.72);
            for (int j = 0; j <= bands; j++) {
                double cross = 2.0 * j / bands - 1.0;
                double across = acrossCenter + cross * halfWidth;
                // Spatial ripples help prevent the wake appearing as a solid
                // cone. Fading all edges keeps overlapping ribbons smooth.
                double variation = 0.82 + 0.18 * Math.sin(along * 8.3 + across * 11.7 + offset * 7.3);
                float alpha = (float) (fade * Math.pow(Math.max(0.0, 1.0 - cross * cross), 1.5) * variation);
                grid[i][j] = alongTail(along, across, r, g, b, alpha,
                        (float) (0.12 + 0.88 * t), (float) (along * -7.0 + across * 3.0));
            }
        }
        for (int i = 0; i < steps; i++) {
            for (int j = 0; j < bands; j++) {
                quad(mesh, grid[i][j], grid[i + 1][j], grid[i + 1][j + 1], grid[i][j + 1]);
            }
        }
    }

    private static void ring(List<Vertex> mesh, boolean front) {
        // Radius offsets relative to the actual irregular rock silhouette.
        // Hot leading surface, broader red-orange translucent outer plasma.
        double[] offsets = front
                ? new double[]{-0.35, -0.19, -0.085, -0.012, 0.045}
                : new double[]{-0.12, 0.00, 0.055, 0.15, 0.34, 0.60, 1.0};
        float[][] colors = front
                ? new float[][]{{1,.22F,.02F,0},{1,.28F,.02F,.21F},{1,.53F,.05F,.38F},
                    {1,.90F,.44F,.66F},{1,.72F,.14F,0}}
                : new float[][]{{1,.65F,.12F,.88F},{1,.98F,.75F,.95F},
                    {1,.92F,.36F,.95F},{1,.58F,.035F,.84F},{1,.27F,.015F,.67F},
                    {.93F,.065F,.012F,.36F},{.78F,.035F,.01F,0}};
        Vertex[][] grid = new Vertex[offsets.length][SIDES];
        for (int side = 0; side < SIDES; side++) {
            double angle = Math.PI * 2.0 * side / SIDES;
            double outline = ProceduralNucleus.silhouetteRadius(angle);
            double trailing = (1.0 + Math.cos(angle - TAIL_ANGLE)) * 0.5;
            double leadingStrength = 0.64 + 0.36 * (1.0 - trailing);
            // The envelope is thin at the bow and fans out into the wake.
            double thickness = 0.49 + 0.41 * trailing
                    + 0.12 * Math.sin(angle * 9.0 + 1.1)
                    + 0.055 * Math.sin(angle * 19.0 - 0.4);
            for (int j = 0; j < offsets.length; j++) {
                double d = offsets[j];
                double radius = outline + (d > 0 && !front ? d * thickness : d);
                double variation = 0.88 + 0.12 * Math.sin(angle * 13.0 + j * 0.9);
                float[] color = colors[j];
                grid[j][side] = new Vertex((float) (radius * Math.cos(angle)),
                        (float) (radius * Math.sin(angle)), color[0], color[1], color[2],
                        (float) (color[3] * leadingStrength * variation),
                        (float) (!front ? Math.max(0.0, d) * 0.62 : 0.025),
                        (float) (angle * 5.0 + j * 0.95));
            }
        }
        for (int ring = 0; ring + 1 < offsets.length; ring++) {
            for (int side = 0; side < SIDES; side++) {
                int next = (side + 1) % SIDES;
                quad(mesh, grid[ring][side], grid[ring + 1][side],
                        grid[ring + 1][next], grid[ring][next]);
            }
        }
    }

    private static Vertex alongTail(double x, double y, float r, float g, float b, float alpha,
                                    float wobble, float phase) {
        return new Vertex((float) (x * C - y * S), (float) (x * S + y * C),
                r, g, b, alpha, wobble, phase);
    }

    private static void quad(List<Vertex> mesh, Vertex a, Vertex b, Vertex c, Vertex d) {
        mesh.add(a); mesh.add(b); mesh.add(c);
        mesh.add(a); mesh.add(c); mesh.add(d);
    }
}

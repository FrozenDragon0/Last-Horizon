package com.frozendragon.thelasthorizon.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Immutable, texture-free comet geometry in local sky-plane coordinates.
 * The mesh uses a painter's order: dust, ion streamers and coma.
 * The detailed nucleus is rendered separately as a generated image.
 * All geometry is generated once; no per-frame random numbers or mesh allocations.
 */
final class CometMesh {
    record Vertex(float x, float y, float red, float green, float blue, float alpha) {}

    private static final int TAIL_STEPS = 40;
    private static final int SIDES = 48;
    private static final double TAIL_ANGLE = Math.toRadians(28.0);

    // Separate layers let a distant comet retain a substantial visible tail
    // while the tiny head has an independent size and brightness.
    static final List<Vertex> TAIL_VERTICES = createTail();
    static final List<Vertex> COMA_VERTICES = createComa();

    private CometMesh() {}

    private static List<Vertex> createTail() {
        List<Vertex> mesh = new ArrayList<>();

        // Broad, slightly curved pale dust tail plus narrower blue ion tail.
        // Their lengths and curvatures are intentionally different.
        tail(mesh, 34.0, 5.6, 6.8, 0.0, 0.93F, 0.91F, 0.80F, 0.27F);
        tail(mesh, 31.0, 3.3, 5.5, 0.0, 1.00F, 0.98F, 0.89F, 0.48F);
        tail(mesh, 23.0, 1.55, 2.9, 0.0, 1.00F, 1.00F, 0.96F, 0.57F);
        tail(mesh, 49.0, 1.65, -4.4, 0.0, 0.36F, 0.72F, 1.00F, 0.38F);
        tail(mesh, 42.0, 0.74, -3.5, 0.0, 0.76F, 0.93F, 1.00F, 0.63F);

        // Individual filaments give the tail a wispy rather than solid look.
        Random random = new Random(6812L);
        for (int i = 0; i < 11; i++) {
            double offset = (random.nextDouble() - 0.5) * 3.4;
            double length = 19.0 + random.nextDouble() * 23.0;
            double curve = -3.4 + random.nextDouble() * 9.2;
            tail(mesh, length, 0.15 + random.nextDouble() * 0.28, curve, offset,
                    0.84F, 0.94F, 1.0F, 0.14F + random.nextFloat() * 0.16F);
        }

        return List.copyOf(mesh);
    }

    private static List<Vertex> createComa() {
        List<Vertex> mesh = new ArrayList<>();
        // A bright, compact condensation surrounded by softer cyan-white gas.
        glow(mesh, 7.8, 0.87, 0.34F, 0.67F, 1.00F, 0.25F);
        glow(mesh, 5.3, 0.91, 0.65F, 0.88F, 1.00F, 0.57F);
        glow(mesh, 3.55, 0.94, 0.93F, 0.98F, 1.00F, 0.92F);
        glow(mesh, 1.3, 0.97, 1.00F, 1.00F, 1.00F, 0.95F);
        return List.copyOf(mesh);
    }

    private static void tail(List<Vertex> mesh, double length, double width,
                             double bend, double offset, float r, float g, float b, float opacity) {
        // Additional across-tail bands distribute opacity smoothly from the
        // bright middle to transparent edges.
        final int bands = width < 0.55 ? 4 : 8;
        final int steps = width < 0.55 ? 24 : TAIL_STEPS;
        Vertex[][] grid = new Vertex[steps + 1][bands + 1];
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            // All ribbons originate at the same point, so the plume and
            // tiny coma never separate as the head shrinks.
            double distance = length * t;
            double halfWidth = 0.12 + width * Math.pow(t, 0.76);
            double centerY = offset * Math.pow(t, 0.9) + bend * t * t;
            float fade = (float) (opacity * Math.pow(1.0 - t, 0.95));
            for (int j = 0; j <= bands; j++) {
                double lateral = 2.0 * j / bands - 1.0;
                double across = centerY + halfWidth * lateral;
                float alpha = fade * (float) Math.pow(Math.max(0, 1.0 - lateral * lateral), 1.8);
                grid[i][j] = alongTail(distance, across, r, g, b, alpha);
            }
        }
        for (int i = 0; i < steps; i++) {
            for (int j = 0; j < bands; j++) {
                quad(mesh, grid[i][j], grid[i + 1][j], grid[i + 1][j + 1], grid[i][j + 1]);
            }
        }
    }

    private static Vertex alongTail(double x, double y, float r, float g, float b, float a) {
        double c = Math.cos(TAIL_ANGLE);
        double s = Math.sin(TAIL_ANGLE);
        return new Vertex((float) (x * c - y * s), (float) (x * s + y * c), r, g, b, a);
    }

    private static void glow(List<Vertex> mesh, double radius, double aspect,
                             float r, float g, float b, float opacity) {
        final int rings = 8;
        Vertex[][] grid = new Vertex[rings + 1][SIDES];
        for (int ring = 0; ring <= rings; ring++) {
            double t = (double) ring / rings;
            float alpha = (float) (opacity * Math.pow(1.0 - t * t, 2.0));
            for (int side = 0; side < SIDES; side++) {
                double angle = 2.0 * Math.PI * side / SIDES;
                grid[ring][side] = new Vertex((float) (Math.cos(angle) * radius * t),
                        (float) (Math.sin(angle) * radius * t * aspect), r, g, b, alpha);
            }
        }
        for (int side = 0; side < SIDES; side++) {
            int next = (side + 1) % SIDES;
            triangle(mesh, grid[0][side], grid[1][side], grid[1][next]);
            for (int ring = 1; ring < rings; ring++) {
                quad(mesh, grid[ring][side], grid[ring + 1][side],
                        grid[ring + 1][next], grid[ring][next]);
            }
        }
    }

    private static void quad(List<Vertex> mesh, Vertex a, Vertex b, Vertex c, Vertex d) {
        triangle(mesh, a, b, c);
        triangle(mesh, a, c, d);
    }

    private static void triangle(List<Vertex> mesh, Vertex a, Vertex b, Vertex c) {
        mesh.add(a);
        mesh.add(b);
        mesh.add(c);
    }
}

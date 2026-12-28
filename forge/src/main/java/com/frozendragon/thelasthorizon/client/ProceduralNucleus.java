package com.frozendragon.thelasthorizon.client;

import java.util.Random;

/**
 * A deterministic albedo/relief rendering of an irregular comet nucleus.
 * Produces a transparent ARGB image entirely in Java, independently of Minecraft.
 * No texture files, UV seams, or visible triangle shading are needed.
 */
final class ProceduralNucleus {
    static final int SIZE = 768;
    static final float HALF_EXTENT = 2.85F;
    static final double NOMINAL_RADIUS = 2.35;
    private static final double FILL = NOMINAL_RADIUS / HALF_EXTENT;

    private static final Crater[] CRATERS = createCraters();
    private ProceduralNucleus() {}

    static int[] generate() {
        int count = SIZE * SIZE;
        float[] depth = new float[count];
        float[] density = new float[count];
        float[] obscuration = new float[count];
        float[] coverage = new float[count];
        int[] pixels = new int[count];

        // Build a height field and albedo before calculating lighting. This
        // allows actual slope-based shadows/highlights on craters and ridges.
        for (int py = 0; py < SIZE; py++) {
            double y = (1.0 - 2.0 * (py + 0.5) / SIZE) / FILL;
            for (int px = 0; px < SIZE; px++) {
                double x = (2.0 * (px + 0.5) / SIZE - 1.0) / FILL;
                int index = py * SIZE + px;

                // A slightly elongated, tilted, asymmetrical silhouette.
                double sx = (0.9659 * x - 0.2588 * y) / 1.04;
                double sy = (0.2588 * x + 0.9659 * y) / 0.88;
                double radial = Math.hypot(sx, sy) / boundary(Math.atan2(sy, sx));
                double alpha = clamp((1.0 - radial) * SIZE * FILL * 0.5 + 0.5);
                if (alpha <= 0) {
                    // Color the transparent padding a neutral rock shade so
                    // bilinear sampling doesn't introduce black edge fringes.
                    pixels[index] = 0x005B5957;
                    continue;
                }
                coverage[index] = (float) alpha;

                double z = Math.sqrt(Math.max(0.0, 1.0 - radial * radial));
                double edge = smoothstep(0.0, 0.29, z);
                double warpX = x + 0.08 * noise(x * 3.3 + 19.7, y * 3.3 - 32.1, 87);
                double warpY = y + 0.08 * noise(x * 3.3 - 89.1, y * 3.3 + 23.2, 161);
                double low = noise(warpX * 3.8, warpY * 3.8, 15);
                double mid = noise(warpX * 10.7, warpY * 10.7, 47);
                double high = noise(warpX * 29.0, warpY * 29.0, 83);
                double fine = noise(x * 81.0, y * 81.0, 109);
                double grit = noise(x * 173.0, y * 173.0, 193);
                double ridge = 1.0 - Math.abs(noise(warpX * 7.3, warpY * 12.1, 223));

                double surface = z * (1.0 + low * 0.13)
                        + edge * (0.10 * low + 0.038 * mid + 0.012 * high
                        + 0.0045 * fine + 0.0012 * grit + 0.019 * ridge);
                double shadow = 0;
                double ejecta = 0;

                for (Crater crater : CRATERS) {
                    double dx = x - crater.x;
                    double dy = y - crater.y;
                    if (Math.abs(dx) > crater.bounds || Math.abs(dy) > crater.bounds) {
                        continue;
                    }
                    double cx = (crater.cos * dx + crater.sin * dy) / crater.radius;
                    double cy = (-crater.sin * dx + crater.cos * dy) / (crater.radius * crater.aspect);
                    double d = Math.sqrt(cx * cx + cy * cy);
                    if (d > 1.40) continue;
                    // Break perfect circular rims into eroded irregular pits.
                    d *= 1.0 + 0.11 * noise(x * 19.0, y * 19.0, crater.seed);
                    double inside = Math.max(0.0, 1.0 - d * d);
                    double bowl = inside * inside;
                    double rim = Math.max(0.0, 1.0 - Math.abs(d - 0.97) / 0.24);
                    rim *= rim;
                    surface += edge * crater.depth * (0.30 * rim - bowl);
                    shadow += bowl * (crater.depth / crater.radius) * 0.28;
                    ejecta += rim * 0.035;
                }

                depth[index] = (float) surface;
                // Uneven, dusty stone: patches, fractures, and fine grains.
                double albedo = 0.63 + 0.14 * low + 0.10 * mid
                        + 0.065 * high + 0.045 * fine + 0.032 * grit
                        + 0.040 * ridge + ejecta;
                density[index] = (float) clamp(albedo);
                obscuration[index] = (float) Math.min(0.32, shadow);
            }
        }

        double pixelStep = 2.0 / (SIZE * FILL);
        double lx = -0.62, ly = 0.48, lz = 0.62;
        double lightNorm = Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= lightNorm;
        ly /= lightNorm;
        lz /= lightNorm;
        for (int py = 0; py < SIZE; py++) {
            for (int px = 0; px < SIZE; px++) {
                int i = py * SIZE + px;
                if (coverage[i] <= 0) continue;
                // Central differences on the generated relief. Outside the
                // silhouette, use a steep inward-directed edge slope.
                double center = depth[i];
                double left = sampleDepth(depth, coverage, px - 1, py, center);
                double right = sampleDepth(depth, coverage, px + 1, py, center);
                double top = sampleDepth(depth, coverage, px, py - 1, center);
                double bottom = sampleDepth(depth, coverage, px, py + 1, center);
                double nx = (left - right) / (2.0 * pixelStep);
                double ny = (bottom - top) / (2.0 * pixelStep);
                double norm = Math.sqrt(nx * nx + ny * ny + 1.0);
                double diffuse = Math.max(0, (nx * lx + ny * ly + lz) / norm);
                // The nucleus is dark, dusty material, not shiny metal.
                double light = (0.24 + 0.76 * diffuse) * (1.0 - obscuration[i]);
                double shade = density[i] * light;
                int red = channel(shade * (0.94 + 0.12 * diffuse) + 0.024);
                int green = channel(shade * (0.95 + 0.055 * diffuse) + 0.026);
                int blue = channel(shade * (1.04 - 0.035 * diffuse) + 0.032);
                int alpha = channel(coverage[i]);
                pixels[i] = alpha << 24 | red << 16 | green << 8 | blue;
            }
        }
        return pixels;
    }

    /** Scorching fissures and hot ablation patches on the parent comet.
     * This is a separate emissive overlay: debris keeps its original texture. */
    static int[] generateHeat(){
        int[] out=new int[SIZE*SIZE];
        for(int py=0;py<SIZE;py++)for(int px=0;px<SIZE;px++){
            double x=(2*(px+.5)/SIZE-1)/FILL,y=(1-2*(py+.5)/SIZE)/FILL;
            double a=Math.atan2(y,x),r=Math.hypot(x,y),outline=silhouetteRadius(a);
            if(r>=outline)continue;
            double coverage=clamp((outline-r)*SIZE*FILL*.5);
            double leading=.5-.5*Math.cos(a-CometPlasmaField.TAIL_ANGLE);
            double wx=x+.07*noise(x*5+17,y*5,312),wy=y+.07*noise(x*5,y*5+22,316);
            double seams=Math.abs(noise(wx*7.5,wy*7.5,391)+.20*noise(wx*29,wy*29,421));
            double hot=1-smoothstep(.014,.056,seams);
            double glow=Math.exp(-seams*32);
            double patch=smoothstep(.28,.66,noise(x*8+2,y*8-8,644));
            double rim=smoothstep(.68,.99,r/outline)*(.26+.74*leading);
            double density=coverage*clamp(.56*rim*patch+.61*hot*(.32+.68*leading)+.18*glow);
            double temperature=clamp(.39+.56*hot+.16*patch);
            out[py*SIZE+px]=channel(density)<<24|255<<16|channel(.12+.76*temperature*temperature)<<8|channel(.025+.46*Math.pow(temperature,4));
        }
        return out;
    }

    /**
     * Silhouette radius in units of NOMINAL_RADIUS, in unrotated sky
     * coordinates. Atmospheric plasma follows the identical rock outline.
     */
    static double silhouetteRadius(double angle) {
        double x = Math.cos(angle), y = Math.sin(angle);
        double sx = (0.9659 * x - 0.2588 * y) / 1.04;
        double sy = (0.2588 * x + 0.9659 * y) / 0.88;
        return boundary(Math.atan2(sy, sx)) / Math.hypot(sx, sy);
    }

    private static double boundary(double angle) {
        return 1.0 + 0.095 * Math.sin(3 * angle + 0.8)
                + 0.065 * Math.cos(5 * angle - 1.1)
                + 0.027 * Math.sin(9 * angle + 1.4)
                + 0.014 * Math.cos(17 * angle + 0.8)
                + 0.007 * Math.sin(29 * angle - 0.6);
    }

    private static double sampleDepth(float[] depth, float[] coverage, int x, int y, double fallback) {
        if (x < 0 || y < 0 || x >= SIZE || y >= SIZE) return Math.max(0, fallback - 0.035);
        int i = y * SIZE + x;
        return coverage[i] > 0 ? depth[i] : Math.max(0, fallback - 0.035);
    }

    private static Crater[] createCraters() {
        Random random = new Random(482018L);
        Crater[] result = new Crater[42];
        // Deliberate large cavities plus a deterministic assortment of pits.
        result[0] = crater(-0.37, 0.26, 0.245, 0.093, 0.78, 0.42, 1401);
        result[1] = crater(0.35, -0.12, 0.205, 0.082, 0.83, -0.6, 1402);
        result[2] = crater(0.10, 0.49, 0.16, 0.062, 0.70, 1.05, 1403);
        result[3] = crater(-0.23, -0.46, 0.17, 0.065, 0.90, -0.32, 1404);
        for (int i = 4; i < result.length; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double distance = 0.77 * Math.sqrt(random.nextDouble());
            double radius = i < 12
                    ? 0.07 + random.nextDouble() * 0.095
                    : 0.019 + random.nextDouble() * 0.057;
            result[i] = crater(Math.cos(angle) * distance, Math.sin(angle) * distance * 0.85,
                    radius, radius * (0.25 + random.nextDouble() * 0.25),
                    0.65 + random.nextDouble() * 0.35,
                    random.nextDouble() * Math.PI, 2000 + i);
        }
        return result;
    }

    private record Crater(double x, double y, double radius, double depth, double aspect,
                          double cos, double sin, double bounds, int seed) {}

    private static Crater crater(double x, double y, double radius, double depth,
                                 double aspect, double angle, int seed) {
        return new Crater(x, y, radius, depth, aspect, Math.cos(angle), Math.sin(angle),
                radius * 1.42, seed);
    }

    // Deterministic smooth lattice noise; the layers above combine multiple
    // independently seeded scales without any per-pixel random allocation.
    private static double noise(double x, double y, int seed) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        double tx = x - ix, ty = y - iy;
        tx = tx * tx * (3.0 - 2.0 * tx);
        ty = ty * ty * (3.0 - 2.0 * ty);
        double a = lerp(hash(ix, iy, seed), hash(ix + 1, iy, seed), tx);
        double b = lerp(hash(ix, iy + 1, seed), hash(ix + 1, iy + 1, seed), tx);
        return lerp(a, b, ty);
    }

    private static double hash(int x, int y, int seed) {
        int h = x * 0x1f123bb5 ^ y * 0x5f356495 ^ seed * 0x6c8e9cf5;
        h ^= h >>> 16;
        h *= 0x7feb352d;
        h ^= h >>> 15;
        h *= 0x846ca68b;
        h ^= h >>> 16;
        return (h & 0x7fffffff) / (double) 0x7fffffff * 2.0 - 1.0;
    }
    private static double lerp(double a, double b, double x) { return a + (b - a) * x; }
    private static double clamp(double value) { return Math.max(0.0, Math.min(1.0, value)); }
    private static double smoothstep(double a, double b, double value) {
        double t = clamp((value - a) / (b - a));
        return t * t * (3.0 - 2.0 * t);
    }
    private static int channel(double value) { return (int) Math.round(clamp(value) * 255.0); }
}

package com.frozendragon.thelasthorizon.apocalypse;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** Bounded search around a known position; only destination chunks needed
 * for the actual teleport are generated. Never put players on Nether roof,
 * in fluids, inside blocks, or directly on hazardous floors. */
public final class SafeEndArrival {
    private static final int[] RADII = {0, 4, 8, 16};
    private SafeEndArrival() {}

    public static Optional<Vec3> find(ServerLevel level, BlockPos preferred) {
        BlockPos origin = level.getWorldBorder().isWithinBounds(preferred) ? preferred : level.getSharedSpawnPos();
        if (!level.getWorldBorder().isWithinBounds(origin)) {
            origin = BlockPos.containing(level.getWorldBorder().getCenterX(), origin.getY(), level.getWorldBorder().getCenterZ());
        }
        int low = level.getMinBuildHeight() + 1;
        int high = Math.min(level.getMaxBuildHeight(), level.getMinBuildHeight() + level.dimensionType().logicalHeight()) - 2;
        if (high < low) return Optional.empty();
        int start = Math.max(low, Math.min(high, origin.getY()));
        // Prefer the player's recorded vicinity, then nearby columns.
        for (int radius : RADII) {
            for (int dx = -radius; dx <= radius; dx += Math.max(1, radius)) {
                for (int dz = -radius; dz <= radius; dz += Math.max(1, radius)) {
                    if (radius > 0 && Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                    int x = origin.getX() + dx, z = origin.getZ() + dz;
                    if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, start, z))) continue;
                    for (int off = 0; off <= high - low; off++) {
                        int above = start + off, below = start - off;
                        if (above <= high) {
                            BlockPos pos = new BlockPos(x, above, z);
                            if (safe(level, pos)) return Optional.of(Vec3.atBottomCenterOf(pos));
                        }
                        if (off > 0 && below >= low) {
                            BlockPos pos = new BlockPos(x, below, z);
                            if (safe(level, pos)) return Optional.of(Vec3.atBottomCenterOf(pos));
                        }
                    }
                }
            }
        }
        // In the Nether, an open-air 3x3 platform is a last resort for a vast
        // lava sea. Place only into air, never delete terrain or player blocks.
        if (Level.NETHER.equals(level.dimension())) {
            for (int radius : RADII) {
                for (int dx = -radius; dx <= radius; dx += Math.max(1, radius)) {
                    for (int dz = -radius; dz <= radius; dz += Math.max(1, radius)) {
                        if (radius > 0 && Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                        for (int off = 0; off <= high - low; off++) {
                            for (int sign : new int[]{1, -1}) {
                                if (off == 0 && sign == -1) continue;
                                int y = start + off * sign;
                                if (y < low || y > high) continue;
                                BlockPos feet = new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
                                if (openPlatform(level, feet)) {
                                    for (int px = -1; px <= 1; px++) for (int pz = -1; pz <= 1; pz++)
                                        level.setBlock(feet.offset(px, -1, pz), Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
                                    if (safe(level, feet)) return Optional.of(Vec3.atBottomCenterOf(feet));
                                }
                            }
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static boolean safe(ServerLevel level, BlockPos feet) {
        if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()) return false;
        BlockPos below = feet.below();
        var floor = level.getBlockState(below);
        if (!floor.getFluidState().isEmpty() || !floor.isFaceSturdy(level, below, Direction.UP)
                || floor.is(Blocks.MAGMA_BLOCK) || floor.is(Blocks.CACTUS)
                || floor.is(Blocks.CAMPFIRE) || floor.is(Blocks.SOUL_CAMPFIRE)) return false;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (!level.getFluidState(feet.relative(direction)).isEmpty()
                    || !level.getFluidState(feet.above().relative(direction)).isEmpty()) return false;
        }
        return true;
    }

    private static boolean openPlatform(ServerLevel level, BlockPos feet) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            for (int y = -1; y <= 1; y++) {
                BlockPos pos = feet.offset(x,y,z);
                if (!level.getWorldBorder().isWithinBounds(pos) || !level.getBlockState(pos).isAir()) return false;
            }
        }
        return true;
    }
}

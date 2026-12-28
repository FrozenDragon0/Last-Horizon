package com.frozendragon.thelasthorizon.apocalypse;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumSet;
import java.util.Arrays;

/** Low-level palette replacement only: no block destruction, neighbor updates,
 * drops, explosions or calls to Level.setBlock. Biome palettes stay intact. */
public final class ExtinctTerrainSections {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();
    private static final ResourceLocation BEDROCK_RANDOM = new ResourceLocation("minecraft", "bedrock_floor");
    private static final int BEDROCK_DEPTH = 5;
    private ExtinctTerrainSections() {}

    private static LevelChunkSection emptyLike(LevelChunkSection old) {
        return new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,
                AIR, PalettedContainer.Strategy.SECTION_STATES), old.getBiomes());
    }

    /** Preserve the original positions of all bedrock, including above the
     * bottom section. Most sections are replaced without visiting any cells. */
    public static boolean preserveBedrock(ChunkAccess chunk) {
        boolean changed = false;
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection old = sections[i];
            if (old.hasOnlyAir() || !old.maybeHas(state -> !state.isAir() && !state.is(Blocks.BEDROCK))) continue;
            LevelChunkSection clean = emptyLike(old);
            if (old.maybeHas(state -> state.is(Blocks.BEDROCK))) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            if (old.getBlockState(x, y, z).is(Blocks.BEDROCK)) {
                                clean.setBlockState(x, y, z, BEDROCK);
                            }
                        }
                    }
                }
            }
            sections[i] = clean;
            changed = true;
        }
        return changed;
    }

    /** Reproduce the vanilla Overworld's bottom five-block vertical gradient.
     * Use the same named positional random factory as vanilla surface rules,
     * so results are stable across chunk order, save/reload and worker threads. */
    public static boolean jaggedBedrock(ChunkAccess chunk, RandomState randomState) {
        PositionalRandomFactory random = randomState.getOrCreateRandomFactory(BEDROCK_RANDOM);
        LevelChunkSection[] sections = chunk.getSections();
        int minY = chunk.getMinBuildHeight();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        int first = chunk.getSectionIndex(minY);
        int last = chunk.getSectionIndex(Math.min(chunk.getMaxBuildHeight() - 1, minY + BEDROCK_DEPTH - 1));
        boolean changed = false;
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection old = sections[i];
            if (i < first || i > last) {
                if (!old.hasOnlyAir()) {
                    sections[i] = emptyLike(old);
                    changed = true;
                }
                continue;
            }
            // Section-aligned world Y, also correct when a custom dimension
            // has a minimum not aligned with a sixteen-block section.
            int sectionY = (chunk.getMinSection() + i) * 16;
            LevelChunkSection clean = emptyLike(old);
            boolean same = true;
            for (int y = 0; y < 16; y++) {
                int worldY = sectionY + y;
                int depth = worldY - minY;
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        boolean bedrock = worldY < chunk.getMaxBuildHeight()
                                && bedrockAt(random, minX + x, worldY, minZ + z, depth);
                        if (bedrock) clean.setBlockState(x, y, z, BEDROCK);
                        BlockState existing = old.getBlockState(x, y, z);
                        if (bedrock ? !existing.is(Blocks.BEDROCK) : !existing.isAir()) same = false;
                    }
                }
            }
            if (!same) {
                sections[i] = clean;
                changed = true;
            }
        }
        return changed;
    }

    private static boolean bedrockAt(PositionalRandomFactory random, int x, int y, int z, int depth) {
        if (depth < 0 || depth >= BEDROCK_DEPTH) return false;
        if (depth == 0) return true;
        // Vanilla uses 100%, 80%, 60%, 40%, 20%, then zero above.
        double chance = 1.0 - depth / (double) BEDROCK_DEPTH;
        return random.at(x, y, z).nextFloat() < chance;
    }

    /** Clear old values even for columns where absolutely nothing remains. */
    public static void rebuildHeightmaps(ChunkAccess chunk) {
        EnumSet<Heightmap.Types> types = EnumSet.allOf(Heightmap.Types.class);
        for (Heightmap.Types type : types) {
            chunk.setHeightmap(type, new Heightmap(chunk, type).getRawData());
        }
        Heightmap.primeHeightmaps(chunk, types);
        Arrays.fill(chunk.getPostProcessing(), null);
        chunk.setUnsaved(true);
    }
}

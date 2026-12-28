package com.frozendragon.thelasthorizon.apocalypse;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Only visit cells in sections whose palettes may contain a declared
 * return portal. No POI search radius, world access or chunk generation. */
public final class PortalChunkScanner {
    private PortalChunkScanner() {}

    public static List<BlockPos> find(LevelChunk chunk, Set<Block> returnBlocks) {
        if (returnBlocks.isEmpty()) return List.of();
        List<BlockPos> result = new ArrayList<>();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section.hasOnlyAir() || !section.maybeHas(state -> returnBlocks.contains(state.getBlock()))) continue;
            int baseY = (chunk.getMinSection() + i) * 16;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (returnBlocks.contains(section.getBlockState(x, y, z).getBlock())) {
                            result.add(new BlockPos(baseX + x, baseY + y, baseZ + z));
                        }
                    }
                }
            }
        }
        return result;
    }
}

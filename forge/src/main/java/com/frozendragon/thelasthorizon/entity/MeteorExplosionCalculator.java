package com.frozendragon.thelasthorizon.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.Optional;

/** Only explosive meteors use this calculator. Ordinary blasts are unchanged. */
final class MeteorExplosionCalculator extends ExplosionDamageCalculator {
    static final MeteorExplosionCalculator INSTANCE = new MeteorExplosionCalculator();

    private MeteorExplosionCalculator() {}

    @Override
    public Optional<Float> getBlockExplosionResistance(Explosion explosion, BlockGetter level, BlockPos pos,
                                                      BlockState state, FluidState fluid) {
        if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN)) {
            return Optional.of(4.0F);
        }
        if (state.is(Blocks.WATER) || state.is(Blocks.BUBBLE_COLUMN)) {
            // Water provides much less resistance against a meteor impact.
            // Leave removal to vanilla's normal explosion block processing.
            return Optional.of(.25F);
        }
        if (fluid.is(FluidTags.WATER)) {
            // Waterlogged blocks keep their own blast resistance, just not
            // water's additional protection. Bedrock and other resistant
            // blocks still use their usual resistance.
            return super.getBlockExplosionResistance(explosion, level, pos, state,
                    Fluids.EMPTY.defaultFluidState());
        }
        return super.getBlockExplosionResistance(explosion, level, pos, state, fluid);
    }
}

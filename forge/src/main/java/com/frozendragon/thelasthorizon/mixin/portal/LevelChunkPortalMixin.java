package com.frozendragon.thelasthorizon.mixin.portal;

import com.frozendragon.thelasthorizon.apocalypse.PortalExtinction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevent recreation of a known Overworld-bound portal after extinction,
 * including portal creation paths that do not fire PortalSpawnEvent. */
@Mixin(LevelChunk.class)
public abstract class LevelChunkPortalMixin {
    @Inject(method = "setBlockState", at = @At("HEAD"), cancellable = true)
    private void thelasthorizon$rejectReturnPortal(BlockPos pos, BlockState state, boolean moving,
                                                    CallbackInfoReturnable<BlockState> cir) {
        LevelChunk chunk = (LevelChunk)(Object)this;
        if (PortalExtinction.rejectsPlacement(chunk.getLevel(), state)) cir.setReturnValue(null);
    }
}

package com.frozendragon.thelasthorizon.mixin.portal;

import com.frozendragon.thelasthorizon.apocalypse.EndExitEvents;
import com.frozendragon.thelasthorizon.apocalypse.PortalExtinction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EndPortalBlock.class)
public abstract class EndPortalBlockMixin {
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void thelasthorizon$redirectExit(BlockState state, Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        if (!(level instanceof ServerLevel serverLevel) || !Level.END.equals(level.dimension())
                || !PortalExtinction.isSealed(serverLevel)) return;
        if (!(entity instanceof ServerPlayer player)) return; // existing travel gate covers other entities
        ci.cancel();
        if (!player.isAlive() || player.isPassenger() || player.isVehicle() || !player.canChangeDimensions()) return;
        if (Shapes.joinIsNotEmpty(Shapes.create(player.getBoundingBox().move(-pos.getX(), -pos.getY(), -pos.getZ())),
                state.getShape(level, pos), BooleanOp.AND)) {
            EndExitEvents.leaveEnd(player);
        }
    }
}

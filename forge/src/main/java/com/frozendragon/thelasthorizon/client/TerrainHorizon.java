package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.apocalypse.CometSkyLayout;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.function.DoubleFunction;

/**
 * A camera-dependent visual horizon estimate. Reads only already-loaded
 * client heightmaps near the render boundary. Missing data falls back to
 * sea level; no chunk requests, generation or forced tickets are possible.
 */
final class TerrainHorizon implements DoubleFunction<CometSkyLayout.Target> {
    private final ClientLevel level;
    private final Vec3 camera;
    private final int renderDistance;

    TerrainHorizon(ClientLevel level, Vec3 camera, int renderDistance) {
        this.level = level;
        this.camera = camera;
        this.renderDistance = Math.max(2, renderDistance);
    }

    @Override
    public CometSkyLayout.Target apply(double nominalX) {
        double bearing = CometSkyLayout.bearing(nominalX);
        double dx=Math.sin(bearing), dz=-Math.cos(bearing);
        double rx=-dz, rz=dx;
        // The loaded chunk frontier extends somewhat farther along the
        // diagonal. Sample only the distant band; nearby hills should
        // naturally occlude the effect, not become its artificial origin.
        double base=Math.max(24.0, renderDistance*16.0-8.0);
        double far=Math.min(base*1.28,base/Math.max(Math.abs(dx),Math.abs(dz)));
        double slopeSum=0,weightSum=0;
        for(int ring=0;ring<4;ring++){
            double distance=far*(1.0-ring*.085);
            double offset=Math.max(3.0,distance*.027);
            for(int side=-1;side<=1;side++){
                int x=(int)Math.floor(camera.x + dx*distance + rx*side*offset);
                int z=(int)Math.floor(camera.z + dz*distance + rz*side*offset);
                LevelChunk chunk=level.getChunkSource().getChunk(x>>4,z>>4,ChunkStatus.FULL,false);
                if(chunk==null || !chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)) continue;
                int surface=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x&15,z&15)+1;
                // A weighted mean of the far loaded terrain avoids jumping
                // to each individual tree on the distant silhouette.
                double weight=(4-ring)*(side==0?2.0:1.0);
                slopeSum+=(surface-camera.y)/Math.hypot(distance,side*offset)*weight;
                weightSum+=weight;
            }
        }
        double slope=weightSum>0 ? slopeSum/weightSum : (level.getSeaLevel()-camera.y)/base;
        // Preserve bearing and use the same adjusted endpoint for the
        // fragment and its eventual glow.
        return CometSkyLayout.terrainTarget(nominalX,slope*far,far);
    }
}

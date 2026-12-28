package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.ApocalypseClock;
import com.frozendragon.thelasthorizon.apocalypse.CometAppearance;
import com.frozendragon.thelasthorizon.apocalypse.CometSkyLayout;
import com.frozendragon.thelasthorizon.apocalypse.FragmentSchedule;
import com.frozendragon.thelasthorizon.config.ApocalypseConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Adds a celestial, camera-relative comet after the vanilla sky.
 * No entity, chunk tickets, external texture assets or mixins are needed.
 */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CometSkyRenderer {
    // North-west sky, 38 degrees above the horizon.
    private static final double AZIMUTH_DEGREES = CometSkyLayout.AZIMUTH_DEGREES; // 0 = north, 90 = east
    private static final double ELEVATION_DEGREES = CometSkyLayout.ELEVATION_DEGREES;
    private static final double SKY_DISTANCE = CometSkyLayout.SKY_DISTANCE;

    private static final Vec3 DIRECTION = direction(AZIMUTH_DEGREES, ELEVATION_DEGREES);
    private static final Vec3 RIGHT = DIRECTION.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
    private static final Vec3 UP = RIGHT.cross(DIRECTION).normalize();
    private static final Vec3 CENTER = DIRECTION.scale(SKY_DISTANCE);

    private CometSkyRenderer() {}

    @SubscribeEvent
    public static void onRenderSky(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !Level.OVERWORLD.equals(level.dimension()) || ImpactClientState.extinct()) {
            return;
        }
        if (event.getCamera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        if (event.getCamera().getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) {
            return;
        }

        float partialTick = event.getPartialTick();
        float visibility = 1.0F - level.getRainLevel(partialTick) * 0.92F;
        if(ImpactClientState.impacting())visibility=Math.max(.92F,visibility);
        float darkness = Math.min(1.0F, 2.0F * level.getStarBrightness(partialTick));
        // Vanilla synchronizes the world's dayTime to this client. Do not
        // integrate render ticks or partial ticks into the apocalypse clock:
        // mods changing the actual day clock must also change the approach.
        long dayTime = level.getDayTime();
        int extinctionDay = ApocalypseConfig.extinctionDay();
        double progress = ImpactClientState.impacting() ? 1 : ApocalypseClock.progress(dayTime, extinctionDay);
        float collisionScale = ImpactClientState.cometScale(partialTick);
        FragmentSchedule.Scene scene = ImpactClientState.impacting()
                ? new FragmentSchedule.Scene(List.of(), List.of())
                : FragmentSchedule.scene(dayTime, extinctionDay,new TerrainHorizon(level,event.getCamera().getPosition(),
                        Minecraft.getInstance().options.getEffectiveRenderDistance()));
        List<FragmentSchedule.Fragment> fragments = scene.fragments();
        float impactVisibility = 0.25F + 0.75F * visibility;
        CometAppearance appearance = CometAppearance.at(progress);
        float opacity = (appearance.daylightOpacity()
                + (1.0F - appearance.daylightOpacity()) * darkness) * visibility;
        float nucleusOpacity = appearance.nucleusOpacity() * visibility;
        float heat = CometAppearance.atmosphericHeat(progress);
        float plasmaOpacity = heat * (0.28F + 0.72F * visibility);
        // Animation is cosmetic only; heat and growth remain tied to dayTime.
        // Bound time to avoid lost floating point precision in long-lived worlds.
        double phase=(level.getGameTime()+(double)partialTick)/20;
        var impact=ImpactClientState.impactVisual(partialTick);
        if (opacity <= 0.01F && plasmaOpacity <= 0.01F
                && !HorizonImpactRenderer.hasGlows(scene.impacts(), impactVisibility)) {
            return;
        }

        // AFTER_SKY supplies the camera-oriented pose before terrain renders.
        // Coordinates are relative to the camera, so moving around the world
        // does not introduce parallax or allow the player to reach the comet.
        Matrix4f pose = event.getPoseStack().last().pose();
        float oldFogStart=RenderSystem.getShaderFogStart(),oldFogEnd=RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1000000F);RenderSystem.setShaderFogEnd(1000001F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        int previousTexture = RenderSystem.getShaderTexture(0);

        try {
            BufferBuilder buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

            // Horizon effects are drawn behind both the comet and terrain.
            if (HorizonImpactRenderer.hasGlows(scene.impacts(), impactVisibility)) {
                HorizonImpactRenderer.append(buffer, pose, CENTER, RIGHT, UP, SKY_DISTANCE,
                        scene.impacts(), impactVisibility);
            }

            // The distant blue-white tail becomes subordinate to the fiery
            // wake as the comet enters the atmosphere.
            append(buffer, pose, CometMesh.TAIL_VERTICES,
                    collisionScale * appearance.tailScale() * (1.0F + 0.35F * heat), opacity * (1.0F - 0.68F * heat),phase,true);
            append(buffer, pose, CometMesh.COMA_VERTICES, collisionScale * appearance.comaScale(),
                    opacity * (1.0F - 0.82F * heat),phase,false);

            if (plasmaOpacity > 0.001F) {
                appendWake(buffer,pose,collisionScale*appearance.nucleusScale(),plasmaOpacity,phase);
                appendBow(buffer,pose,collisionScale*appearance.nucleusScale(),plasmaOpacity,phase,false);
            }
            BufferUploader.drawWithShader(buffer.end());

            if (nucleusOpacity > 0.01F) {
                drawNucleus(buffer, pose, collisionScale * appearance.nucleusScale(), nucleusOpacity, false,phase);
                if(heat>.001F)drawNucleus(buffer,pose,collisionScale*appearance.nucleusScale(),plasmaOpacity,true,phase);
            }

            if (plasmaOpacity > 0.001F) {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                appendBow(buffer,pose,collisionScale*appearance.nucleusScale(),plasmaOpacity,phase,true);
                BufferUploader.drawWithShader(buffer.end());
            }

            // Short-lived luminous meteors are drawn after the parent.
            if (FragmentSkyRenderer.hasLights(fragments, visibility)) {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                FragmentSkyRenderer.appendLights(buffer, pose, CENTER, RIGHT, UP, SKY_DISTANCE,
                        fragments, visibility);
                BufferUploader.drawWithShader(buffer.end());
            }
            if(ImpactClientState.impacting()&&(impact.fireball()>0||impact.waveAlpha()>0)){
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                buffer.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
                ImpactSkyEffects.append(buffer,pose,CENTER,RIGHT,UP,SKY_DISTANCE,impact,phase);
                BufferUploader.drawWithShader(buffer.end());
            }
        } finally {
            RenderSystem.setShaderFogStart(oldFogStart);RenderSystem.setShaderFogEnd(oldFogEnd);
            // Restore the vanilla sky-to-terrain render state.
            RenderSystem.setShaderTexture(0, previousTexture);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void append(BufferBuilder buffer, Matrix4f pose,
                               List<CometMesh.Vertex> vertices, float scale, float opacity,double seconds,boolean tail) {
        for (CometMesh.Vertex vertex : vertices) {
            double x = vertex.x() * scale;
            double y = vertex.y() * scale;
            // Project each layer onto the same celestial sphere.
            double px = CENTER.x + RIGHT.x * x + UP.x * y;
            double py = CENTER.y + RIGHT.y * x + UP.y * y;
            double pz = CENTER.z + RIGHT.z * x + UP.z * y;
            double normalization = SKY_DISTANCE / Math.sqrt(px * px + py * py + pz * pz);
            float drift=tail?(float)(.88+.12*Math.sin(vertex.x()*.46+vertex.y()*.17-seconds*1.45)):1;
            buffer.vertex(pose, (float) (px * normalization), (float) (py * normalization),
                            (float) (pz * normalization))
                    .color(vertex.red(), vertex.green(), vertex.blue(), vertex.alpha() * opacity*drift)
                    .endVertex();
        }
    }

    private static final int[][] WAKE=new int[CometPlasmaField.WAKE_LENGTH+1][CometPlasmaField.WAKE_WIDTH+1];
    private static final double[] WAKE_W=new double[CometPlasmaField.WAKE_LENGTH+1],WAKE_C=new double[CometPlasmaField.WAKE_LENGTH+1];
    private static final int[][] BOW=new int[CometPlasmaField.BOW_RINGS+1][CometPlasmaField.ANGLES+1];
    private static final double[][] BOW_R=new double[CometPlasmaField.BOW_RINGS+1][CometPlasmaField.ANGLES+1];
    private static void appendWake(BufferBuilder b,Matrix4f p,float scale,float opacity,double seconds){
        double radius=ProceduralNucleus.NOMINAL_RADIUS*scale;
        for(int i=0;i<=CometPlasmaField.WAKE_LENGTH;i++){
            double t=i/(double)CometPlasmaField.WAKE_LENGTH;
            WAKE_W[i]=CometPlasmaField.wakeWidth(t);WAKE_C[i]=CometPlasmaField.wakeCenter(t,seconds);
            for(int j=0;j<=CometPlasmaField.WAKE_WIDTH;j++)
                WAKE[i][j]=CometPlasmaField.wake(t,2.0*j/CometPlasmaField.WAKE_WIDTH-1,seconds);
        }
        for(int i=0;i<CometPlasmaField.WAKE_LENGTH;i++)for(int j=0;j<CometPlasmaField.WAKE_WIDTH;j++){
            wakeVertex(b,p,i,j,radius,opacity);wakeVertex(b,p,i+1,j,radius,opacity);wakeVertex(b,p,i+1,j+1,radius,opacity);
            wakeVertex(b,p,i,j,radius,opacity);wakeVertex(b,p,i+1,j+1,radius,opacity);wakeVertex(b,p,i,j+1,radius,opacity);
        }
    }
    private static void wakeVertex(BufferBuilder b,Matrix4f p,int i,int j,double radius,float opacity){
        double t=i/(double)CometPlasmaField.WAKE_LENGTH,cross=2.0*j/CometPlasmaField.WAKE_WIDTH-1;
        double along=.10+t*7.6,across=WAKE_C[i]+cross*WAKE_W[i];
        double cos=Math.cos(CometPlasmaField.TAIL_ANGLE),sin=Math.sin(CometPlasmaField.TAIL_ANGLE);
        plasmaVertex(b,p,(along*cos-across*sin)*radius,(along*sin+across*cos)*radius,WAKE[i][j],opacity);
    }
    private static void appendBow(BufferBuilder b,Matrix4f p,float scale,float opacity,double seconds,boolean front){
        double radius=ProceduralNucleus.NOMINAL_RADIUS*scale;
        for(int i=0;i<=CometPlasmaField.ANGLES;i++){
            double a=(i%CometPlasmaField.ANGLES)*Math.PI*2/CometPlasmaField.ANGLES;
            for(int j=0;j<=CometPlasmaField.BOW_RINGS;j++){
                double f=j/(double)CometPlasmaField.BOW_RINGS;
                BOW[j][i]=CometPlasmaField.bow(a,f,seconds,front);
                BOW_R[j][i]=CometPlasmaField.bowRadius(a,f,seconds,front)*radius;
            }
        }
        for(int i=0;i<CometPlasmaField.ANGLES;i++)for(int j=0;j<CometPlasmaField.BOW_RINGS;j++){
            bowVertex(b,p,i,j,opacity);bowVertex(b,p,i,j+1,opacity);bowVertex(b,p,i+1,j+1,opacity);
            bowVertex(b,p,i,j,opacity);bowVertex(b,p,i+1,j+1,opacity);bowVertex(b,p,i+1,j,opacity);
        }
    }
    private static void bowVertex(BufferBuilder b,Matrix4f p,int i,int j,float opacity){
        double a=(i%CometPlasmaField.ANGLES)*Math.PI*2/CometPlasmaField.ANGLES,r=BOW_R[j][i];
        plasmaVertex(b,p,Math.cos(a)*r,Math.sin(a)*r,BOW[j][i],opacity);
    }
    private static void plasmaVertex(BufferBuilder b,Matrix4f p,double x,double y,int color,float opacity){
        double px=CENTER.x+RIGHT.x*x+UP.x*y,py=CENTER.y+RIGHT.y*x+UP.y*y,pz=CENTER.z+RIGHT.z*x+UP.z*y;
        double norm=SKY_DISTANCE/Math.sqrt(px*px+py*py+pz*pz);
        b.vertex(p,(float)(px*norm),(float)(py*norm),(float)(pz*norm))
                .color((color>>>16&255)/255F,(color>>>8&255)/255F,(color&255)/255F,(color>>>24)/255F*opacity).endVertex();
    }

    private static void drawNucleus(BufferBuilder buffer, Matrix4f pose,
                                    float scale, float opacity,boolean heat,double seconds) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0,heat?NucleusTexture.heat():NucleusTexture.parent());
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

        // Subdivide only the sky projection, not the rocky surface. Lighting,
        // relief, craters and silhouette come from the smooth generated image.
        // The same celestial-sphere projection as the tail keeps them aligned.
        final int divisions = 20;
        double halfExtent = ProceduralNucleus.HALF_EXTENT * scale;
        for (int row = 0; row < divisions; row++) {
            float v0 = (float) row / divisions;
            float v1 = (float) (row + 1) / divisions;
            for (int column = 0; column < divisions; column++) {
                float u0 = (float) column / divisions;
                float u1 = (float) (column + 1) / divisions;
                texturedVertex(buffer, pose, halfExtent, u0, v0, opacity,heat,seconds);
                texturedVertex(buffer, pose, halfExtent, u0, v1, opacity,heat,seconds);
                texturedVertex(buffer, pose, halfExtent, u1, v1, opacity,heat,seconds);
                texturedVertex(buffer, pose, halfExtent, u1, v0, opacity,heat,seconds);
            }
        }
        BufferUploader.drawWithShader(buffer.end());
    }

    private static void texturedVertex(BufferBuilder buffer, Matrix4f pose, double halfExtent,
                                       float u, float v, float opacity,boolean heat,double seconds) {
        double x = (2.0 * u - 1.0) * halfExtent;
        double y = (1.0 - 2.0 * v) * halfExtent;
        double px = CENTER.x + RIGHT.x * x + UP.x * y;
        double py = CENTER.y + RIGHT.y * x + UP.y * y;
        double pz = CENTER.z + RIGHT.z * x + UP.z * y;
        double normal = SKY_DISTANCE / Math.sqrt(px * px + py * py + pz * pz);
        buffer.vertex(pose, (float) (px * normal), (float) (py * normal),
                        (float) (pz * normal))
                .uv(u, v)
                .color(1F,1F,1F,heat?opacity*(float)(.68+.32*Math.sin(u*13+v*9-seconds*4)):opacity)
                .endVertex();
    }

    private static Vec3 direction(double azimuthDegrees, double elevationDegrees) {
        double azimuth = Math.toRadians(azimuthDegrees);
        double elevation = Math.toRadians(elevationDegrees);
        return new Vec3(Math.sin(azimuth) * Math.cos(elevation), Math.sin(elevation),
                -Math.cos(azimuth) * Math.cos(elevation)).normalize();
    }
}

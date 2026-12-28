package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.AetherCollapseSequence;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Aether-only sky overlay: circular golden pressure front followed by a
 * translucent celestial scar, not an open portal or a duplicate of the End. */
@Mod.EventBusSubscriber(modid=Constants.MOD_ID,bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class AetherScarRenderer {
    private static final double D=100,TAU=Math.PI*2;
    private static final Vec3 NORMAL=direction(315,46);
    private static final Vec3 RIGHT=NORMAL.cross(new Vec3(0,1,0)).normalize();
    private static final Vec3 UP=RIGHT.cross(NORMAL).normalize();
    private AetherScarRenderer(){}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_SKY||!ImpactClientState.extinct()
                ||!AetherCollapseClient.inAether())return;
        if(event.getCamera().getFluidInCamera()!=FogType.NONE)return;
        if(event.getCamera().getEntity() instanceof LivingEntity living
                &&(living.hasEffect(MobEffects.BLINDNESS)||living.hasEffect(MobEffects.DARKNESS)))return;
        var level=Minecraft.getInstance().level;
        if(level==null)return;
        double seconds=(level.getGameTime()+(double)event.getPartialTick())/20;
        var f=AetherCollapseClient.frame(event.getPartialTick());
        if(f.darkness()<=0&&f.warmth()<=0&&f.waveAlpha()<=0&&f.scar()<=0)return;
        Matrix4f pose=event.getPoseStack().last().pose();
        float oldStart=RenderSystem.getShaderFogStart(),oldEnd=RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1000000F);RenderSystem.setShaderFogEnd(1000001F);
        RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();RenderSystem.disableDepthTest();RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1,1,1,1);
        try{
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder b=Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
            if(f.darkness()>0||f.warmth()>0)dome(b,pose,f);
            if(f.waveAlpha()>0)shockwave(b,pose,f);
            if(f.scar()>0)scar(b,pose,seconds,f);
            BufferUploader.drawWithShader(b.end());
        }finally{
            RenderSystem.setShaderFogStart(oldStart);RenderSystem.setShaderFogEnd(oldEnd);
            RenderSystem.depthMask(true);RenderSystem.enableDepthTest();RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();RenderSystem.disableBlend();RenderSystem.setShaderColor(1,1,1,1);
        }
    }

    private static void dome(BufferBuilder b,Matrix4f p,AetherCollapseSequence.Frame f){
        // The sky itself darkens and turns copper, independent of custom Aether
        // sky coloration. Distant-world haze is separately tinted in the fog event.
        for(int y=0;y<16;y++)for(int x=0;x<48;x++){
            double a=x*TAU/48,c=(x+1)*TAU/48;
            double el=-Math.PI/2+y*Math.PI/16,en=-Math.PI/2+(y+1)*Math.PI/16;
            domeVertex(b,p,a,el,f);domeVertex(b,p,a,en,f);domeVertex(b,p,c,en,f);
            domeVertex(b,p,a,el,f);domeVertex(b,p,c,en,f);domeVertex(b,p,c,el,f);
        }
    }
    private static void domeVertex(BufferBuilder b,Matrix4f p,double a,double e,AetherCollapseSequence.Frame f){
        double horizon=Math.pow(1-Math.abs(Math.sin(e)),1.8);
        double dark=f.darkness(),warm=f.warmth();
        float alpha=(float)Math.min(.75,dark+warm*(.12+.24*horizon));
        double heat=warm*(.24+.76*horizon);
        float r=(float)(.07+.68*heat),g=(float)(.08+.18*heat),blue=(float)(.19-.10*heat);
        b.vertex(p,(float)(D*Math.cos(a)*Math.cos(e)),(float)(D*Math.sin(e)),(float)(D*Math.sin(a)*Math.cos(e)))
                .color(r,g,blue,alpha).endVertex();
    }

    private static void shockwave(BufferBuilder b,Matrix4f p,AetherCollapseSequence.Frame f){
        double theta=f.waveAngle(),w=.045+theta*.05;
        float a=(float)f.waveAlpha();
        for(int i=0;i<160;i++){
            double x=i*TAU/160,y=(i+1)*TAU/160;
            // Feathered amber pressure front, with a much narrower white-hot lip.
            waveBand(b,p,x,y,Math.max(0,theta-2.6*w),Math.max(0,theta-w*.23),1,.42F,.10F,0,a*.60F);
            waveBand(b,p,x,y,Math.max(0,theta-w*.23),theta,1,.91F,.65F,a*.60F,a);
            waveBand(b,p,x,y,theta,theta+.27*w,1,.98F,.86F,a,a*.62F);
            waveBand(b,p,x,y,theta+.27*w,theta+1.8*w,1,.55F,.19F,a*.62F,0);
        }
    }
    private static void waveBand(BufferBuilder b,Matrix4f p,double a,double c,double lo,double hi,float r,float g,float blue,float aa,float ab){
        waveVertex(b,p,a,lo,r,g,blue,aa);waveVertex(b,p,a,hi,r,g,blue,ab);waveVertex(b,p,c,hi,r,g,blue,ab);
        waveVertex(b,p,a,lo,r,g,blue,aa);waveVertex(b,p,c,hi,r,g,blue,ab);waveVertex(b,p,c,lo,r,g,blue,aa);
    }
    private static void waveVertex(BufferBuilder b,Matrix4f p,double a,double theta,float r,float g,float blue,float alpha){
        double sa=Math.sin(theta),ca=Math.cos(theta);
        Vec3 v=NORMAL.scale(ca).add(RIGHT.scale(Math.cos(a)*sa)).add(UP.scale(Math.sin(a)*sa));
        b.vertex(p,(float)(D*v.x),(float)(D*v.y),(float)(D*v.z)).color(r,g,blue,alpha).endVertex();
    }

    private static void scar(BufferBuilder b,Matrix4f p,double seconds,AetherCollapseSequence.Frame f){
        // Build every profile once. Adjacent segments and all color bands
        // share their boundary vertices instead of overlaying separate strips.
        var previous=AetherScarGeometry.ribbon(-1,seconds,f.scar(),f.storm());
        for(int i=1;i<=AetherScarGeometry.SEGMENTS;i++){
            double u=-1+2.0*i/AetherScarGeometry.SEGMENTS;
            var next=AetherScarGeometry.ribbon(u,seconds,f.scar(),f.storm());
            for(int j=0;j<AetherScarGeometry.RIBBON_ROWS-1;j++){
                ribbonVertex(b,p,previous[j]);ribbonVertex(b,p,previous[j+1]);ribbonVertex(b,p,next[j+1]);
                ribbonVertex(b,p,previous[j]);ribbonVertex(b,p,next[j+1]);ribbonVertex(b,p,next[j]);
            }
            previous=next;
        }
        for(var bolt:AetherScarGeometry.lightning(seconds,f.storm(),f.scar())){
            var points=bolt.points();
            float alpha=(float)(bolt.alpha()*bolt.strength());
            for(int j=1;j<points.length;j++){
                var a=points[j-1];var c=points[j];
                double width=(.25+.75*(1-(j-1.0)/(points.length-1)))*bolt.strength();
                boltBand(b,p,a,c,width*2.8,1,.57F,.16F,alpha*.2F);
                boltBand(b,p,a,c,width*.85,1,.84F,.44F,alpha*.55F);
                boltBand(b,p,a,c,width*.24,1,.98F,.87F,alpha);
            }
        }
    }
    private static void ribbonVertex(BufferBuilder b,Matrix4f p,AetherScarGeometry.RibbonPoint point){
        sky(b,p,point.x(),point.y()).color(point.r(),point.g(),point.b(),point.a()).endVertex();
    }
    private static void boltBand(BufferBuilder b,Matrix4f p,AetherScarGeometry.Point a,AetherScarGeometry.Point c,
                                 double width,float r,float g,float blue,float alpha){
        double dx=c.x()-a.x(),dy=c.y()-a.y(),len=Math.hypot(dx,dy);
        if(len<1e-6)return;
        double tx=-dy/len*width,ty=dx/len*width;
        for(int sign=-1;sign<=1;sign+=2){
            sky(b,p,a.x(),a.y()).color(r,g,blue,alpha).endVertex();
            sky(b,p,a.x()+sign*tx,a.y()+sign*ty).color(r,g,blue,0F).endVertex();
            sky(b,p,c.x()+sign*tx,c.y()+sign*ty).color(r,g,blue,0F).endVertex();
            sky(b,p,a.x(),a.y()).color(r,g,blue,alpha).endVertex();
            sky(b,p,c.x()+sign*tx,c.y()+sign*ty).color(r,g,blue,0F).endVertex();
            sky(b,p,c.x(),c.y()).color(r,g,blue,alpha).endVertex();
        }
    }
    private static VertexConsumer sky(BufferBuilder b,Matrix4f p,double x,double y){
        double px=NORMAL.x*D+RIGHT.x*x+UP.x*y,py=NORMAL.y*D+RIGHT.y*x+UP.y*y,pz=NORMAL.z*D+RIGHT.z*x+UP.z*y;
        double s=D/Math.sqrt(px*px+py*py+pz*pz);
        return b.vertex(p,(float)(px*s),(float)(py*s),(float)(pz*s));
    }
    private static Vec3 direction(double azimuth,double elevation){
        double a=Math.toRadians(azimuth),e=Math.toRadians(elevation);
        return new Vec3(Math.sin(a)*Math.cos(e),Math.sin(e),-Math.cos(a)*Math.cos(e)).normalize();
    }
}

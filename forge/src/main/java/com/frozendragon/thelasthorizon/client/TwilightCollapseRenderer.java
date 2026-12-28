package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.TwilightCollapseSequence;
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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import java.util.Random;

/** Temporary, sky-only crimson aurora and horizon waves. No permanent scar,
 * no Twilight Forest sky-renderer injection, and no server-side effects. */
@Mod.EventBusSubscriber(modid=Constants.MOD_ID,bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class TwilightCollapseRenderer {
    private static final double D=100,TAU=Math.PI*2;
    private record Ember(double azimuth,double elevation,double size,double phase,double speed){}
    private static final Ember[] EMBERS=embers();
    private TwilightCollapseRenderer(){}

    @SubscribeEvent public static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_SKY||!ImpactClientState.extinct()
                ||!TwilightCollapseClient.active())return;
        if(event.getCamera().getFluidInCamera()!=FogType.NONE)return;
        if(event.getCamera().getEntity() instanceof LivingEntity living
                &&(living.hasEffect(MobEffects.BLINDNESS)||living.hasEffect(MobEffects.DARKNESS)))return;
        var level=Minecraft.getInstance().level;if(level==null)return;
        var f=TwilightCollapseClient.frame(event.getPartialTick());
        if(f.darkness()<=0&&f.crimson()<=0&&f.frontAlpha()<=0&&f.echoAlpha()<=0&&f.embers()<=0)return;
        double seconds=(level.getGameTime()+(double)event.getPartialTick())/20;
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
            if(f.darkness()>0||f.crimson()>0)dome(b,pose,f,seconds);
            if(f.frontAlpha()>0)front(b,pose,f.frontElevation(),f.frontAlpha(),seconds);
            if(f.echoAlpha()>0)front(b,pose,f.echoElevation(),f.echoAlpha(),seconds+3.2);
            if(f.embers()>0)drawEmbers(b,pose,seconds,f.embers());
            BufferUploader.drawWithShader(b.end());
        }finally{
            RenderSystem.setShaderFogStart(oldStart);RenderSystem.setShaderFogEnd(oldEnd);
            RenderSystem.depthMask(true);RenderSystem.enableDepthTest();RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();RenderSystem.disableBlend();RenderSystem.setShaderColor(1,1,1,1);
        }
    }

    private static void dome(BufferBuilder b,Matrix4f p,TwilightCollapseSequence.Frame f,double seconds){
        for(int y=0;y<24;y++)for(int x=0;x<80;x++){
            double a=x*TAU/80,c=(x+1)*TAU/80;
            double e=-Math.PI/2+y*Math.PI/24,n=-Math.PI/2+(y+1)*Math.PI/24;
            domeVertex(b,p,a,e,f,seconds);domeVertex(b,p,a,n,f,seconds);domeVertex(b,p,c,n,f,seconds);
            domeVertex(b,p,a,e,f,seconds);domeVertex(b,p,c,n,f,seconds);domeVertex(b,p,c,e,f,seconds);
        }
    }
    private static void domeVertex(BufferBuilder b,Matrix4f p,double a,double e,TwilightCollapseSequence.Frame f,double seconds){
        // A fiery horizon that gradually fades into a deep wine-red zenith;
        // the main blaze is strongest toward the original comet direction.
        double horizon=Math.exp(-Math.pow((e-.06)/.44,2));
        double source=Math.pow(.5+.5*Math.cos(a-3.927),7);
        double ripple=.85+.15*Math.sin(a*6+seconds*.95+Math.sin(a*11)*.4);
        double heat=f.crimson()*(.35+.55*horizon+.10*source)*ripple;
        float alpha=(float)Math.min(.91,f.darkness()*.73+f.crimson()*(.52+.23*horizon));
        float r=(float)(.045+.86*heat),g=(float)(.025+.15*heat*heat),blue=(float)(.075+.045*heat);
        sky(b,p,a,e).color(r,g,blue,alpha).endVertex();
    }

    private static void front(BufferBuilder b,Matrix4f p,double elevation,double intensity,double seconds){
        // Unlike the Aether's spherical shock ring, these are two broad
        // rolling crimson fronts rising from the entire forest horizon.
        float a=(float)intensity;
        for(int i=0;i<144;i++){
            double u=i*TAU/144,v=(i+1)*TAU/144;
            band(b,p,u,v,elevation,-.18,-.045,seconds,.76F,.055F,.035F,0,a*.45F);
            band(b,p,u,v,elevation,-.045,-.012,seconds,1,.25F,.08F,a*.45F,a*.85F);
            band(b,p,u,v,elevation,-.012,.013,seconds,1,.72F,.38F,a*.85F,a);
            band(b,p,u,v,elevation,.013,.060,seconds,1,.19F,.07F,a,a*.30F);
            band(b,p,u,v,elevation,.060,.17,seconds,.72F,.035F,.06F,a*.30F,0);
        }
    }
    private static void band(BufferBuilder b,Matrix4f p,double a,double c,double e,double lower,double upper,double time,
                             float r,float g,float blue,float lo,float hi){
        frontVertex(b,p,a,e+lower,time,r,g,blue,lo);frontVertex(b,p,a,e+upper,time,r,g,blue,hi);frontVertex(b,p,c,e+upper,time,r,g,blue,hi);
        frontVertex(b,p,a,e+lower,time,r,g,blue,lo);frontVertex(b,p,c,e+upper,time,r,g,blue,hi);frontVertex(b,p,c,e+lower,time,r,g,blue,lo);
    }
    private static void frontVertex(BufferBuilder b,Matrix4f p,double a,double e,double time,float r,float g,float blue,float alpha){
        e+=.028*Math.sin(a*5-time*1.3)+.014*Math.sin(a*13+time*1.6);
        sky(b,p,a,e).color(r,g,blue,alpha).endVertex();
    }
    private static Ember[] embers(){
        Random random=new Random(0x5bf037L);Ember[] motes=new Ember[105];
        for(int i=0;i<motes.length;i++)motes[i]=new Ember(random.nextDouble()*TAU,.015+random.nextDouble()*.50,
                .0015+random.nextDouble()*.0035,random.nextDouble(),.11+random.nextDouble()*.15);
        return motes;
    }
    private static void drawEmbers(BufferBuilder b,Matrix4f p,double seconds,double intensity){
        for(Ember m:EMBERS){
            double t=seconds*m.speed+m.phase;t-=Math.floor(t);
            double a=m.azimuth+.023*Math.sin(seconds*.7+m.phase*TAU),e=m.elevation+.29*t;
            float alpha=(float)(intensity*Math.sin(Math.PI*t)*.65);
            glow(b,p,a,e,m.size*2.4,1,.24F,.08F,alpha*.43F);
            glow(b,p,a,e,m.size,.99F,.81F,.38F,alpha);
        }
    }
    private static void glow(BufferBuilder b,Matrix4f p,double az,double el,double size,float r,float g,float blue,float alpha){
        for(int i=0;i<6;i++){
            double a=i*TAU/6,c=(i+1)*TAU/6,adjust=1/Math.max(.25,Math.cos(el));
            sky(b,p,az,el).color(r,g,blue,alpha).endVertex();
            sky(b,p,az+Math.cos(a)*size*adjust,el+Math.sin(a)*size).color(r,g,blue,0F).endVertex();
            sky(b,p,az+Math.cos(c)*size*adjust,el+Math.sin(c)*size).color(r,g,blue,0F).endVertex();
        }
    }
    private static VertexConsumer sky(BufferBuilder b,Matrix4f p,double a,double e){
        double c=Math.cos(e);
        return b.vertex(p,(float)(D*Math.cos(a)*c),(float)(D*Math.sin(e)),(float)(D*Math.sin(a)*c));
    }
}

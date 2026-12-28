package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.apocalypse.ImpactSequence;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Expanding white-hot spherical fireball and shock front, independent of
 * the rock projection. All effects are celestial, never terrain explosions. */
final class ImpactSkyEffects {
    private static final double TAU=Math.PI*2;
    private ImpactSkyEffects(){}
    static void append(BufferBuilder b,Matrix4f p,Vec3 center,Vec3 right,Vec3 up,double distance,ImpactSequence.Visual f,double time){
        Vec3 n=center.normalize();
        if(f.fireball()>0){
            double radius=.10+2.14*f.fireball();
            float power=(float)(Math.min(1,f.fireball()*2.2)*(.91+.09*Math.sin(time*7)));
            for(int i=0;i<144;i++){
                double a=i*TAU/144,c=(i+1)*TAU/144;
                double x=radius*(.94+.035*Math.sin(a*11-time*4)+.025*Math.sin(a*23+time*5));
                double y=radius*(.94+.035*Math.sin(c*11-time*4)+.025*Math.sin(c*23+time*5));
                gradient(b,p,n,right,up,distance,a,c,0,0,x*.58,y*.58,1,.99F,.94F,power*.96F,1,.98F,.86F,power*.94F);
                gradient(b,p,n,right,up,distance,a,c,x*.58,y*.58,x*.85,y*.85,1,.98F,.86F,power*.94F,1,.66F,.22F,power*.82F);
                gradient(b,p,n,right,up,distance,a,c,x*.85,y*.85,x,y,1,.66F,.22F,power*.82F,1,.28F,.04F,power*.46F);
                gradient(b,p,n,right,up,distance,a,c,x,y,x*1.19,y*1.19,1,.28F,.04F,power*.46F,1,.16F,.025F,0);
            }
        }
        if(f.waveAlpha()>0){
            double a=f.wave(),w=.06+a*.07;
            for(int i=0;i<160;i++){
                double x=i*TAU/160,y=(i+1)*TAU/160;
                double q=a+.035*Math.sin(x*9-time*5),r=a+.035*Math.sin(y*9-time*5);
                band(b,p,n,right,up,distance,x,y,Math.max(0,q-2*w),Math.max(0,r-2*w),q-w*.25,r-w*.25,1,.28F,.035F,0,f.waveAlpha()*.62F);
                band(b,p,n,right,up,distance,x,y,q-w*.25,r-w*.25,q,r,1,.94F,.70F,f.waveAlpha()*.62F,f.waveAlpha());
                band(b,p,n,right,up,distance,x,y,q,r,Math.min(Math.PI,q+w*1.45),Math.min(Math.PI,r+w*1.45),1,.67F,.20F,f.waveAlpha(),0);
            }
        }
    }
    private static void gradient(BufferBuilder b,Matrix4f p,Vec3 n,Vec3 right,Vec3 up,double d,double a,double c,
                             double inA,double inC,double outA,double outC,float r,float g,float bl,float lo,float rr,float gg,float bb,float hi){
        vertex(b,p,n,right,up,d,a,inA,r,g,bl,lo);vertex(b,p,n,right,up,d,a,outA,rr,gg,bb,hi);vertex(b,p,n,right,up,d,c,outC,rr,gg,bb,hi);
        vertex(b,p,n,right,up,d,a,inA,r,g,bl,lo);vertex(b,p,n,right,up,d,c,outC,rr,gg,bb,hi);vertex(b,p,n,right,up,d,c,inC,r,g,bl,lo);
    }
    private static void band(BufferBuilder b,Matrix4f p,Vec3 n,Vec3 right,Vec3 up,double d,double a,double c,
                             double inA,double inC,double outA,double outC,float r,float g,float bl,float lo,float hi){
        vertex(b,p,n,right,up,d,a,inA,r,g,bl,lo);vertex(b,p,n,right,up,d,a,outA,r,g,bl,hi);vertex(b,p,n,right,up,d,c,outC,r,g,bl,hi);
        vertex(b,p,n,right,up,d,a,inA,r,g,bl,lo);vertex(b,p,n,right,up,d,c,outC,r,g,bl,hi);vertex(b,p,n,right,up,d,c,inC,r,g,bl,lo);
    }
    private static void vertex(BufferBuilder b,Matrix4f p,Vec3 n,Vec3 right,Vec3 up,double d,double a,double theta,float r,float g,float bl,float alpha){
        double sin=Math.sin(theta),cos=Math.cos(theta);
        double sx=Math.cos(a)*sin,sy=Math.sin(a)*sin;
        b.vertex(p,(float)(d*(n.x*cos+right.x*sx+up.x*sy)),(float)(d*(n.y*cos+right.y*sx+up.y*sy)),(float)(d*(n.z*cos+right.z*sx+up.z*sy))).color(r,g,bl,alpha).endVertex();
    }
}

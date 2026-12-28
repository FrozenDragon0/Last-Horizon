package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.apocalypse.FragmentSchedule;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;

/** Local sky-only glow and gently rising, dispersing dust beyond the terrain. */
final class HorizonImpactRenderer {
    private static final int SIDES=48,RINGS=7;
    private HorizonImpactRenderer() {}

    static boolean hasGlows(List<FragmentSchedule.ImpactGlow> impacts,float visibility){
        for(var hit:impacts)
            if(Math.max(hit.dust(),Math.max(hit.glow(),hit.flash()))*visibility>.003) return true;
        return false;
    }

    static void append(BufferBuilder buffer,Matrix4f pose,Vec3 parentCenter,Vec3 parentRight,
                       Vec3 parentUp,double distance,List<FragmentSchedule.ImpactGlow> impacts,
                       float visibility){
        for(var hit:impacts){
            float glow=(float)(hit.glow()*visibility),flash=(float)(hit.flash()*visibility);
            float dust=(float)(hit.dust()*visibility);
            if(Math.max(dust,Math.max(glow,flash))<=.003F)continue;

            // The exact same projected terrain endpoint used by the meteor.
            Vec3 dir=parentCenter.add(parentRight.scale(hit.x())).add(parentUp.scale(hit.y())).normalize();
            Vec3 right=dir.cross(new Vec3(0,1,0)).normalize();
            Vec3 up=right.cross(dir).normalize();
            double size=hit.size();

            // An expanding, dim dusty column rises through the afterglow.
            // Three overlapping soft lobes avoid a clean semicircular shape.
            if(dust>.003F){
                double rise=hit.dustRise()*size;
                ellipse(buffer,pose,distance,dir,right,up,-1.8*size,rise*.77,
                        7.1*size,2.8*size,1.0,.55F,.31F,.19F,dust*.28F);
                ellipse(buffer,pose,distance,dir,right,up,1.5*size,rise,
                        5.8*size,3.7*size,1.0,.66F,.39F,.23F,dust*.24F);
                ellipse(buffer,pose,distance,dir,right,up,.2*size,rise+1.5*size,
                        4.4*size,3.2*size,1.0,.59F,.37F,.25F,dust*.17F);
            }

            // Each ellipse has a flattened but transparent lower half.
            // Unlike a hard half-dome edge, the glow fades even when there
            // is no foreground terrain to hide its bottom.
            ellipse(buffer,pose,distance,dir,right,up,0,0,22*size,8.4*size,.26,
                    .91F,.105F,.008F,glow*.48F);
            ellipse(buffer,pose,distance,dir,right,up,0,0,15*size,6.1*size,.26,
                    1F,.31F,.024F,glow*.76F);
            ellipse(buffer,pose,distance,dir,right,up,0,0,8.8*size,4.3*size,.30,
                    1F,.56F,.09F,glow*.86F);
            ellipse(buffer,pose,distance,dir,right,up,0,0,4.1*size,2.3*size,.36,
                    1F,.85F,.32F,glow*.83F);
            if(flash>.003F){
                ellipse(buffer,pose,distance,dir,right,up,0,0,11*size,5.7*size,.28,
                        1F,.65F,.17F,flash*.90F);
                ellipse(buffer,pose,distance,dir,right,up,0,0,3.3*size,2.8*size,.40,
                        1F,.98F,.79F,flash);
            }
        }
    }

    private static void ellipse(BufferBuilder buffer,Matrix4f pose,double distance,
                                Vec3 dir,Vec3 right,Vec3 up,double offsetX,double offsetY,
                                double width,double height,double bottomScale,
                                float red,float green,float blue,float alpha){
        if(alpha<=.0001F)return;
        for(int ring=0;ring<RINGS;ring++){
            double t0=ring/(double)RINGS,t1=(ring+1)/(double)RINGS;
            for(int side=0;side<SIDES;side++){
                double a0=2*Math.PI*side/SIDES,a1=2*Math.PI*(side+1)/SIDES;
                vertex(buffer,pose,distance,dir,right,up,offsetX,offsetY,width,height,bottomScale,t0,a0,red,green,blue,alpha);
                vertex(buffer,pose,distance,dir,right,up,offsetX,offsetY,width,height,bottomScale,t1,a0,red,green,blue,alpha);
                vertex(buffer,pose,distance,dir,right,up,offsetX,offsetY,width,height,bottomScale,t1,a1,red,green,blue,alpha);
                if(ring!=0){
                    vertex(buffer,pose,distance,dir,right,up,offsetX,offsetY,width,height,bottomScale,t0,a0,red,green,blue,alpha);
                    vertex(buffer,pose,distance,dir,right,up,offsetX,offsetY,width,height,bottomScale,t1,a1,red,green,blue,alpha);
                    vertex(buffer,pose,distance,dir,right,up,offsetX,offsetY,width,height,bottomScale,t0,a1,red,green,blue,alpha);
                }
            }
        }
    }

    private static void vertex(BufferBuilder buffer,Matrix4f pose,double distance,
                               Vec3 dir,Vec3 right,Vec3 up,double offsetX,double offsetY,
                               double width,double height,double bottomScale,double t,double angle,
                               float red,float green,float blue,float alpha){
        double x=offsetX+Math.cos(angle)*width*t;
        double vertical=Math.sin(angle)*height*t;
        double y=offsetY+vertical*(vertical<0?bottomScale:1.0);
        double wx=dir.x*distance+right.x*x+up.x*y;
        double wy=dir.y*distance+right.y*x+up.y*y;
        double wz=dir.z*distance+right.z*x+up.z*y;
        double norm=distance/Math.sqrt(wx*wx+wy*wy+wz*wz);
        float a=(float)(alpha*Math.pow(1.0-t*t,2.1));
        buffer.vertex(pose,(float)(wx*norm),(float)(wy*norm),(float)(wz*norm))
                .color(red,green,blue,a).endVertex();
    }
}

package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.apocalypse.FragmentSchedule;
import com.mojang.blaze3d.vertex.BufferBuilder;
import org.joml.Matrix4f;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Fast luminous meteor heads and independently oriented wakes. The geometry
 * is generated around each sampled position, then projected on the same sky
 * sphere as the parent. Actual physical meteors are a separate future layer.
 */
final class FragmentSkyRenderer {
    private static final int SIDES = 24;
    private static final int RINGS = 4;
    private static final int TAIL_STEPS = 14;
    private static final int BANDS = 4;

    private FragmentSkyRenderer() {}

    static boolean hasLights(List<FragmentSchedule.Fragment> fragments, float visibility) {
        for (FragmentSchedule.Fragment fragment : fragments) {
            if (fragment.opacity() * visibility > 0.003F) return true;
        }
        return false;
    }

    static void appendLights(BufferBuilder buffer, Matrix4f pose, Vec3 center, Vec3 right, Vec3 up,
                             double distance, List<FragmentSchedule.Fragment> fragments,
                             float visibility) {
        for (FragmentSchedule.Fragment f : fragments) {
            float alpha = (float) (f.opacity() * visibility);
            if (alpha <= 0.003F) continue;
            float heat = (float) f.heat();
            double radius = f.radius();
            // The outer wake is wide and faint; the central stream is brighter.
            tail(buffer, pose, center, right, up, distance, f, f.trailLength(), radius * 1.7,
                    mix(.45F, 1F, heat), mix(.76F, .20F, heat), mix(1F, .035F, heat),
                    alpha * .34F);
            tail(buffer, pose, center, right, up, distance, f, f.trailLength() * .83, radius * .79,
                    mix(.79F, 1F, heat), mix(.93F, .65F, heat), mix(1F, .13F, heat),
                    alpha * .64F);
            tail(buffer, pose, center, right, up, distance, f, f.trailLength() * .58, radius * .32,
                    1F, mix(.98F, .88F, heat), mix(1F, .50F, heat), alpha * .78F);

            // Nested hot coma with a luminous head; no textured rock bodies.
            glow(buffer, pose, center, right, up, distance, f, radius * (2.0 + .4 * heat),
                    mix(.40F, 1F, heat), mix(.74F, .31F, heat), mix(1F, .045F, heat), alpha * .44F);
            glow(buffer, pose, center, right, up, distance, f, radius * 1.43,
                    mix(.80F, 1F, heat), mix(.94F, .78F, heat), mix(1F, .26F, heat), alpha * .92F);
            glow(buffer, pose, center, right, up, distance, f, radius * .55,
                    1F, .98F, mix(1F,.81F,heat), alpha);
        }
    }

    private static void tail(BufferBuilder buffer, Matrix4f pose, Vec3 center, Vec3 right, Vec3 up,
                             double distance, FragmentSchedule.Fragment f, double length,
                             double width, float r,float g,float b,float opacity) {
        double c=Math.cos(f.direction()), s=Math.sin(f.direction());
        // Trails point BACK toward the release location, not all in the
        // direction of the parent's tail.
        for (int i=0;i<TAIL_STEPS;i++) {
            double t0=i/(double)TAIL_STEPS,t1=(i+1)/(double)TAIL_STEPS;
            for(int j=0;j<BANDS;j++){
                double q0=2.0*j/BANDS-1,q1=2.0*(j+1)/BANDS-1;
                tailVertex(buffer,pose,center,right,up,distance,f,c,s,length,width,t0,q0,r,g,b,opacity);
                tailVertex(buffer,pose,center,right,up,distance,f,c,s,length,width,t1,q0,r,g,b,opacity);
                tailVertex(buffer,pose,center,right,up,distance,f,c,s,length,width,t1,q1,r,g,b,opacity);
                tailVertex(buffer,pose,center,right,up,distance,f,c,s,length,width,t0,q0,r,g,b,opacity);
                tailVertex(buffer,pose,center,right,up,distance,f,c,s,length,width,t1,q1,r,g,b,opacity);
                tailVertex(buffer,pose,center,right,up,distance,f,c,s,length,width,t0,q1,r,g,b,opacity);
            }
        }
    }

    private static void tailVertex(BufferBuilder buffer,Matrix4f pose,Vec3 center,Vec3 right,Vec3 up,
                                   double distance,FragmentSchedule.Fragment f,double c,double s,
                                   double length,double width,double t,double q,float r,float g,float b,float alpha){
        double along = -length*t;
        double across = q*width*(.45+.55*Math.sin(Math.PI*t))*(1.0-.72*t);
        float a=(float)(alpha*Math.pow(1.0-t,0.8)*Math.max(0,1-q*q));
        point(buffer,pose,center,right,up,distance,f.x()+c*along-s*across,
                f.y()+s*along+c*across,r,g,b,a);
    }

    private static void glow(BufferBuilder buffer, Matrix4f pose, Vec3 center, Vec3 right, Vec3 up,
                             double distance, FragmentSchedule.Fragment f,double radius,
                             float r,float g,float b,float alpha) {
        for (int ring=0;ring<RINGS;ring++){
            double t0=ring/(double)RINGS,t1=(ring+1)/(double)RINGS;
            for (int side=0;side<SIDES;side++){
                double a0=2*Math.PI*side/SIDES,a1=2*Math.PI*(side+1)/SIDES;
                glowVertex(buffer,pose,center,right,up,distance,f,radius,t0,a0,r,g,b,alpha);
                glowVertex(buffer,pose,center,right,up,distance,f,radius,t1,a0,r,g,b,alpha);
                glowVertex(buffer,pose,center,right,up,distance,f,radius,t1,a1,r,g,b,alpha);
                if(ring!=0){
                    glowVertex(buffer,pose,center,right,up,distance,f,radius,t0,a0,r,g,b,alpha);
                    glowVertex(buffer,pose,center,right,up,distance,f,radius,t1,a1,r,g,b,alpha);
                    glowVertex(buffer,pose,center,right,up,distance,f,radius,t0,a1,r,g,b,alpha);
                }
            }
        }
    }

    private static void glowVertex(BufferBuilder buffer,Matrix4f pose,Vec3 center,Vec3 right,Vec3 up,
                                   double distance,FragmentSchedule.Fragment f,double radius,double t,
                                   double angle,float r,float g,float b,float alpha){
        float a=(float)(alpha*Math.pow(1.0-t*t,2));
        point(buffer,pose,center,right,up,distance,
                f.x()+Math.cos(angle)*radius*t,f.y()+Math.sin(angle)*radius*t,r,g,b,a);
    }

    private static void point(BufferBuilder buffer,Matrix4f pose,Vec3 center,Vec3 right,Vec3 up,
                              double distance,double x,double y,float r,float g,float b,float a){
        double wx=center.x+right.x*x+up.x*y;
        double wy=center.y+right.y*x+up.y*y;
        double wz=center.z+right.z*x+up.z*y;
        double norm=distance/Math.sqrt(wx*wx+wy*wy+wz*wz);
        buffer.vertex(pose,(float)(wx*norm),(float)(wy*norm),(float)(wz*norm))
                .color(r,g,b,a).endVertex();
    }

    private static float mix(float a,float b,float t){return a+(b-a)*t;}
}

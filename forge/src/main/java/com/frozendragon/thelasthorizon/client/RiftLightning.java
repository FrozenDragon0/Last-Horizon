package com.frozendragon.thelasthorizon.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Short-lived, reproducible branching electrical discharges. Geometry stays
 * fixed throughout a flash; no constantly waving permanent antennae. */
final class RiftLightning {
    record Point(double x,double y){}
    record Path(Point[] points,double strength){}
    record Strike(double angle,double alpha,List<Path> paths){}
    private RiftLightning(){}

    static List<Strike> active(double seconds,double apertureTime){
        long slot=(long)Math.floor(seconds/.85);
        double age=seconds-slot*.85;
        Random random=new Random(slot*0x9e3779b97f4a7c15L+0x79a23bL);
        int count=random.nextDouble()<.22?0:1+random.nextInt(3);
        List<Strike> strikes=new ArrayList<>();
        for(int i=0;i<count;i++){
            double start=.07+random.nextDouble()*.45;
            double elapsed=age-start;
            double angle=random.nextDouble()*Math.PI*2;
            double direction=angle+(random.nextDouble()-.5)*1.55;
            double length=16+random.nextDouble()*27;
            long seed=random.nextLong();
            // Two quick strokes separated by a dark interval, then extinction.
            double alpha=pulse(elapsed,.095)+.72*pulse(elapsed-.145,.105);
            if(alpha<=0)continue;
            double r=EndRiftAperture.radius(angle,apertureTime);
            Point origin=new Point(Math.cos(angle)*r,Math.sin(angle)*r);
            Point end=new Point(origin.x+Math.cos(direction)*length,origin.y+Math.sin(direction)*length);
            Random geom=new Random(seed);
            Point[] main=path(origin,end,4,geom);
            List<Path> paths=new ArrayList<>();
            paths.add(new Path(main,1));
            for(int j=0;j<3;j++){
                int index=3+j*4+geom.nextInt(3);
                Point fork=main[index];
                double forkAngle=direction+(j%2==0?1:-1)*(.50+geom.nextDouble()*.85);
                double forkLength=length*(.22+.28*geom.nextDouble());
                Point target=new Point(fork.x+Math.cos(forkAngle)*forkLength,fork.y+Math.sin(forkAngle)*forkLength);
                Point[] branch=path(fork,target,3,geom);
                paths.add(new Path(branch,.48+.16*geom.nextDouble()));
                if(j==1){
                    Point sub=branch[4];
                    paths.add(new Path(path(sub,new Point(sub.x+Math.cos(forkAngle-.7)*forkLength*.44,
                            sub.y+Math.sin(forkAngle-.7)*forkLength*.44),2,geom),.33));
                }
            }
            strikes.add(new Strike(angle,Math.min(1,alpha),List.copyOf(paths)));
        }
        return strikes;
    }

    private static double pulse(double t,double duration){
        if(t<0||t>=duration)return 0;
        return Math.min(1,t/.018)*Math.pow(1-t/duration,.45);
    }

    private static Point[] path(Point start,Point end,int levels,Random random){
        Point[] points=new Point[(1<<levels)+1];
        points[0]=start;points[points.length-1]=end;
        subdivide(points,0,points.length-1,random);
        return points;
    }
    private static void subdivide(Point[] points,int lo,int hi,Random random){
        if(hi-lo<2)return;
        Point a=points[lo],b=points[hi];
        double dx=b.x-a.x,dy=b.y-a.y;
        double deviation=(random.nextDouble()-.5)*.68;
        int mid=(lo+hi)/2;
        points[mid]=new Point((a.x+b.x)*.5-dy*deviation,(a.y+b.y)*.5+dx*deviation);
        subdivide(points,lo,mid,random);subdivide(points,mid,hi,random);
    }
}

package com.frozendragon.thelasthorizon.client;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Celestial scar geometry, independent of Minecraft. X spans the long axis
 * of the arc; y is the torn ribbon's curved centerline in sky-plane units. */
final class AetherScarGeometry {
    record Point(double x,double y){}
    record Bolt(Point[] points,double alpha,double strength){}
    record RibbonPoint(double x,double y,float r,float g,float b,float a){}
    static final int SEGMENTS=160;
    static final double EXTENT=100;
    // All distances are measured in the same tapered cross-section.
    private static final double[] OFFSETS={
        -4.2,-3.7,-3.2,-2.8,-2.4,-2,-1.65,-1.35,-1.10,-.88,-.72,-.57,-.44,-.32,-.22,-.10,
        0,.10,.22,.32,.44,.57,.72,.88,1.10,1.35,1.65,2,2.4,2.8,3.2,3.7,4.2
    };
    static final int RIBBON_ROWS=OFFSETS.length;
    private static final float[][] PROFILE=buildProfile();
    private AetherScarGeometry(){}
    static double center(double u,double seconds){
        return 7-13*u*u+3*Math.sin(u*4.8)+.65*Math.sin(u*28+seconds*.35)
                +.38*Math.sin(u*66-seconds*.22);
    }
    static double taper(double u){
        return Math.pow(Math.max(0,1-u*u),.75);
    }
    /** Single analytic opacity profile. The dark violet component has one
     * continuous falloff, with the warm emission and pale core centered on
     * exactly the same axis. No secondary curtain envelope or bright outer
     * rim can separate from the darker halo. */
    private static float[][] buildProfile(){
        float[][] result=new float[RIBBON_ROWS][4];
        for(int i=0;i<RIBBON_ROWS;i++){
            double d=Math.abs(OFFSETS[i]);
            double edge=1-smooth(3,4.2,d);
            double shadow=.24*Math.exp(-sq(d/1.66))*edge;
            double gold=.77*Math.exp(-sq(d/.60))*edge;
            double core=.96*Math.exp(-sq(d/.22))*edge;
            // Precompose in premultiplied space, then emit one straight-alpha
            // vertex color. The outer shadow is the only component far out.
            double a=core+gold*(1-core)+shadow*(1-core)*(1-gold);
            double sr=shadow*(1-core)*(1-gold),gr=gold*(1-core);
            if(a>1e-9){
                result[i][0]=(float)((core+gr+sr*.44)/a);
                result[i][1]=(float)((core*.98+gr*.82+sr*.39)/a);
                result[i][2]=(float)((core*.87+gr*.43+sr*.62)/a);
            }else{
                result[i][0]=.44F;result[i][1]=.39F;result[i][2]=.62F;
            }
            result[i][3]=(float)a;
        }
        return result;
    }
    private static double sq(double v){return v*v;}
    private static double smooth(double a,double b,double v){
        double t=Math.max(0,Math.min(1,(v-a)/(b-a)));return t*t*(3-2*t);
    }
    static RibbonPoint[] ribbon(double u,double seconds,double reveal,double storm){
        double x=u*reveal,width=taper(u)*reveal,y=center(x,seconds);
        // A smoothed normal avoids folding the wide halo at small ripples.
        double slope=(-26*x+14.4*Math.cos(x*4.8))/EXTENT;
        double inv=1/Math.sqrt(1+slope*slope),nx=-slope*inv,ny=inv;
        float alpha=(float)Math.min(1,width*(.83+.36*storm));
        RibbonPoint[] result=new RibbonPoint[RIBBON_ROWS];
        for(int i=0;i<result.length;i++){
            double d=OFFSETS[i]*width;
            var c=PROFILE[i];
            result[i]=new RibbonPoint(x*EXTENT+nx*d,y+ny*d,c[0],c[1],c[2],alpha*c[3]);
        }
        return result;
    }
    static List<Bolt> lightning(double seconds,double storm,double reveal){
        if(storm<=0||reveal<=0)return List.of();
        long slot=(long)Math.floor(seconds/.57);
        double age=seconds-slot*.57;
        var rng=new Random(slot*0x9e3779b97f4a7c15L+0x43ae29L);
        List<Bolt> result=new ArrayList<>();
        for(int i=0;i<3;i++){
            double onset=.025+rng.nextDouble()*.25,delta=age-onset;
            double u=(rng.nextDouble()*1.65-.825)*reveal;
            double x=u*EXTENT,y=center(u,seconds);
            double dx=(rng.nextDouble()-.5)*56,dy=(rng.nextBoolean()?1:-1)*(14+rng.nextDouble()*32);
            long seed=rng.nextLong();
            double alpha=(pulse(delta,.105)+.6*pulse(delta-.145,.085))*storm;
            if(alpha<=0)continue;
            Random pathRandom=new Random(seed);
            Point[] path=path(new Point(x,y),new Point(x+dx,y+dy),4,pathRandom);
            result.add(new Bolt(path,alpha,1));
            for(int j=0;j<2;j++){
                Point f=path[4+j*6];
                double bx=f.x+(j==0?1:-1)*(8+pathRandom.nextDouble()*15);
                double by=f.y+dy*(.20+.25*pathRandom.nextDouble());
                result.add(new Bolt(path(f,new Point(bx,by),3,pathRandom),alpha,.52));
            }
        }
        return result;
    }
    private static double pulse(double t,double length){
        return t<0||t>=length?0:Math.min(1,t/.018)*Math.pow(1-t/length,.5);
    }
    private static Point[] path(Point a,Point b,int levels,Random rng){
        Point[] p=new Point[(1<<levels)+1];p[0]=a;p[p.length-1]=b;split(p,0,p.length-1,rng);return p;
    }
    private static void split(Point[] p,int a,int b,Random rng){
        if(b-a<2)return;
        Point s=p[a],e=p[b];double k=(rng.nextDouble()-.5)*.68;
        int m=(a+b)/2;
        p[m]=new Point((s.x+e.x)/2-(e.y-s.y)*k,(s.y+e.y)/2+(e.x-s.x)*k);
        split(p,a,m,rng);split(p,m,b,rng);
    }
}

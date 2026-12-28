package com.frozendragon.thelasthorizon.client;

/** Animated volumetric-looking radial fire, sampled on a polar mesh. Time is
 * in seconds; all turbulent features advect OUTWARD, never rotate as a disk. */
final class RiftInferno {
    static final int ANGLES=160,RINGS=32;
    static final double REACH=48;
    private RiftInferno(){}
    static int sample(double a,double radius,double seconds,double apertureRadius){
        double c=Math.cos(a),s=Math.sin(a),r=radius;
        // The radial coordinate travels from the core to the edge over time.
        double broad=noise(c*8,s*8,r*.085-seconds*.95);
        double tongues=noise(c*17+6,s*17-5,r*.14-seconds*1.8);
        double detail=noise(c*30-8,s*30+9,r*.38-seconds*4.9);
        double central=smooth(5,18,r);
        double coreNoise=noise(c*r*.17,s*r*.17,seconds*.94);
        double coreFine=noise(c*r*.33+5,s*r*.33-3,seconds*1.7);
        broad=mix(coreNoise,broad,central);tongues=mix(coreFine,tongues,central);detail=mix(coreFine,detail,central);
        double reach=33+9*broad+6*tongues;
        double fade=1-smooth(reach-9,reach+6,r);
        double flame=smooth(.12,.86,.64*broad+.28*tongues+.08*detail);
        // Bright turbulent plasma behind the broken plates; outer tongues cool
        // rapidly and feather into the dark rift interior.
        double root=1-smooth(21,34,r);
        double density=(.17+.83*flame)*fade;
        double edge=1-smooth(apertureRadius-6,apertureRadius-1,r);
        double alpha=clamp(((.16+.44*flame)*root+.76*density)*edge*(1-smooth(43,48,r)));
        double heat=clamp(.16+.44*root+.60*flame-.30*smooth(27,43,r));
        int red=color(mix(100,255,smooth(0,.55,heat)));
        int green=color(9+216*Math.pow(heat,2.0));
        int blue=color(3+150*Math.pow(heat,5.0));
        return color(alpha*255)<<24|red<<16|green<<8|blue;
    }

    private static double noise(double x,double y,double z){
        int ix=(int)Math.floor(x),iy=(int)Math.floor(y),iz=(int)Math.floor(z);
        double u=smooth(0,1,x-ix),v=smooth(0,1,y-iy),w=smooth(0,1,z-iz);
        return mix(mix(mix(hash(ix,iy,iz),hash(ix+1,iy,iz),u),mix(hash(ix,iy+1,iz),hash(ix+1,iy+1,iz),u),v),
                mix(mix(hash(ix,iy,iz+1),hash(ix+1,iy,iz+1),u),mix(hash(ix,iy+1,iz+1),hash(ix+1,iy+1,iz+1),u),v),w);
    }
    private static double hash(int x,int y,int z){
        int h=x*0x1f123bb5^y*0x5f356495^z*0x632be59b;
        h^=h>>>16;h*=0x7feb352d;h^=h>>>15;h*=0x846ca68b;h^=h>>>16;
        return (h&0x7fffffff)/2147483647.0;
    }
    private static double clamp(double x){return Math.max(0,Math.min(1,x));}
    private static double smooth(double a,double b,double x){double t=clamp((x-a)/(b-a));return t*t*(3-2*t);}
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    private static int color(double v){return (int)Math.round(Math.max(0,Math.min(255,v)));}
}

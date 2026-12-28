package com.frozendragon.thelasthorizon.client;

/** Advecting plasma field in nucleus radii; one continuous wake and a bow
 * envelope locked to the real rocky silhouette. No moving static ribbons. */
final class CometPlasmaField {
    static final double TAIL_ANGLE=Math.toRadians(28);
    static final int WAKE_LENGTH=88,WAKE_WIDTH=34,ANGLES=144,BOW_RINGS=18;
    private CometPlasmaField(){}
    static double wakeWidth(double t){
        return .04+(1.15+1.05*Math.sin(Math.PI*t))*Math.pow(1-t,.68);
    }
    static double wakeCenter(double t,double seconds){
        return .22*t*t+.23*Math.sin(t*8-seconds*1.4)*t;
    }
    /** t: downstream progress, cross: -1..1, seconds: game time. */
    static int wake(double t,double cross,double seconds){
        double n=noise(t*5.5-seconds*1.25,cross*3.8+2.1);
        double fine=noise(t*14-seconds*3.1,cross*9.2+6.4);
        double filament=noise(t*3.4-seconds*.83,cross*15+2.5);
        double turbulence=.51*n+.29*fine+.20*filament;
        double fade=Math.pow(1-t,.83)*Math.pow(Math.max(0,1-cross*cross),1.68);
        double density=fade*(.26+.74*smooth(.16,.83,turbulence));
        double axial=Math.pow(Math.max(0,1-cross*cross),3);
        double heat=clamp(.19+.51*axial+.47*turbulence-.42*t);
        return pack(heat,density);
    }
    static double bowRadius(double angle,double fraction,double seconds,boolean front){
        double outline=ProceduralNucleus.silhouetteRadius(angle);
        if(front)return outline-.27+.32*fraction;
        double trailing=.5+.5*Math.cos(angle-TAIL_ANGLE);
        double width=.74+.68*trailing;
        double turbulence=.88+.12*noise(Math.cos(angle)*6+seconds*.2,Math.sin(angle)*6-seconds*.3);
        return outline-.045+fraction*width*turbulence;
    }
    static int bow(double angle,double f,double seconds,boolean front){
        double trailing=.5+.5*Math.cos(angle-TAIL_ANGLE),leading=1-trailing;
        double n=noise(Math.cos(angle)*12+f*1.9-seconds*.73,Math.sin(angle)*12+f*5.1);
        double fine=noise(Math.cos(angle)*26+f*4.5-seconds*1.65,Math.sin(angle)*26+f*8);
        if(front){
            double edge=Math.sin(Math.PI*f);
            double heat=.48+.35*leading+.17*n;
            return pack(heat,edge*edge*(.19+.47*leading)*(.70+.30*fine));
        }
        double rim=Math.exp(-sq((f-.065)/.105));
        double outer=Math.pow(1-f,2)*(.25+.75*smooth(.22,.78,n*.65+fine*.35));
        double density=clamp((.80*rim+.80*outer)*(.68+.32*leading));
        double heat=clamp(.17+.71*rim+.28*n+.09*leading-.32*f);
        return pack(heat,density*(1-smooth(.83,1,f)));
    }
    private static int pack(double heat,double density){
        int r=(int)(255*(.62+.38*smooth(0,.5,heat)));
        int g=(int)(12+238*Math.pow(heat,2.1)),b=(int)(4+210*Math.pow(heat,5));
        return ((int)(255*clamp(density))<<24)|r<<16|g<<8|b;
    }
    private static double noise(double x,double y){
        int ix=(int)Math.floor(x),iy=(int)Math.floor(y);
        double a=smooth(0,1,x-ix),b=smooth(0,1,y-iy);
        return mix(mix(hash(ix,iy),hash(ix+1,iy),a),mix(hash(ix,iy+1),hash(ix+1,iy+1),a),b);
    }
    private static double hash(int x,int y){
        int h=x*0x1f123bb5^y*0x5f356495^0x47af939b;h^=h>>>16;h*=0x7feb352d;h^=h>>>15;h*=0x846ca68b;h^=h>>>16;
        return (h&0x7fffffff)/2147483647.0;
    }
    private static double sq(double x){return x*x;}
    private static double clamp(double v){return Math.max(0,Math.min(1,v));}
    private static double smooth(double a,double b,double x){double t=clamp((x-a)/(b-a));return t*t*(3-2*t);}
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
}

package com.frozendragon.thelasthorizon.apocalypse;

/** Optional Aether cinematic, independent of all Aether code or registries. */
public final class AetherCollapseSequence {
    public static final int DURATION_TICKS=400;
    public record Frame(double darkness,double warmth,double shake,double flash,
                        double waveAngle,double waveAlpha,double scar,double storm){}
    public static final Frame STABLE=new Frame(0,0,0,0,0,0,1,0);
    private AetherCollapseSequence(){}

    public static boolean shouldStart(ImpactSequence.Phase before,ImpactSequence.Phase after,boolean installed,String dimension){
        return installed&&"aether:the_aether".equals(dimension)
                &&before==ImpactSequence.Phase.IMPACTING&&after==ImpactSequence.Phase.EXTINCT;
    }

    public static Frame sample(double ticks){
        if(ticks<0||ticks>=DURATION_TICKS)return STABLE;
        double t=ticks/20;
        double dark=.56*smooth(0,2.8,t)*(1-smooth(5,17,t));
        double warm=smooth(2.4,5.5,t)*(1-smooth(9,19,t));
        double shake=.14*pulse(0,2.4,4,t)+.91*pulse(2.7,3.4,7.1,t)+.25*pulse(6,7.5,12,t);
        double flash=.52*pulse(2.7,3.15,4.8,t)+.14*pulse(6.2,6.8,8.4,t);
        double waveAngle=.04+2.24*smooth(2.7,7.3,t);
        double waveAlpha=.77*pulse(2.7,3.45,7.3,t);
        double scar=smooth(4.2,11.5,t);
        double storm=smooth(4.4,6,t)*(1-smooth(9,15,t));
        return new Frame(dark,warm,Math.min(1,shake),flash,waveAngle,waveAlpha,scar,storm);
    }
    private static double pulse(double a,double b,double c,double t){return smooth(a,b,t)*(1-smooth(b,c,t));}
    private static double smooth(double a,double b,double t){
        double x=Math.max(0,Math.min(1,(t-a)/(b-a)));
        return x*x*(3-2*x);
    }
}

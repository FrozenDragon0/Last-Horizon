package com.frozendragon.thelasthorizon.apocalypse;

/** One-time crimson twilight in the optional Twilight Forest dimension. */
public final class TwilightCollapseSequence {
    public static final int DURATION_TICKS=400;
    public record Frame(double darkness,double crimson,double shake,double flash,
                        double frontElevation,double frontAlpha,double echoElevation,double echoAlpha,double embers){}
    public static final Frame STABLE=new Frame(0,0,0,0,0,0,0,0,0);
    private TwilightCollapseSequence(){}

    public static boolean shouldStart(ImpactSequence.Phase previous,ImpactSequence.Phase next,boolean installed,String dimension){
        return installed&&"twilightforest:twilight_forest".equals(dimension)
                &&previous==ImpactSequence.Phase.IMPACTING&&next==ImpactSequence.Phase.EXTINCT;
    }
    public static Frame sample(double ticks){
        if(ticks<0||ticks>=DURATION_TICKS)return STABLE;
        double t=ticks/20;
        double dark=.52*smooth(0,2.5,t)*(1-smooth(5,17,t));
        double red=smooth(1.9,4.8,t)*(1-smooth(9,20,t));
        double shake=Math.min(1,.16*pulse(0,2.3,4,t)+.96*pulse(2.45,3.25,7.1,t)+.32*pulse(6,7.15,12.5,t));
        double flash=.48*pulse(2.45,3,4.55,t)+.14*pulse(6.15,6.7,8.7,t);
        double front=-.16+1.30*smooth(2.65,7.8,t);
        double frontAlpha=.78*pulse(2.65,3.65,7.8,t);
        double echo=-.12+1.12*smooth(5.65,10.8,t);
        double echoAlpha=.40*pulse(5.65,6.7,10.8,t);
        double embers=smooth(3.8,6,t)*(1-smooth(10,19,t));
        return new Frame(dark,red,shake,flash,front,frontAlpha,echo,echoAlpha,embers);
    }
    private static double pulse(double start,double peak,double end,double t){return smooth(start,peak,t)*(1-smooth(peak,end,t));}
    private static double smooth(double a,double b,double t){
        double x=Math.max(0,Math.min(1,(t-a)/(b-a)));
        return x*x*(3-2*x);
    }
}

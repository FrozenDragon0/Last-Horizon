package com.frozendragon.thelasthorizon.apocalypse;

/** Pure client cinematic timeline: no simulation or damage. Elapsed time is
 * measured from the authoritative IMPACTING -> EXTINCT transition. */
public final class EndCollapseSequence {
    public static final int DURATION_TICKS=400;
    public record Frame(double length,double width,double reveal,double separation,
                        double storm,double shake,double flash,double shockRadius,double shockAlpha) {}
    public static final Frame STABLE=new Frame(1,1,1,1,0,0,0,0,0);
    private EndCollapseSequence(){}
    public static boolean shouldStart(ImpactSequence.Phase previous,ImpactSequence.Phase incoming,boolean inEnd){
        return inEnd&&previous==ImpactSequence.Phase.IMPACTING&&incoming==ImpactSequence.Phase.EXTINCT;
    }
    public static Frame sample(double ticks){
        if(ticks<0||ticks>=DURATION_TICKS)return STABLE;
        double s=ticks/20;
        double length=smooth(3,5.8,s);
        double width=smooth(3.25,8.5,s);
        // A long, thin fissure first, then the sides pull apart.
        width*=.30+.70*smooth(4.7,8.5,s);
        double reveal=smooth(7.4,10.3,s);
        double separate=smooth(8,12,s)+.24*pulse(10,12,15,s);
        double storm=smooth(3,5,s)*(1-smooth(12,20,s));
        // Buildup, heavy shock, a second jolt as the planet breaks, then decay.
        double shake=.15*pulse(0,2.5,4,s)+.88*pulse(2.3,3.1,7.8,s)
                +.38*pulse(7.5,8.6,13.5,s)+.10*pulse(11.5,13,20,s);
        double flash=.42*pulse(2.5,2.85,4.1,s)+.16*pulse(7.6,8.15,9.5,s);
        double shock=smooth(2.55,5.7,s);
        double shockAlpha=.60*pulse(2.55,3.1,5.7,s);
        return new Frame(length,width,reveal,separate,storm,Math.min(1,shake),flash,8+130*shock,shockAlpha);
    }
    private static double pulse(double start,double peak,double end,double t){
        return smooth(start,peak,t)*(1-smooth(peak,end,t));
    }
    private static double smooth(double a,double b,double t){
        double x=Math.max(0,Math.min(1,(t-a)/(b-a)));
        return x*x*(3-2*x);
    }
}

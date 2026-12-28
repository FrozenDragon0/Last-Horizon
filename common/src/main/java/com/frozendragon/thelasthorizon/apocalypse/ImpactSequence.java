package com.frozendragon.thelasthorizon.apocalypse;

/** The deadline follows dayTime; once contact begins it cannot be reversed. */
public final class ImpactSequence {
    public static final int FADE_TICKS = 180;
    public static final int IMPACT_TICKS = 200;
    public enum Phase { APPROACHING, IMPACTING, EXTINCT }
    public record Snapshot(Phase phase, int elapsed) {
        public Snapshot {
            elapsed = phase == Phase.APPROACHING ? 0 : phase == Phase.EXTINCT
                    ? IMPACT_TICKS : Math.max(0, Math.min(IMPACT_TICKS - 1, elapsed));
        }
    }
    public static final Snapshot INITIAL = new Snapshot(Phase.APPROACHING, 0);
    private ImpactSequence() {}

    public static Snapshot advance(Snapshot state, long dayTime, int extinctionDay) {
        return switch (state.phase()) {
            case APPROACHING -> ApocalypseClock.hasReachedExtinction(dayTime, extinctionDay)
                    ? new Snapshot(Phase.IMPACTING, 0) : state;
            case IMPACTING -> state.elapsed() + 1 >= IMPACT_TICKS
                    ? new Snapshot(Phase.EXTINCT, IMPACT_TICKS)
                    : new Snapshot(Phase.IMPACTING, state.elapsed() + 1);
            case EXTINCT -> state;
        };
    }
    public record Visual(float scale,float white,float thermal,float shake,float fireball,float wave,float waveAlpha){}
    public static Visual visual(double tick){
        double t=Math.max(0,Math.min(IMPACT_TICKS,tick))/20;
        float scale=(float)(1+8*Math.pow(Math.min(1,t/6.8),2.25));
        float thermal=(float)(smooth(0,4.8,t)*(.85+.15*smooth(5,7,t)));
        float white=(float)smooth(6.8,9,t);
        float shake=(float)Math.min(1,.22*smooth(0,2.5,t)+.54*smooth(2.2,5,t)+.28*pulse(4.9,5.5,8.8,t));
        shake*=1-(float)smooth(8.2,9,t);
        float fireball=(float)smooth(3.1,7.8,t);
        float wave=(float)(.08+2.67*smooth(5,8.8,t));
        float waveAlpha=(float)(.9*pulse(5,5.75,8.8,t));
        return new Visual(scale,white,thermal,shake,fireball,wave,waveAlpha);
    }
    private static double smooth(double a,double b,double t){
        double x=Math.max(0,Math.min(1,(t-a)/(b-a)));return x*x*(3-2*x);
    }
    private static double pulse(double a,double b,double c,double t){return smooth(a,b,t)*(1-smooth(b,c,t));}
    public static float whiteOpacity(float elapsed) {return visual(elapsed).white();}
    public static float cometScale(float elapsed) {return visual(elapsed).scale();}
}

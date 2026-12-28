package com.frozendragon.thelasthorizon.client;

/** Camera-independent shape of the dimensional tear, in sky-plane coordinates.
 * All phases are periodic, including the animated edge at the clock wrap. */
final class EndRiftAperture {
    static final double TAU=Math.PI*2;
    static final int SEGMENTS=192;
    private static final double TILT=.39;
    private EndRiftAperture(){}

    static double radius(double angle,double time){
        double a=angle-TILT;
        double c=Math.cos(a),s=Math.sin(a);
        double base=1/Math.sqrt(c*c/(73*73)+s*s/(46*46));
        double tips=1+.24*Math.pow(Math.abs(c),14);
        double teeth=.046*Math.sin(7*a+.5)+.034*Math.sin(13*a+2)
                +.022*Math.sin(29*a-1)+.017*Math.sin(47*a+3);
        double ripple=.025*Math.sin(9*a-time*9)+.014*Math.sin(23*a+time*17);
        return base*tips*(1+teeth+ripple);
    }

    static double energy(double angle,double time){
        double wave=.5+.5*Math.sin(6*angle-time*15);
        double flicker=.5+.5*Math.sin(17*angle+time*26);
        return .35+.45*wave*wave+.20*flicker;
    }

    static double containedRadius(double angle,double time,double desired,double margin){
        return Math.min(desired,Math.max(0,radius(angle,time)-margin));
    }
}

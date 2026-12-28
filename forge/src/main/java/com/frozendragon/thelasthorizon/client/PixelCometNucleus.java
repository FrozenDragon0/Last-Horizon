package com.frozendragon.thelasthorizon.client;

/** Original low-resolution pixel-art surface for the parent comet only.
 * The same silhouette as the existing nucleus keeps its plasma envelope
 * aligned. All colors and cracks are authored procedurally, not sampled
 * from a vanilla texture or a photographic asset. */
final class PixelCometNucleus {
    static final int SIZE=128;
    private static final double FILL=ProceduralNucleus.NOMINAL_RADIUS/ProceduralNucleus.HALF_EXTENT;
    private static final int[] STONE={
        0x292a2d,0x34363a,0x414348,0x4c4e52,0x585a5e,0x65676b,
        0x727478,0x7d7f82,0x898b8e,0x97999a,0xa7a9a8,0xb7b8b5
    };
    // Broad shallow cavities rather than realistic high-frequency relief.
    private static final double[][] PITS={
        {-.38,.29,.24,.12},{.34,-.12,.20,.10},{.08,.51,.14,.09},
        {-.27,-.44,.17,.085},{.51,.28,.12,.075},{.12,-.52,.11,.06},{-.56,-.12,.12,.07}
    };
    private PixelCometNucleus(){}

    static int[] rock(){
        int[] pixels=new int[SIZE*SIZE];
        for(int py=0;py<SIZE;py++)for(int px=0;px<SIZE;px++){
            double x=coordinate(px),y=-coordinate(py);
            double angle=Math.atan2(y,x),r=Math.hypot(x,y),outline=ProceduralNucleus.silhouetteRadius(angle);
            if(r>=outline)continue;
            double z=Math.sqrt(Math.max(0,1-sq(r/outline)));
            double bulk=noise(x*3.2+5,y*3.2-8,81);
            double cluster=noise(x*10.5,y*10.5,99);
            // Two-frequency granular structure: larger clusters plus a
            // restrained pixel-scale variation, like hand-painted stone.
            double grain=noise(x*26,y*26,129);
            double pixel=hash(px,py,221);
            double ridge=1-Math.abs(noise(x*6.2+3,y*8.4-1,187));
            double illumination=clamp(.53+.43*(-.62*x+.38*y+.38*z));
            double cavity=0,rim=0;
            for(double[] pit:PITS){
                double dx=x-pit[0],dy=y-pit[1];
                double d=Math.hypot(dx,dy*1.16)/pit[2];
                d+=.12*noise(x*24,y*24,(int)(pit[0]*200)+492);
                if(d<1.0){
                    double bowl=1-smooth(.52,1,d);
                    cavity+=pit[3]*(.65+.35*bowl);
                    // A blocky, lit upper-left lip and a dark opposite wall.
                    double facing=(-dx*.68+dy*.60)/pit[2];
                    rim+=pit[3]*Math.max(-.45,Math.min(.75,facing))*(1-smooth(.88,1.18,d))*smooth(.47,.83,d)*1.65;
                }else if(d<1.22){
                    rim+=pit[3]*Math.max(0,(-dx*.68+dy*.60)/pit[2])*(1-smooth(1,1.22,d));
                }
            }
            double value=illumination+.16*bulk+.12*cluster+.065*grain+.045*pixel+.035*ridge-cavity*1.35+rim;
            // Darken the right/bottom side without airbrushed gradients.
            value-=.13*smooth(.73,1,r/outline)*(.5+.5*Math.cos(angle-.6));
            int shade=(int)Math.round(clamp(value)* (STONE.length-1));
            pixels[py*SIZE+px]=0xff000000|STONE[shade];
        }
        return pixels;
    }

    static int[] heat(){
        int[] pixels=new int[SIZE*SIZE];
        for(int py=0;py<SIZE;py++)for(int px=0;px<SIZE;px++){
            double x=coordinate(px),y=-coordinate(py),angle=Math.atan2(y,x);
            double radius=Math.hypot(x,y),outline=ProceduralNucleus.silhouetteRadius(angle);
            if(radius>=outline)continue;
            double leading=.5-.5*Math.cos(angle-CometPlasmaField.TAIL_ANGLE);
            double wx=x+.064*noise(x*4.5+17,y*4.5,312),wy=y+.064*noise(x*4.5,y*4.5+22,316);
            double fault=Math.abs(noise(wx*5.3,wy*5.3,391)+.18*noise(wx*17,wy*17,421));
            double active=.45+.55*smooth(-.5,.6,noise(x*4+3,y*4,612));
            // Discrete one-to-two texel lava streaks. Broader dark-orange
            // shoulders and scattered heated edge pixels give them depth.
            double rim=smooth(.82,1,radius/outline)*(.2+.8*leading);
            double patch=smooth(.16,.65,noise(x*15+2,y*15-8,644));
            int color=0,alpha=0;
            if(fault<.036*active){
                color=hash(px,py,691)>.33?0xffdc85:0xffa23c;
                alpha=210;
            }else if(fault<.078*active){
                color=0xe96c25;alpha=150;
            }else if(fault<.12*active){
                color=0x9c4221;alpha=68;
            }else if(rim*patch>.36){
                color=rim*patch>.65?0xe77c32:0xb8572a;
                alpha=(int)(rim*patch*145);
            }
            pixels[py*SIZE+px]=alpha<<24|color;
        }
        return pixels;
    }

    private static double coordinate(int p){return (2*(p+.5)/SIZE-1)/FILL;}
    private static double noise(double x,double y,int seed){
        int ix=(int)Math.floor(x),iy=(int)Math.floor(y);
        double a=smooth(0,1,x-ix),b=smooth(0,1,y-iy);
        return mix(mix(hash(ix,iy,seed),hash(ix+1,iy,seed),a),
                mix(hash(ix,iy+1,seed),hash(ix+1,iy+1,seed),a),b);
    }
    private static double hash(int x,int y,int seed){
        int h=x*0x1f123bb5^y*0x5f356495^seed*0x632be59b;
        h^=h>>>16;h*=0x7feb352d;h^=h>>>15;h*=0x846ca68b;h^=h>>>16;
        return (h&0x7fffffff)/1073741823.5-1;
    }
    private static double clamp(double v){return Math.max(0,Math.min(1,v));}
    private static double sq(double x){return x*x;}
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    private static double smooth(double a,double b,double x){double t=clamp((x-a)/(b-a));return t*t*(3-2*t);}
}

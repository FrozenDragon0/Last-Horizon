package com.frozendragon.thelasthorizon.client;

import java.util.Random;

/** Pure Java, deterministic transparent images of the ruptured Overworld.
 * All geology, glowing fault lines and the dimensional corona are generated
 * from math, not external image assets. */
final class ProceduralEndRift {
    static final int SIZE = 1024;
    static final double PLANET_RADIUS = 0.51;
    private static final double[][] PLATES = plates(19, 0x5419bcL);
    record Part(int id,int x,int y,int width,int height,double cx,double cy,int[] crust,int[] magma) {}
    private record Pixel(int owner,int crust,int magma) {}
    private ProceduralEndRift() {}

    /** Split the original spherical Voronoi geology into independently movable,
     * tightly cropped plates. A separate emissive mask follows the true faults. */
    static Part[] generateParts(){
        int n=SIZE*SIZE;
        byte[] owners=new byte[n];
        java.util.Arrays.fill(owners,(byte)-1);
        int[] crust=new int[n],magma=new int[n];
        int[] minX=new int[PLATES.length],minY=new int[PLATES.length],maxX=new int[PLATES.length],maxY=new int[PLATES.length],count=new int[PLATES.length];
        double[] sumX=new double[PLATES.length],sumY=new double[PLATES.length];
        java.util.Arrays.fill(minX,SIZE);java.util.Arrays.fill(minY,SIZE);
        for(int py=0;py<SIZE;py++)for(int px=0;px<SIZE;px++){
            double x=(2*(px+.5)/SIZE-1)/PLANET_RADIUS;
            double y=(1-2*(py+.5)/SIZE)/PLANET_RADIUS;
            Pixel p=planetPixel(x,y,Math.hypot(x,y),Math.atan2(y,x));
            if(p.owner<0||(p.crust>>>24)==0)continue;
            int id=p.owner,index=py*SIZE+px;owners[index]=(byte)id;crust[index]=p.crust;magma[index]=p.magma;
            minX[id]=Math.min(minX[id],px);minY[id]=Math.min(minY[id],py);
            maxX[id]=Math.max(maxX[id],px);maxY[id]=Math.max(maxY[id],py);
            count[id]++;sumX[id]+=px+.5;sumY[id]+=py+.5;
        }
        java.util.ArrayList<Part> parts=new java.util.ArrayList<>();
        for(int id=0;id<PLATES.length;id++){
            if(count[id]==0)continue;
            // Transparent border prevents filtered texture edges from repeating.
            int x0=Math.max(0,minX[id]-2),y0=Math.max(0,minY[id]-2);
            int w=Math.min(SIZE,maxX[id]+3)-x0,h=Math.min(SIZE,maxY[id]+3)-y0;
            int[] c=new int[w*h],m=new int[w*h];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                int src=(y+y0)*SIZE+x+x0;
                if(owners[src]==id){c[y*w+x]=crust[src];m[y*w+x]=magma[src];}
            }
            parts.add(new Part(id,x0,y0,w,h,sumX[id]/count[id],sumY[id]/count[id],c,m));
        }
        return parts.toArray(Part[]::new);
    }

    private static Pixel planetPixel(double x, double y, double r, double a) {
        if (r > 1.045) return new Pixel(-1,0,0);
        double c = Math.cos(a), s = Math.sin(a);
        double boundary = 1 + .012*noise(c*11,s*11,15) + .010*noise(c*4,s*4,71)
                + .008*Math.sin(5*a+.3);
        double coverage = clamp((boundary-r)*SIZE*PLANET_RADIUS*.5+.5);
        if (coverage <= 0) return new Pixel(-1,0,0);
        double sx=x/boundary, sy=y/boundary;
        double z=Math.sqrt(Math.max(0,1-sx*sx-sy*sy));
        // Warped 3-D plate boundaries follow the curved surface. Distances to
        // the two nearest seeds give genuine branching Voronoi fault lines.
        double wx = sx + .085*noise(x*4.1+17,y*4.1-8,111) + .025*noise(x*14,y*14,77);
        double wy = sy + .085*noise(x*4.3-5,y*4.3+21,113) + .025*noise(x*15,y*15,91);
        double wz = z + .065*noise(x*5+70,y*5-4,115);
        double len = Math.sqrt(wx*wx+wy*wy+wz*wz);
        wx/=len; wy/=len; wz/=len;
        int first=0, second=0;
        double d1=Double.MAX_VALUE,d2=Double.MAX_VALUE;
        for (int i=0;i<PLATES.length;i++) {
            double[] p=PLATES[i];
            double d=sq(wx-p[0])+sq(wy-p[1])+sq(wz-p[2]);
            if(d<d1){d2=d1;second=first;d1=d;first=i;}
            else if(d<d2){d2=d;second=i;}
        }
        double[] p=PLATES[first], q=PLATES[second];
        double separation=Math.sqrt(sq(p[0]-q[0])+sq(p[1]-q[1])+sq(p[2]-q[2]));
        double fault=(d2-d1)/(2*Math.max(.001,separation));
        double large = noise(x*5.2+9,y*5.2+1,6);
        double mid = noise(x*17.5,y*17.5,48);
        double grain = noise(x*71,y*71,15);
        double fine = noise(x*190,y*190,165);
        // One dominant tear breaks much more of the eastern hemisphere.
        // Width changes across the fractures rather than forming equal cells.
        double rupture=Math.exp(-sq((x-.43)/.43)-sq((y-.08)/.91));
        double width=(.009+.005*large+.004*mid) * (1+5.8*rupture)
                * clamp(.82+.31*noise(x*9,y*9,207));
        // The wide main rupture reveals a white-hot interior. Fine distortions
        // and lower-amplitude seams keep the cracks from looking geometrical.
        double core=1-smooth(width*.40,width*1.05,fault);
        double hotEdge=Math.exp(-fault/Math.max(.005,width*1.85));
        double sparks = Math.pow(clamp(.65+.55*noise(x*36+2,y*36,201)),3);
        double hair = Math.abs(noise(x*17.5+large,y*17.5-mid,182));
        double hairGlow=(1-smooth(.012,.055,hair))*clamp(.16+.65*large+.52*hotEdge+rupture*.4)*.65;
        double ridged=1-Math.abs(noise(x*11+mid*.65,y*11+large*.8,27));
        double rock=clamp(.47+.20*large+.17*mid+.12*grain+.08*fine+.14*ridged);
        // Directional slope lighting adds rough, rocky relief to each plate.
        double hx=(rockHeight(x+.005,y)-rockHeight(x-.005,y))/.01;
        double hy=(rockHeight(x,y+.005)-rockHeight(x,y-.005))/.01;
        double nx=sx-hx*z*.70, ny=sy-hy*z*.70;
        double nl=Math.sqrt(nx*nx+ny*ny+z*z);
        double light=clamp(.10+.74*Math.max(0,(nx*.48+ny*.61+z*.44)/Math.max(.01,nl)));
        double rim= Math.pow(1-z,3.5) * (.37+.30*noise(x*28,y*28,191));
        double crust=rock*light;
        double red=11+119*crust+50*rim+172*hotEdge+104*hairGlow;
        double green=9+86*crust+15*rim+54*hotEdge+38*hairGlow;
        double blue=12+69*crust+7*rim+8*hotEdge+12*hairGlow;
        // Lava contains cooler red pockets and brighter liquid streaks.
        double molten=clamp(.56+.27*mid+.16*grain+.22*sparks);
        red=mix(red,255,core);
        green=mix(green,86+169*Math.pow(molten,.85),core);
        blue=mix(blue,10+231*Math.pow(molten,2.2),core);
        // Separate the crust at the actual nearest-plate boundaries.
        // The underlying glow is independently composited, never painted over space.
        double edgeCoverage=smooth(.001,.009,fault);
        double opacity=coverage*edgeCoverage;
        double lava=Math.max(core,hotEdge*.58);
        // Leave the bright core to the animated emissive layer, so a
        // passing heat wave really changes the luminous cracks.
        red*=1-.32*lava;green*=1-.62*lava;blue*=1-.48*lava;
        return new Pixel(first,argb(opacity,red,green,blue),
                argb(opacity*lava,255,65+190*molten,12+105*molten*molten));
    }

    private static double rockHeight(double x,double y) {
        return .036*noise(x*5.2+9,y*5.2+1,6)+.018*noise(x*17.5,y*17.5,48)
                +.005*noise(x*71,y*71,15)+.0012*noise(x*190,y*190,165);
    }

    private static double[][] plates(int count,long seed) {
        Random random=new Random(seed);
        double[][] result=new double[count][3];
        for(int i=0;i<count;i++){
            double h=1-2*(i+.5)/count;
            double a=i*2.399963229728653 + (random.nextDouble()-.5)*.63;
            h=Math.max(-.98,Math.min(.98,h+(random.nextDouble()-.5)*.14));
            double r=Math.sqrt(1-h*h);
            result[i][0]=r*Math.cos(a);result[i][1]=h;result[i][2]=r*Math.sin(a);
        }
        return result;
    }

    private static double noise(double x,double y,int seed){
        int ix=(int)Math.floor(x), iy=(int)Math.floor(y);
        double fx=x-ix,fy=y-iy;
        fx=fx*fx*(3-2*fx);fy=fy*fy*(3-2*fy);
        return mix(mix(hash(ix,iy,seed),hash(ix+1,iy,seed),fx),
                mix(hash(ix,iy+1,seed),hash(ix+1,iy+1,seed),fx),fy);
    }
    private static double hash(int x,int y,int seed){
        int n=x*0x1f123bb5 ^ y*0x5f356495 ^ seed*0x632be59b;
        n ^= n >>> 16; n *= 0x7feb352d; n ^= n >>> 15; n *= 0x846ca68b; n ^= n >>> 16;
        return (n&0x7fffffff)/1073741823.5-1;
    }
    private static double sq(double x){return x*x;}
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    private static double clamp(double x){return Math.max(0,Math.min(1,x));}
    private static double smooth(double a,double b,double x){double t=clamp((x-a)/(b-a));return t*t*(3-2*t);}
    private static int color(double x){return (int)Math.round(Math.max(0,Math.min(255,x)));}
    private static int argb(double a,double r,double g,double b){return color(a*255)<<24|color(r)<<16|color(g)<<8|color(b);}
}

package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.EndCollapseSequence;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.Random;

/** The destroyed Overworld, seen through a distant, non-traversable dimensional
 * tear in the End's sky. Celestial projection is camera-relative, so islands
 * and towers occlude it normally and moving around cannot reach the rift. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class EndRiftRenderer {
    private static final double DISTANCE=100;
    private static final double EXTENT=48;
    private static final double TAU=Math.PI*2;
    // Only altered inside render(), then restored in finally.
    private static double lengthScale=1,widthScale=1;
    private static final double TILT_COS=Math.cos(.39),TILT_SIN=Math.sin(.39);
    private static final Vec3 DIRECTION=direction(315,42);
    private static final Vec3 CENTER=DIRECTION.scale(DISTANCE);
    private static final Vec3 RIGHT=DIRECTION.cross(new Vec3(0,1,0)).normalize();
    private static final Vec3 UP=RIGHT.cross(DIRECTION).normalize();

    private record Fragment(double angle,double radius,double size,double aspect,double phase,double speed,double roll) {}
    private record Spark(double angle,double radius,double size,double phase,double speed) {}
    private static final Fragment[] FRAGMENTS=fragments();
    private static final Spark[] SPARKS=sparks();
    private record RiftStar(double angle,double fraction,double size,double phase) {}
    private static final RiftStar[] RIFT_STARS=riftStars();
    private static final int[][] FIRE_COLORS=new int[RiftInferno.RINGS+1][RiftInferno.ANGLES+1];
    private static final double[] FIRE_COS=new double[RiftInferno.ANGLES+1],FIRE_SIN=new double[RiftInferno.ANGLES+1];
    static{
        for(int i=0;i<=RiftInferno.ANGLES;i++){
            double a=(i%RiftInferno.ANGLES)*TAU/RiftInferno.ANGLES;
            FIRE_COS[i]=Math.cos(a);FIRE_SIN[i]=Math.sin(a);
        }
    }
    private EndRiftRenderer(){}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_SKY) return;
        ClientLevel level=Minecraft.getInstance().level;
        if(level==null || !Level.END.equals(level.dimension())) return;
        if(!ImpactClientState.extinct()){
            // Warm the cached planet textures during the Overworld's impact
            // fade, avoiding a first-use texture upload during the shockwave.
            if(ImpactClientState.impacting()){
                int previous=RenderSystem.getShaderTexture(0);
                try{EndRiftTexture.ensure();}
                finally{RenderSystem.setShaderTexture(0,previous);}
            }
            return;
        }
        if(event.getCamera().getFluidInCamera()!=FogType.NONE) return;
        if(event.getCamera().getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS)||living.hasEffect(MobEffects.DARKNESS))) return;

        // Two-minute phase loop. Faster harmonics animate energy every few
        // seconds while debris drifts more slowly; pausing stops the motion.
        double seconds=(level.getGameTime()+(double)event.getPartialTick())/20.0;
        double time=((level.getGameTime()%2400L)+event.getPartialTick())/2400.0*TAU;
        EndCollapseSequence.Frame collapse=EndCollapseClient.frame(event.getPartialTick());
        if(collapse.length()<=0&&collapse.shockAlpha()<=0)return;
        Matrix4f pose=event.getPoseStack().last().pose();
        int oldTexture=RenderSystem.getShaderTexture(0);
        float oldFogStart=RenderSystem.getShaderFogStart(),oldFogEnd=RenderSystem.getShaderFogEnd();
        // A sky object must remain visible at every terrain render distance.
        RenderSystem.setShaderFogStart(1000000F);
        RenderSystem.setShaderFogEnd(1000001F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1,1,1,1);

        try {
            BufferBuilder buffer=Tesselator.getInstance().getBuilder();
            if(collapse.shockAlpha()>0)drawShockwave(buffer,pose,collapse);
            if(collapse.length()<=0)return;
            lengthScale=Math.max(.001,collapse.length());
            widthScale=Math.max(.001,collapse.width());
            drawInterior(buffer,pose,time);
            if(collapse.reveal()>0){
                EndRiftTexture.Plate[] plates=EndRiftTexture.ensure();
                RenderSystem.setShaderColor(1,1,1,(float)collapse.reveal());
                drawInferno(buffer,pose,time,seconds);

                // Subtle embers and hot halos behind the planet and its fragments.
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                buffer.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
                for(Spark spark:SPARKS){
                    double a=spark.angle+Math.sin(time*spark.speed+spark.phase)*.10;
                    double r=EndRiftAperture.containedRadius(a,time,spark.radius+1.5*Math.sin(time*5+spark.phase),2);
                    double x=Math.cos(a)*r,y=Math.sin(a)*r;
                    double pulse=.40+.60*Math.pow(.5+.5*Math.sin(time*22+spark.phase),2);
                    glow(buffer,pose,x,y,spark.size*(.7+.5*pulse),1,.34F,.08F,(float)(pulse*.72),6);
                    glow(buffer,pose,x,y,spark.size*.28,1,.85F,.48F,(float)(pulse*.9),6);
                }
                for(Fragment fragment:FRAGMENTS) {
                    double a=angle(fragment,time),r=radius(fragment,time);
                    double x=Math.cos(a)*r, y=Math.sin(a)*r;
                    glow(buffer,pose,x,y,fragment.size*1.48,1,.20F,.045F,.27F,12);
                }
                BufferUploader.drawWithShader(buffer.end());

                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                drawPlates(buffer,pose,plates,time,seconds,collapse.separation());

                // Reuse the existing procedural rock relief, with a warmer
                // scorched tint. These orbiting fragments have no server entities.
                RenderSystem.setShaderTexture(0,NucleusTexture.get());
                buffer.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                for(Fragment fragment:FRAGMENTS){
                    double a=angle(fragment,time),r=radius(fragment,time);
                    double x=Math.cos(a)*r,y=Math.sin(a)*r;
                    double roll=fragment.roll+.85*Math.sin(time*fragment.speed+fragment.phase);
                    float heat=(float)(.70+.16*Math.sin(fragment.phase+time*5));
                    sprite(buffer,pose,x,y,fragment.size,fragment.size*fragment.aspect,roll,
                            heat,heat*.58F,heat*.40F,1,3);
                }
                BufferUploader.drawWithShader(buffer.end());
            }
            RenderSystem.setShaderColor(1,1,1,1);
            drawRim(buffer,pose,time,seconds,collapse.storm());
        } finally {
            lengthScale=widthScale=1;
            RenderSystem.setShaderTexture(0,oldTexture);
            RenderSystem.setShaderFogStart(oldFogStart);
            RenderSystem.setShaderFogEnd(oldFogEnd);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1,1,1,1);
        }
    }

    private static double angle(Fragment f,double t){return f.angle+.22*Math.sin(t*f.speed+f.phase);}
    private static double radius(Fragment f,double t){return EndRiftAperture.containedRadius(angle(f,t),t,
            f.radius+2.6*Math.sin(t*(f.speed+1)+f.phase),f.size*1.48+2);}

    private static RiftStar[] riftStars(){
        Random random=new Random(0xa812f3L);
        RiftStar[] stars=new RiftStar[126];
        for(int i=0;i<stars.length;i++){
            stars[i]=new RiftStar(random.nextDouble()*TAU,.20+.75*random.nextDouble(),
                    .10+Math.pow(random.nextDouble(),3)*.44,random.nextDouble()*TAU);
        }
        return stars;
    }

    private static void drawInterior(BufferBuilder b,Matrix4f pose,double time){
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        b.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
        // A separate dark sky visible through the tear, not an aura on the rock.
        for(int i=0;i<EndRiftAperture.SEGMENTS;i++){
            double a=i*TAU/EndRiftAperture.SEGMENTS,c=(i+1)*TAU/EndRiftAperture.SEGMENTS;
            vertex(b,pose,0,0).color(.012F,.009F,.028F,.99F).endVertex();
            polar(b,pose,a,time,.68,.022F,.018F,.063F,.99F);
            polar(b,pose,c,time,.68,.022F,.018F,.063F,.99F);
            bandSegment(b,pose,a,c,time,.68,1.0,.022F,.018F,.063F,.99F,.16F,.045F,.24F,.99F);
        }
        for(RiftStar star:RIFT_STARS){
            double a=star.angle+.018*Math.sin(time*2+star.phase);
            double r=EndRiftAperture.radius(a,time)*star.fraction;
            double x=Math.cos(a)*r,y=Math.sin(a)*r;
            float pulse=(float)(.25+.65*Math.pow(.5+.5*Math.sin(time*12+star.phase),2));
            glow(b,pose,x,y,star.size*2,.36F,.31F,1,pulse*.33F,8);
            glow(b,pose,x,y,star.size,.82F,.88F,1,pulse,6);
        }
        BufferUploader.drawWithShader(b.end());
    }

    private static void drawRim(BufferBuilder b,Matrix4f pose,double time,double seconds,double storm){
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        b.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
        for(int i=0;i<EndRiftAperture.SEGMENTS;i++){
            double a=i*TAU/EndRiftAperture.SEGMENTS,c=(i+1)*TAU/EndRiftAperture.SEGMENTS;
            float e=(float)EndRiftAperture.energy((a+c)*.5,time);
            // Feathered purple light on both sides of a sharply torn white-violet lip.
            bandSegment(b,pose,a,c,time,.83,.955,.30F,.06F,.63F,0,.37F,.09F,.86F,.30F*e);
            bandSegment(b,pose,a,c,time,.955,.992,.37F,.09F,.86F,.30F*e,.67F,.30F,1,.87F);
            bandSegment(b,pose,a,c,time,.992,1.008,.82F,.69F,1,.94F,.62F,.33F,1,.92F);
            bandSegment(b,pose,a,c,time,1.008,1.042,.60F,.20F,1,.69F,.26F,.06F,.70F,.29F*e);
            bandSegment(b,pose,a,c,time,1.042,1.16,.26F,.06F,.70F,.29F*e,.26F,.06F,.70F,0);
            // Traveling intermittent hot streaks along the torn edge.
            float streak=(float)Math.pow(.5+.5*Math.sin(8*a-time*19),7);
            bandSegment(b,pose,a,c,time,.985,1.014,.83F,.94F,1,streak*.85F,1,1,1,streak*.85F);
        }
        drawLightning(b,pose,time,seconds,1);
        if(storm>0){
            drawLightning(b,pose,time,seconds+172.35,storm);
            drawLightning(b,pose,time,seconds+361.91,storm*.88);
            drawLightning(b,pose,time,seconds+700.43,storm*.72);
        }
        BufferUploader.drawWithShader(b.end());
    }

    private static void drawLightning(BufferBuilder b,Matrix4f pose,double time,double seconds,double multiplier){
        for(RiftLightning.Strike strike:RiftLightning.active(seconds,time)){
            for(RiftLightning.Path path:strike.paths()){
                var points=path.points();
                float strength=(float)(strike.alpha()*path.strength()*multiplier);
                for(int j=1;j<points.length;j++){
                    var p=points[j-1];var q=points[j];
                    double w0=.28+.72*(1-(j-1.0)/(points.length-1));
                    double w1=.28+.72*(1-j/(double)(points.length-1));
                    double scale=.5+.5*path.strength();
                    // Diffuse violet bloom, electric-blue sheath, white plasma core.
                    boltBloom(b,pose,p.x(),p.y(),q.x(),q.y(),w0*2.4*scale,w1*2.4*scale,.35F,.12F,1,strength*.36F);
                    boltBloom(b,pose,p.x(),p.y(),q.x(),q.y(),w0*.93*scale,w1*.93*scale,.49F,.32F,1,strength*.72F);
                    ribbon(b,pose,p.x(),p.y(),q.x(),q.y(),w0*.21*scale,w1*.21*scale,.91F,.94F,1,strength,strength);
                    glow(b,pose,q.x(),q.y(),w1*.8*scale,.68F,.51F,1,strength*.28F,6);
                }
            }
            double r=EndRiftAperture.radius(strike.angle(),time);
            glow(b,pose,Math.cos(strike.angle())*r,Math.sin(strike.angle())*r,4,.73F,.49F,1,(float)(strike.alpha()*multiplier)*.64F,12);
        }
    }

    /** A diffuse circular pressure wave expands away from the new tear, in
     * the sky only. It is not a physical explosion or an entity. */
    private static void drawShockwave(BufferBuilder b,Matrix4f pose,EndCollapseSequence.Frame collapse){
        double r=collapse.shockRadius(),w=5+r*.09;
        float a=(float)collapse.shockAlpha();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        b.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
        for(int i=0;i<128;i++){
            double angle=i*TAU/128,next=(i+1)*TAU/128;
            shockBand(b,pose,angle,next,Math.max(0,r-w),r,0,a);
            shockBand(b,pose,angle,next,r,r+w,a,0);
        }
        BufferUploader.drawWithShader(b.end());
    }
    private static void shockBand(BufferBuilder b,Matrix4f pose,double a,double c,double inner,double outer,float alpha0,float alpha1){
        shockVertex(b,pose,a,inner,alpha0);shockVertex(b,pose,a,outer,alpha1);shockVertex(b,pose,c,outer,alpha1);
        shockVertex(b,pose,a,inner,alpha0);shockVertex(b,pose,c,outer,alpha1);shockVertex(b,pose,c,inner,alpha0);
    }
    private static void shockVertex(BufferBuilder b,Matrix4f pose,double a,double r,float alpha){
        vertex(b,pose,Math.cos(a)*r,Math.sin(a)*r).color(.63F,.40F,1F,alpha).endVertex();
    }

    /** A polar mesh transports coherent fire features from the core outward.
     * All vertices share samples so there are no disconnected flame sprites. */
    private static void drawInferno(BufferBuilder b,Matrix4f pose,double phase,double seconds){
        for(int i=0;i<=RiftInferno.ANGLES;i++){
            double a=(i%RiftInferno.ANGLES)*TAU/RiftInferno.ANGLES;
            double aperture=EndRiftAperture.radius(a,phase);
            for(int j=0;j<=RiftInferno.RINGS;j++)
                FIRE_COLORS[j][i]=RiftInferno.sample(a,j*RiftInferno.REACH/RiftInferno.RINGS,seconds,aperture);
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        for(int j=0;j<RiftInferno.RINGS;j++)for(int i=0;i<RiftInferno.ANGLES;i++){
            fireVertex(b,pose,j,i);fireVertex(b,pose,j+1,i);
            fireVertex(b,pose,j+1,i+1);fireVertex(b,pose,j,i+1);
        }
        BufferUploader.drawWithShader(b.end());
    }

    private static void fireVertex(BufferBuilder b,Matrix4f pose,int ring,int angle){
        double r=ring*RiftInferno.REACH/RiftInferno.RINGS;
        int argb=FIRE_COLORS[ring][angle];
        vertex(b,pose,r*FIRE_COS[angle],r*FIRE_SIN[angle])
                .color(argb>>>16&255,argb>>>8&255,argb&255,argb>>>24).endVertex();
    }

    private static void drawPlates(BufferBuilder b,Matrix4f pose,EndRiftTexture.Plate[] plates,double phase,double seconds,double separation){
        // Every plate translates away from its original projected centroid,
        // preserving the original spherical geology but opening genuine gaps.
        for(var p:plates){
            drawPlate(b,pose,p,phase,seconds,separation,false);
            drawPlate(b,pose,p,phase,seconds,separation,true);
        }
    }
    private static void drawPlate(BufferBuilder b,Matrix4f pose,EndRiftTexture.Plate p,double phase,double seconds,double separation,boolean magma){
        double pixel=2*EXTENT/ProceduralEndRift.SIZE;
        double cx=p.cx()*pixel-EXTENT,cy=EXTENT-p.cy()*pixel;
        double spread=(.23+.030*Math.sin(phase*2+p.id()*1.7))*separation;
        double dx=cx*spread+.35*separation*Math.sin(phase*3+p.id()*2.3);
        double dy=cy*spread+.35*separation*Math.cos(phase*3+p.id()*1.3);
        double roll=.035*separation*Math.sin(phase*3+p.id()*2.9);
        double cos=Math.cos(roll),sin=Math.sin(roll);
        RenderSystem.setShaderTexture(0,magma?p.magma():p.crust());
        b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        int gx=Math.max(4,p.width()/24),gy=Math.max(4,p.height()/24);
        for(int y=0;y<gy;y++)for(int x=0;x<gx;x++){
            float u0=(float)x/gx,u1=(float)(x+1)/gx,v0=(float)y/gy,v1=(float)(y+1)/gy;
            plateVertex(b,pose,p,cx,cy,dx,dy,cos,sin,pixel,u0,v0,magma,seconds);
            plateVertex(b,pose,p,cx,cy,dx,dy,cos,sin,pixel,u0,v1,magma,seconds);
            plateVertex(b,pose,p,cx,cy,dx,dy,cos,sin,pixel,u1,v1,magma,seconds);
            plateVertex(b,pose,p,cx,cy,dx,dy,cos,sin,pixel,u1,v0,magma,seconds);
        }
        BufferUploader.drawWithShader(b.end());
    }
    private static void plateVertex(BufferBuilder b,Matrix4f pose,EndRiftTexture.Plate p,double cx,double cy,double dx,double dy,
                                    double cos,double sin,double pixel,float u,float v,boolean magma,double seconds){
        double x=(p.x()+u*p.width())*pixel-EXTENT,y=EXTENT-(p.y()+v*p.height())*pixel;
        double lx=x-cx,ly=y-cy;
        float alpha=1,green=1,blue=1;
        if(magma){
            // Two moving thermal waves run along the fault network.
            double t=seconds*3.2;
            double heat=.5+.5*Math.sin(x*.38+y*.28-t+.75*Math.sin(y*.40+t*.61));
            heat=.22+.78*heat*(.65+.35*Math.sin(x*.55-y*.41+t*1.4));
            heat=Math.max(.10,Math.min(1,heat));
            alpha=(float)(.20+.78*heat);green=(float)(.42+.58*heat);blue=(float)(.30+.70*heat);
        }
        vertex(b,pose,cx+dx+lx*cos-ly*sin,cy+dy+lx*sin+ly*cos).uv(u,v).color(1F,green,blue,alpha).endVertex();
    }

    private static void boltBloom(BufferBuilder b,Matrix4f pose,double x,double y,double nx,double ny,
                                  double w0,double w1,float r,float g,float blue,float alpha){
        double dx=nx-x,dy=ny-y,len=Math.hypot(dx,dy);
        if(len<1e-6)return;
        double tx=-dy/len,ty=dx/len;
        for(int side=-1;side<=1;side+=2){
            double ax=x+side*tx*w0,ay=y+side*ty*w0;
            double bx=nx+side*tx*w1,by=ny+side*ty*w1;
            vertex(b,pose,x,y).color(r,g,blue,alpha).endVertex();
            vertex(b,pose,ax,ay).color(r,g,blue,0F).endVertex();
            vertex(b,pose,bx,by).color(r,g,blue,0F).endVertex();
            vertex(b,pose,x,y).color(r,g,blue,alpha).endVertex();
            vertex(b,pose,bx,by).color(r,g,blue,0F).endVertex();
            vertex(b,pose,nx,ny).color(r,g,blue,alpha).endVertex();
        }
    }

    private static void ribbon(BufferBuilder b,Matrix4f pose,double x,double y,double nx,double ny,
                               double w0,double w1,float r,float g,float blue,float a0,float a1){
        double dx=nx-x,dy=ny-y,len=Math.hypot(dx,dy);
        if(len<1e-6)return;
        double tx=-dy/len,ty=dx/len;
        vertex(b,pose,x+tx*w0,y+ty*w0).color(r,g,blue,a0).endVertex();
        vertex(b,pose,x-tx*w0,y-ty*w0).color(r,g,blue,a0).endVertex();
        vertex(b,pose,nx+tx*w1,ny+ty*w1).color(r,g,blue,a1).endVertex();
        vertex(b,pose,x-tx*w0,y-ty*w0).color(r,g,blue,a0).endVertex();
        vertex(b,pose,nx-tx*w1,ny-ty*w1).color(r,g,blue,a1).endVertex();
        vertex(b,pose,nx+tx*w1,ny+ty*w1).color(r,g,blue,a1).endVertex();
    }

    private static void bandSegment(BufferBuilder b,Matrix4f pose,double a,double c,double time,double inner,double outer,
                                    float r0,float g0,float b0,float alpha0,float r1,float g1,float b1,float alpha1){
        polar(b,pose,a,time,inner,r0,g0,b0,alpha0);
        polar(b,pose,a,time,outer,r1,g1,b1,alpha1);
        polar(b,pose,c,time,outer,r1,g1,b1,alpha1);
        polar(b,pose,a,time,inner,r0,g0,b0,alpha0);
        polar(b,pose,c,time,outer,r1,g1,b1,alpha1);
        polar(b,pose,c,time,inner,r0,g0,b0,alpha0);
    }

    private static void polar(BufferBuilder b,Matrix4f pose,double a,double time,double fraction,
                              float r,float g,float blue,float alpha){
        double radius=EndRiftAperture.radius(a,time)*fraction;
        vertex(b,pose,Math.cos(a)*radius,Math.sin(a)*radius).color(r,g,blue,alpha).endVertex();
    }

    private static Fragment[] fragments(){
        Random r=new Random(0x52da97L);
        Fragment[] fragments=new Fragment[20];
        for(int i=0;i<fragments.length;i++){
            double a=i*TAU/fragments.length+(r.nextDouble()-.5)*.28;
            double radius=30+r.nextDouble()*23;
            double size=i==2||i==8||i==15?4.7+r.nextDouble()*2.1:.95+r.nextDouble()*2.5;
            radius=Math.max(radius,32+size+2);
            fragments[i]=new Fragment(a,radius,size,.62+r.nextDouble()*.55,r.nextDouble()*TAU,
                    1+r.nextInt(3),r.nextDouble()*TAU);
        }
        return fragments;
    }

    private static Spark[] sparks(){
        Random r=new Random(0x2ba841L);
        Spark[] result=new Spark[92];
        for(int i=0;i<result.length;i++)result[i]=new Spark(r.nextDouble()*TAU,
                26+r.nextDouble()*31,.07+r.nextDouble()*.22,r.nextDouble()*TAU,1+r.nextInt(4));
        return result;
    }

    private static void sprite(BufferBuilder b,Matrix4f pose,double cx,double cy,double w,double h,double roll,
                               float red,float green,float blue,float alpha,int grid){
        double cos=Math.cos(roll),sin=Math.sin(roll);
        for(int y=0;y<grid;y++)for(int x=0;x<grid;x++){
            float u0=(float)x/grid,u1=(float)(x+1)/grid,v0=(float)y/grid,v1=(float)(y+1)/grid;
            texVertex(b,pose,cx,cy,w,h,cos,sin,u0,v0,red,green,blue,alpha);
            texVertex(b,pose,cx,cy,w,h,cos,sin,u0,v1,red,green,blue,alpha);
            texVertex(b,pose,cx,cy,w,h,cos,sin,u1,v1,red,green,blue,alpha);
            texVertex(b,pose,cx,cy,w,h,cos,sin,u1,v0,red,green,blue,alpha);
        }
    }
    private static void texVertex(BufferBuilder b,Matrix4f pose,double cx,double cy,double w,double h,
                                  double cos,double sin,float u,float v,float red,float green,float blue,float alpha){
        double x=(2*u-1)*w,y=(1-2*v)*h;
        vertex(b,pose,cx+x*cos-y*sin,cy+x*sin+y*cos).uv(u,v).color(red,green,blue,alpha).endVertex();
    }
    private static void glow(BufferBuilder b,Matrix4f pose,double x,double y,double size,
                             float r,float g,float blue,float alpha,int segments){
        for(int i=0;i<segments;i++){
            double a=i*TAU/segments,c=(i+1)*TAU/segments;
            vertex(b,pose,x,y).color(r,g,blue,alpha).endVertex();
            vertex(b,pose,x+Math.cos(a)*size,y+Math.sin(a)*size).color(r,g,blue,0).endVertex();
            vertex(b,pose,x+Math.cos(c)*size,y+Math.sin(c)*size).color(r,g,blue,0).endVertex();
        }
    }
    private static com.mojang.blaze3d.vertex.VertexConsumer vertex(BufferBuilder b,Matrix4f pose,double x,double y){
        if(lengthScale!=1||widthScale!=1){
            double along=(x*TILT_COS+y*TILT_SIN)*lengthScale;
            double across=(-x*TILT_SIN+y*TILT_COS)*widthScale;
            x=along*TILT_COS-across*TILT_SIN;
            y=along*TILT_SIN+across*TILT_COS;
        }
        double px=CENTER.x+RIGHT.x*x+UP.x*y;
        double py=CENTER.y+RIGHT.y*x+UP.y*y;
        double pz=CENTER.z+RIGHT.z*x+UP.z*y;
        double scale=DISTANCE/Math.sqrt(px*px+py*py+pz*pz);
        return b.vertex(pose,(float)(px*scale),(float)(py*scale),(float)(pz*scale));
    }
    private static Vec3 direction(double azimuth,double elevation){
        double a=Math.toRadians(azimuth),e=Math.toRadians(elevation);
        return new Vec3(Math.sin(a)*Math.cos(e),Math.sin(e),-Math.cos(a)*Math.cos(e)).normalize();
    }
}

package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.TwilightCollapseSequence;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/** No Twilight Forest API references or required dependency. */
@Mod.EventBusSubscriber(modid=Constants.MOD_ID,bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class TwilightCollapseClient {
    private static final ResourceLocation TWILIGHT=new ResourceLocation("twilightforest","twilight_forest");
    private static int age=-1;
    private TwilightCollapseClient(){}
    static boolean installed(){return ModList.get().isLoaded("twilightforest");}
    static String dimension(){
        var level=Minecraft.getInstance().level;
        return level==null?"":level.dimension().location().toString();
    }
    static boolean inTwilight(){
        if(!installed())return false;
        var level=Minecraft.getInstance().level;
        return level!=null&&TWILIGHT.equals(level.dimension().location());
    }
    static boolean active(){return age>=0&&inTwilight();}
    static void start(){
        if(!inTwilight()||age>=0)return;
        age=0;
        sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.36F,.51F);
    }
    static void reset(){age=-1;}
    static TwilightCollapseSequence.Frame frame(double partial){
        return active()?TwilightCollapseSequence.sample(age+partial):TwilightCollapseSequence.STABLE;
    }
    private static void sound(SoundEvent sound,float volume,float pitch){
        var mc=Minecraft.getInstance();
        if(!inTwilight()||mc.player==null)return;
        mc.level.playLocalSound(mc.player.getX(),mc.player.getY(),mc.player.getZ(),
                sound,SoundSource.AMBIENT,volume,pitch,false);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END||age<0)return;
        if(!inTwilight()){reset();return;}
        if(Minecraft.getInstance().isPaused())return;
        if(++age>=TwilightCollapseSequence.DURATION_TICKS){reset();return;}
        switch(age){
            case 49 -> sound(SoundEvents.GENERIC_EXPLODE,.95F,.52F);
            case 60 -> sound(SoundEvents.LIGHTNING_BOLT_THUNDER,1.15F,.58F);
            case 122 -> sound(SoundEvents.GENERIC_EXPLODE,.65F,.69F);
            case 138 -> sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.77F,.73F);
            case 201 -> sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.34F,.82F);
            default -> {}
        }
    }
    private static double effectScale(){return Minecraft.getInstance().options.screenEffectScale().get();}
    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles event){
        if(!active())return;
        double t=(age+event.getPartialTick())/20;
        double a=frame(event.getPartialTick()).shake()*effectScale();
        // Rendered camera vibration only; never alter the controlled player.
        event.setYaw(event.getYaw()+(float)(a*(7.6*Math.sin(t*34)+2.8*Math.sin(t*56+1.1))));
        event.setPitch(event.getPitch()+(float)(a*(7.1*Math.sin(t*39+1)+2.9*Math.sin(t*63))));
        event.setRoll(event.getRoll()+(float)(a*(6.3*Math.sin(t*28+.5)+2.2*Math.sin(t*51))));
    }
    @SubscribeEvent public static void fog(ViewportEvent.ComputeFogColor event){
        if(!active()||event.getCamera().getFluidInCamera()!=FogType.NONE)return;
        if(event.getCamera().getEntity() instanceof LivingEntity living
                &&(living.hasEffect(MobEffects.BLINDNESS)||living.hasEffect(MobEffects.DARKNESS)))return;
        var f=frame(event.getPartialTick());
        double dark=1-f.darkness()*.56,red=f.crimson()*.63;
        event.setRed((float)(event.getRed()*dark*(1-red)+.74*red));
        event.setGreen((float)(event.getGreen()*dark*(1-red)+.105*red));
        event.setBlue((float)(event.getBlue()*dark*(1-red)+.13*red));
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post event){
        if(Minecraft.getInstance().screen==null)overlay(event.getGuiGraphics(),event.getPartialTick());
    }
    @SubscribeEvent public static void screen(ScreenEvent.Render.Post event){
        overlay(event.getGuiGraphics(),event.getPartialTick());
    }
    private static void overlay(GuiGraphics g,float partial){
        if(!active())return;
        var f=frame(partial);
        double scale=effectScale();
        int red=(int)Math.round(255*.19*f.crimson()*scale);
        int dim=(int)Math.round(255*.13*f.darkness()*scale);
        int flash=(int)Math.round(255*f.flash()*scale);
        if(red<=0&&flash<=0&&dim<=0)return;
        g.pose().pushPose();g.pose().translate(0,0,1000);
        if(dim>0)g.fill(0,0,g.guiWidth(),g.guiHeight(),dim<<24|0x170C23);
        if(red>0)g.fill(0,0,g.guiWidth(),g.guiHeight(),red<<24|0xD13327);
        if(flash>0)g.fill(0,0,g.guiWidth(),g.guiHeight(),flash<<24|0xFFB08C);
        g.flush();g.pose().popPose();
    }
}

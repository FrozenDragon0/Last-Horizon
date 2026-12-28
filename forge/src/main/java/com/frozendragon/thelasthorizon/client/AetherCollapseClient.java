package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.AetherCollapseSequence;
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

/** No references to Aether classes: safe even if the optional mod is absent. */
@Mod.EventBusSubscriber(modid=Constants.MOD_ID,bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class AetherCollapseClient {
    private static final ResourceLocation AETHER=new ResourceLocation("aether","the_aether");
    private static int age=-1;
    private AetherCollapseClient(){}
    static boolean installed(){return ModList.get().isLoaded("aether");}
    static String dimension(){
        var level=Minecraft.getInstance().level;
        return level==null?"":level.dimension().location().toString();
    }
    static boolean inAether(){
        if(!installed())return false;
        var level=Minecraft.getInstance().level;
        return level!=null&&AETHER.equals(level.dimension().location());
    }
    static void start(){
        if(!inAether()||age>=0)return;
        age=0;
        sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.42F,.56F);
    }
    static void reset(){age=-1;}
    static boolean active(){return age>=0&&inAether();}
    static AetherCollapseSequence.Frame frame(double partialTick){
        return active()?AetherCollapseSequence.sample(age+partialTick):AetherCollapseSequence.STABLE;
    }
    private static void sound(SoundEvent sound,float volume,float pitch){
        var mc=Minecraft.getInstance();
        if(!inAether()||mc.player==null)return;
        mc.level.playLocalSound(mc.player.getX(),mc.player.getY(),mc.player.getZ(),
                sound,SoundSource.AMBIENT,volume,pitch,false);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END||age<0)return;
        if(!inAether()){reset();return;}
        if(Minecraft.getInstance().isPaused())return;
        if(++age>=AetherCollapseSequence.DURATION_TICKS){reset();return;}
        switch(age){
            case 54 -> sound(SoundEvents.GENERIC_EXPLODE,1.0F,.55F);
            case 65 -> sound(SoundEvents.LIGHTNING_BOLT_THUNDER,1.15F,.72F);
            case 118 -> sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.68F,.88F);
            case 146 -> sound(SoundEvents.END_PORTAL_SPAWN,.46F,1.15F);
            case 182 -> sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.40F,.96F);
            default -> {}
        }
    }
    private static double effectScale(){return Minecraft.getInstance().options.screenEffectScale().get();}
    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles event){
        if(!active())return;
        double t=(age+event.getPartialTick())/20;
        double a=frame(event.getPartialTick()).shake()*effectScale();
        event.setYaw(event.getYaw()+(float)(a*(7.5*Math.sin(t*35)+3*Math.sin(t*57+1))));
        event.setPitch(event.getPitch()+(float)(a*(6.7*Math.sin(t*40+1.2)+3*Math.sin(t*65))));
        event.setRoll(event.getRoll()+(float)(a*(5.9*Math.sin(t*29+.4)+2*Math.sin(t*52))));
    }
    @SubscribeEvent public static void fog(ViewportEvent.ComputeFogColor event){
        if(!active()||event.getCamera().getFluidInCamera()!=FogType.NONE)return;
        if(event.getCamera().getEntity() instanceof LivingEntity living
                &&(living.hasEffect(MobEffects.BLINDNESS)||living.hasEffect(MobEffects.DARKNESS)))return;
        var f=frame(event.getPartialTick());
        double dark=1-f.darkness()*.63,warm=f.warmth()*.48;
        event.setRed((float)(event.getRed()*dark*(1-warm)+.95*warm));
        event.setGreen((float)(event.getGreen()*dark*(1-warm)+.48*warm));
        event.setBlue((float)(event.getBlue()*dark*(1-warm)+.22*warm));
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
        int warm=(int)Math.round(255*.115*f.warmth()*scale),flash=(int)Math.round(255*f.flash()*scale);
        if(warm<=0&&flash<=0)return;
        g.pose().pushPose();g.pose().translate(0,0,1000);
        if(warm>0)g.fill(0,0,g.guiWidth(),g.guiHeight(),warm<<24|0xFF9B43);
        if(flash>0)g.fill(0,0,g.guiWidth(),g.guiHeight(),flash<<24|0xFFF2C6);
        g.flush();g.pose().popPose();
    }
}

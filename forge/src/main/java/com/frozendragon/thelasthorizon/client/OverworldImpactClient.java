package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-only sensory effects. Actual death and terrain erasure remain server-authoritative. */
@Mod.EventBusSubscriber(modid=Constants.MOD_ID,bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class OverworldImpactClient {
    private static int last=-1;
    private OverworldImpactClient(){}
    static void reset(){last=-1;}
    private static boolean active(){return ImpactClientState.impacting()&&ImpactClientState.inOverworld();}
    private static void sound(SoundEvent sound,float volume,float pitch){
        var mc=Minecraft.getInstance();
        if(mc.player!=null&&mc.level!=null&&active())
            mc.level.playLocalSound(mc.player.getX(),mc.player.getY(),mc.player.getZ(),sound,SoundSource.AMBIENT,volume,pitch,false);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;
        if(!active()){reset();return;}
        if(Minecraft.getInstance().isPaused())return;
        int age=(int)ImpactClientState.impactElapsed(0);
        if(last<0){
            last=Math.max(-1,age-2); // do not replay missed sounds if joining late
            if(age<8)sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.75F,.50F);
        }
        if(last<32&&age>=32)sound(SoundEvents.LIGHTNING_BOLT_THUNDER,1.35F,.52F);
        if(last<66&&age>=66)sound(SoundEvents.GENERIC_EXPLODE,1.35F,.62F);
        if(last<96&&age>=96){sound(SoundEvents.GENERIC_EXPLODE,2.2F,.50F);sound(SoundEvents.LIGHTNING_BOLT_THUNDER,1.75F,.54F);}
        if(last<117&&age>=117)sound(SoundEvents.GENERIC_EXPLODE,1.45F,.58F);
        if(last<143&&age>=143)sound(SoundEvents.LIGHTNING_BOLT_THUNDER,1.20F,.50F);
        // Cut currently playing sounds at the whiteout, without muting or
        // changing volume settings. Other dimensions never run this branch.
        if(last<180&&age>=180)Minecraft.getInstance().getSoundManager().stop();
        last=age;
    }
    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles e){
        if(!active())return;
        float partial=(float)e.getPartialTick();
        double t=ImpactClientState.impactElapsed(partial)/20;
        double a=ImpactClientState.impactVisual(partial).shake()*Minecraft.getInstance().options.screenEffectScale().get();
        e.setYaw(e.getYaw()+(float)(a*(13*Math.sin(t*35)+5*Math.sin(t*58+1.1))));
        e.setPitch(e.getPitch()+(float)(a*(11.5*Math.sin(t*39+1)+4.8*Math.sin(t*65))));
        e.setRoll(e.getRoll()+(float)(a*(10*Math.sin(t*29+.5)+3.6*Math.sin(t*52))));
    }
    // Thermal tint is composited together with whiteout by ImpactClientState,
    // not in a second competing GUI render event.
    static void thermal(GuiGraphics g,float partial){
        if(!active())return;
        var v=ImpactClientState.impactVisual(partial);
        double factor=Minecraft.getInstance().options.screenEffectScale().get();
        int a=(int)Math.round(255*.35*v.thermal()*(1-v.white())*factor);
        if(a>0)g.fill(0,0,g.guiWidth(),g.guiHeight(),a<<24|0xFF8D35);
    }
}

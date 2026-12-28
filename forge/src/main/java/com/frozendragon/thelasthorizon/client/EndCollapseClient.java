package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.EndCollapseSequence;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Views the same authoritative extinction event as the Overworld, without
 * ever modifying player rotation, movement, health, blocks, or entities. */
@Mod.EventBusSubscriber(modid=Constants.MOD_ID,bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class EndCollapseClient {
    private static int age=-1;
    private EndCollapseClient(){}

    static boolean inEnd(){
        var level=Minecraft.getInstance().level;
        return level!=null&&Level.END.equals(level.dimension());
    }
    static void start(){
        if(!inEnd()||age>=0)return;
        age=0;
        sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.38F,.52F);
    }
    static void reset(){age=-1;}
    static boolean active(){return age>=0&&inEnd();}
    static EndCollapseSequence.Frame frame(double partialTick){
        return active()?EndCollapseSequence.sample(age+partialTick):EndCollapseSequence.STABLE;
    }
    private static void sound(SoundEvent sound,float volume,float pitch){
        var mc=Minecraft.getInstance();
        if(!inEnd()||mc.player==null)return;
        mc.level.playLocalSound(mc.player.getX(),mc.player.getY(),mc.player.getZ(),
                sound,SoundSource.AMBIENT,volume,pitch,false);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END||age<0)return;
        if(!inEnd()){reset();return;}
        if(Minecraft.getInstance().isPaused())return;
        if(++age>=EndCollapseSequence.DURATION_TICKS){reset();return;}
        switch(age){
            case 48 -> sound(SoundEvents.GENERIC_EXPLODE,1.0F,.48F);
            case 58 -> sound(SoundEvents.LIGHTNING_BOLT_THUNDER,1.35F,.65F);
            case 75 -> sound(SoundEvents.END_PORTAL_SPAWN,.85F,.62F);
            case 112 -> sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.72F,.84F);
            case 168 -> sound(SoundEvents.GENERIC_EXPLODE,.88F,.60F);
            case 221 -> sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.56F,.74F);
            default -> {}
        }
    }
    private static double effectScale(){
        return Minecraft.getInstance().options.screenEffectScale().get();
    }
    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles event){
        if(!active())return;
        double t=(age+event.getPartialTick())/20;
        double amplitude=frame(event.getPartialTick()).shake()*effectScale();
        // Smooth energetic vibrations, not random teleporting camera angles.
        // This only changes rendered view angles; the player retains control.
        float yaw=(float)(amplitude*(7.8*Math.sin(t*36)+3.0*Math.sin(t*59+1.2)));
        float pitch=(float)(amplitude*(6.8*Math.sin(t*41+1)+3.3*Math.sin(t*67)));
        float roll=(float)(amplitude*(6.2*Math.sin(t*30+.4)+2.4*Math.sin(t*52)));
        event.setYaw(event.getYaw()+yaw);
        event.setPitch(event.getPitch()+pitch);
        event.setRoll(event.getRoll()+roll);
    }
    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event){
        if(Minecraft.getInstance().screen==null) flash(event.getGuiGraphics(),event.getPartialTick());
    }
    @SubscribeEvent
    public static void screen(ScreenEvent.Render.Post event){
        flash(event.getGuiGraphics(),event.getPartialTick());
    }
    private static void flash(GuiGraphics graphics,float partialTick){
        if(!active())return;
        int alpha=(int)Math.round(255*frame(partialTick).flash()*effectScale());
        if(alpha<=0)return;
        graphics.pose().pushPose();
        graphics.pose().translate(0,0,1000);
        graphics.fill(0,0,graphics.guiWidth(),graphics.guiHeight(),alpha<<24|0xD4B6FF);
        graphics.flush();
        graphics.pose().popPose();
    }
}

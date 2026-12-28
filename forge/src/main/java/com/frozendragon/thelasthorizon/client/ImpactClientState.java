package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.ImpactSequence;
import com.frozendragon.thelasthorizon.apocalypse.EndCollapseSequence;
import com.frozendragon.thelasthorizon.apocalypse.AetherCollapseSequence;
import com.frozendragon.thelasthorizon.apocalypse.TwilightCollapseSequence;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client prediction is cosmetic. The server alone decides when extinction occurs. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ImpactClientState {
    private static ImpactSequence.Phase phase = ImpactSequence.Phase.APPROACHING;
    private static int elapsed;
    private static int aftermath = -1;
    private ImpactClientState() {}

    public static void receive(ImpactSequence.Snapshot snapshot) {
        if (snapshot.phase() == ImpactSequence.Phase.EXTINCT
                && phase == ImpactSequence.Phase.IMPACTING && inOverworld()) aftermath = 0;
        if (EndCollapseSequence.shouldStart(phase,snapshot.phase(),EndCollapseClient.inEnd()))
            EndCollapseClient.start();
        if (AetherCollapseSequence.shouldStart(phase,snapshot.phase(),AetherCollapseClient.installed(),AetherCollapseClient.dimension()))
            AetherCollapseClient.start();
        if (TwilightCollapseSequence.shouldStart(phase,snapshot.phase(),TwilightCollapseClient.installed(),TwilightCollapseClient.dimension()))
            TwilightCollapseClient.start();
        elapsed = phase == ImpactSequence.Phase.IMPACTING && snapshot.phase() == phase
                ? Math.max(elapsed, snapshot.elapsed()) : snapshot.elapsed();
        phase = snapshot.phase();
    }

    public static boolean impacting() { return phase == ImpactSequence.Phase.IMPACTING; }
    public static boolean extinct() { return phase == ImpactSequence.Phase.EXTINCT; }
    public static float cometScale(float partialTick) {
        return impacting() ? ImpactSequence.cometScale(elapsed + partialTick) : 1;
    }
    static float impactElapsed(float partialTick){return elapsed+partialTick;}
    static ImpactSequence.Visual impactVisual(float partialTick){
        return ImpactSequence.visual(impacting()?impactElapsed(partialTick):0);
    }
    static boolean inOverworld() {
        var level = Minecraft.getInstance().level;
        return level != null && Level.OVERWORLD.equals(level.dimension());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().isPaused()) return;
        if (impacting()) elapsed = Math.min(ImpactSequence.IMPACT_TICKS, elapsed + 1);
        if (aftermath >= 0) {
            if (!inOverworld() || ++aftermath >= 40) aftermath = -1;
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        phase = ImpactSequence.Phase.APPROACHING;
        elapsed = 0;
        aftermath = -1;
        OverworldImpactClient.reset();
        EndCollapseClient.reset();
        AetherCollapseClient.reset();
        TwilightCollapseClient.reset();
    }

    @SubscribeEvent
    public static void renderHud(RenderGuiEvent.Post event) {
        if (Minecraft.getInstance().screen == null) draw(event.getGuiGraphics(), event.getPartialTick());
    }

    @SubscribeEvent
    public static void renderScreen(ScreenEvent.Render.Post event) {
        draw(event.getGuiGraphics(), event.getPartialTick());
    }

    private static void draw(GuiGraphics graphics, float partialTick) {
        if (!inOverworld()) return;
        float opacity = impacting() ? ImpactSequence.whiteOpacity(elapsed + partialTick)
                : aftermath >= 0 ? Math.max(0, 1 - Math.max(0, aftermath + partialTick - 8) / 32) : 0;
        int alpha = Math.round(255 * opacity);
        if (alpha <= 0 && !impacting()) return;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 1000);
        OverworldImpactClient.thermal(graphics,partialTick);
        if(alpha>0)graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), (alpha << 24) | 0xFFFFFF);
        graphics.flush();
        graphics.pose().popPose();
    }
}

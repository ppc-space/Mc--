package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=VoidAperture.ID,value=Dist.CLIENT)
public final class R2Sky {
    private static boolean hollow(ViewportEvent e){
        var w=Minecraft.getInstance().level;
        return w!=null&&w.dimension()==HollowGate.KEY&&e.getCamera().getFluidInCamera()==FogType.NONE;
    }
    @SubscribeEvent public static void colors(ViewportEvent.ComputeFogColor e){
        if(hollow(e)){e.setRed(.89f);e.setGreen(.94f);e.setBlue(1f);}
    }
    @SubscribeEvent public static void fog(ViewportEvent.RenderFog e){
        if(!hollow(e))return;
        e.setNearPlaneDistance(Math.min(28,e.getNearPlaneDistance()));
        e.setFarPlaneDistance(Math.min(150,e.getFarPlaneDistance()));e.setCanceled(true);
    }
}

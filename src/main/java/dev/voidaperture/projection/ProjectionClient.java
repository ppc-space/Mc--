package dev.voidaperture.projection;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid=ProjectionModule.NS, value=Dist.CLIENT, bus=Mod.EventBusSubscriber.Bus.MOD)
public final class ProjectionClient {
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(()->{
            MenuScreens.register(ProjectionModule.MENU.get(),ProjectionScreen::new);
            MenuScreens.register(ProjectionModule.CONDITIONER_MENU.get(),ConditionerScreen::new);
        });
    }
}

package dev.voidaperture.terminal;

import dev.voidaperture.VoidAperture;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid=VoidAperture.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class TerminalClient {
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->MenuScreens.register(TerminalModule.MENU.get(),TerminalScreen::new));
    }
}

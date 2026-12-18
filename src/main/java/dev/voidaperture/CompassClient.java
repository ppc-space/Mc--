package dev.voidaperture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;

/** Frame selection is client-only; only an angle from the real player's server is cached. */
final class CompassClient {
    private static ClientLevel world;
    private static net.minecraft.client.player.LocalPlayer receiver;
    private static int until, bearing=CompassMath.NONE;
    private CompassClient(){}
    static void receive(BlackHoleCompass.Bearing msg){
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||!mc.level.dimension().location().equals(msg.dimension()))return;
        world=mc.level;receiver=mc.player;bearing=msg.angle();until=mc.player.tickCount+15;
    }
    static void register(){
        ItemProperties.register(BlackHoleCompass.ITEM.get(),
                ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"black_hole_bearing"),
                (stack,level,entity,seed)->{
                    var mc=Minecraft.getInstance(); var player=mc.player;
                    if(player==null||player!=receiver||entity!=player||mc.level==null||mc.level!=world
                            ||player.tickCount>until || player.tickCount<until-15
                            || !player.getMainHandItem().is(BlackHoleCompass.ITEM.get())
                                && !player.getOffhandItem().is(BlackHoleCompass.ITEM.get()))return 0;
                    if(bearing==CompassMath.NONE)return 0;
                    // 18 separate stable overrides: no-target, sixteen directions, vertical.
                    return bearing==CompassMath.VERTICAL?1:(CompassMath.relative(bearing,player.getYRot())+1)/17f;
                });
    }
}

package dev.voidaperture;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;

/** Server to client, public feature selection. No path, balance, owner, prompt token, or world data. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID)
public final class FoldProfileWire {
    private static volatile int client;
    private static final String VER="fold-1";
    static final int INDUSTRIAL=32;
    private static final int MASK=INDUSTRIAL|FoldWorldProfile.ENERGY|FoldWorldProfile.PROCESS|FoldWorldProfile.STRUCTURES;
    private record Flags(int enabled) {}
    private static final net.minecraftforge.network.simple.SimpleChannel CHANNEL=NetworkRegistry.ChannelBuilder
                .named(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"fold_profile"))
                .networkProtocolVersion(()->VER).clientAcceptedVersions(VER::equals).serverAcceptedVersions(VER::equals).simpleChannel();
    private FoldProfileWire(){}
    static void register(){
        CHANNEL.messageBuilder(Flags.class,0,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg,buf)->buf.writeByte(msg.enabled()))
                .decoder(buf->new Flags(buf.readUnsignedByte()&MASK))
                .consumerMainThread((msg,context)->{
                    client=msg.enabled();
                    context.get().setPacketHandled(true);
                }).add();
    }
    public static boolean client(int bit){return (client&bit)==bit;}
    private static void send(ServerPlayer p){
        int flags=FoldWorldProfile.industry(p.serverLevel())?INDUSTRIAL:0;
        for(int i:new int[]{FoldWorldProfile.ENERGY,FoldWorldProfile.PROCESS,FoldWorldProfile.STRUCTURES})
            if(FoldWorldProfile.active(p.serverLevel(),i))flags|=i;
        CHANNEL.send(PacketDistributor.PLAYER.with(()->p),new Flags(flags));
        Industry.refreshBook(p);
    }
    static void refresh(MinecraftServer server){
        for(var p:server.getPlayerList().getPlayers()){
            if(p.containerMenu instanceof net.minecraft.world.inventory.CraftingMenu)p.closeContainer();
            p.inventoryMenu.slotsChanged(p.inventoryMenu.getCraftSlots());
            send(p);
        }
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p)send(p);}
    @Mod.EventBusSubscriber(modid=VoidAperture.ID,value=Dist.CLIENT)
    public static final class Reset {
        @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){client=0;}
    }
}

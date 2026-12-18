package dev.voidaperture;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;

/** Work-order edits always go through the current server-backed owner menu. */
final class OrbitOrdersWire {
    private static final String VERSION="1";
    private static final net.minecraftforge.network.simple.SimpleChannel CHANNEL=NetworkRegistry.ChannelBuilder
        .named(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"orbit_orders"))
        .networkProtocolVersion(()->VERSION).clientAcceptedVersions(VERSION::equals)
        .serverAcceptedVersions(VERSION::equals).simpleChannel();
    record Edit(int menu,int op,int arm,int quantity,int energy,int low,int high,int flags) {}
    private OrbitOrdersWire(){}
    static void register(){
        CHANNEL.messageBuilder(Edit.class,0,NetworkDirection.PLAY_TO_SERVER)
            .encoder((m,b)->{b.writeVarInt(m.menu());b.writeByte(m.op());b.writeByte(m.arm());
                b.writeVarInt(m.quantity());b.writeVarInt(m.energy());b.writeVarInt(m.low());b.writeVarInt(m.high());b.writeByte(m.flags());})
            .decoder(b->new Edit(b.readVarInt(),b.readUnsignedByte(),b.readUnsignedByte(),
                b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readUnsignedByte()))
            .consumerMainThread((m,c)->{
                var p=c.get().getSender();
                if(p!=null&&p.containerMenu instanceof OrbitMenu menu&&menu.containerId==m.menu())menu.edit(p,m);
                c.get().setPacketHandled(true);
            }).add();
    }
    static void send(Edit edit){CHANNEL.sendToServer(edit);}
}

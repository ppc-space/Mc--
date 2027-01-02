package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** One personal readout, never a client request to grant protection. */
final class ErosionSync {
    record State(int seconds,int stage,int kind,BlockPos center,int radius,int reserve,int modules) {
        boolean protectedAt(net.minecraft.world.phys.Vec3 position) {
            return kind == 4 || kind == 3 && reserve > 0
                    || center != null && radius > 0 && center.distToCenterSqr(position) <= (double) radius * radius;
        }
    }
    private static final SimpleChannel NET=NetworkRegistry.ChannelBuilder
        .named(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"erosion"))
        .networkProtocolVersion(()->"5").clientAcceptedVersions("5"::equals)
        .serverAcceptedVersions("5"::equals).simpleChannel();
    private static final WeakHashMap<ServerPlayer,State> sent=new WeakHashMap<>();
    private static State current;
    static State current(){return current;}
    static void reset(){current=null;}
    static void register(){
        NET.messageBuilder(State.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((s,b)->{
                b.writeVarInt(s.seconds).writeByte(s.stage).writeByte(s.kind);
                if(s.kind==1||s.kind==2||s.kind==5||s.kind==6)b.writeBlockPos(s.center);
                b.writeByte(s.radius);b.writeVarInt(s.reserve);b.writeByte(s.modules);
            }).decoder(ErosionSync::read)
            .consumerMainThread((s,ctx)->{current=s.seconds==0?null:s;ctx.get().setPacketHandled(true);}).add();
    }
    private static State read(FriendlyByteBuf b){
        int left=b.readVarInt(),stage=b.readUnsignedByte(),kind=b.readUnsignedByte();
        BlockPos pos=kind==1||kind==2||kind==5||kind==6?b.readBlockPos():null;
        return new State(left,stage,kind,pos,b.readUnsignedByte(),b.readVarInt(),b.readUnsignedByte()&63);
    }
    static int nearby(ServerPlayer p){
        var previous=sent.get(p);
        return previous==null||p.tickCount%5==0?Restoration.industrial(p.serverLevel(),p.position()):previous.modules();
    }
    static void send(ServerPlayer p,State s){
        State old=sent.get(p);
        if(s.equals(old)&&p.tickCount%100!=0)return;
        sent.put(p,s);
        NET.send(PacketDistributor.PLAYER.with(()->p),s);
    }
    static void clear(ServerPlayer p){
        if(sent.remove(p)!=null&&p.serverLevel().dimension()==HollowGate.KEY)
            NET.send(PacketDistributor.PLAYER.with(()->p),new State(0,0,0,null,0,0,0));
    }
}

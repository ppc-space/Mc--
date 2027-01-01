package dev.voidaperture;

import dev.voidaperture.hollow.*;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

final class EyeSync {
    record State(BlockPos center,int phase,int mask,int seconds){}
    private static final SimpleChannel NET=NetworkRegistry.ChannelBuilder
        .named(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"deep_eye"))
        .networkProtocolVersion(()->"1").clientAcceptedVersions("1"::equals)
        .serverAcceptedVersions("1"::equals).simpleChannel();
    private static State current;
    private static final WeakHashMap<ServerPlayer,State> sent=new WeakHashMap<>();
    static State current(){return current;}
    static void reset(){current=null;}
    static void register(){
        NET.messageBuilder(State.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((s,b)->{b.writeBlockPos(s.center);b.writeByte(s.phase);b.writeByte(s.mask);b.writeShort(s.seconds);})
            .decoder(b->new State(b.readBlockPos(),b.readByte(),b.readUnsignedByte()&7,b.readUnsignedShort()))
            .consumerMainThread((s,c)->{current=s.phase<0?null:s;c.get().setPacketHandled(true);}).add();
    }
    static State tick(ServerPlayer p){
        var world=p.serverLevel();
        if(world.dimension()!=HollowGate.KEY){sent.remove(p);return null;}
        long time=world.getGameTime();
        var center=EyeSites.near(world,p.blockPosition());
        State next=null;
        if(center!=null)next=EyeCore.status(world,center);
        int left=9600-Math.floorMod(time,9600);
        if(left<=800&&p.getY()<39&&(next==null||next.phase==0&&p.distanceToSqr(center.getCenter())>46*46))
            next=new State(BlockPos.ZERO,4,0,(left+19)/20);
        State old=sent.get(p);
        if(old!=null&&(old.phase==1||old.phase==2)&&next!=null&&next.phase==0&&old.center.equals(next.center))
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("§6共鸣超时 · 三面透镜已复位，重新投入折光晶体后可再次校准。"));
        if(next==null){
            if(sent.remove(p)!=null)NET.send(PacketDistributor.PLAYER.with(()->p),new State(BlockPos.ZERO,-1,0,0));
        }else if(!next.equals(sent.get(p))||p.tickCount%100==0){
            sent.put(p,next);
            NET.send(PacketDistributor.PLAYER.with(()->p),next);
        }
        return next;
    }
}

package dev.voidaperture.hollow;

import dev.voidaperture.VoidAperture;
import java.util.WeakHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Only the coarse geometry of nearby orbital arcs is sent. No block data or world seed. */
public final class HollowHorizon {
    private HollowHorizon(){}
    public record Arc(int x,int z,float radius,float phase,int breaks,int sectors,float spin,float base,float tilt){
        public boolean visible(double angle){
            int segment=Math.floorMod((int)Math.floor((angle-spin)*6/Math.PI+.5),12);
            return (sectors&(1<<segment))!=0;
        }
        public boolean debris(){return base<60;}
    }
    private record Tile(int x,int z){}
    private record Snapshot(Arc[] arcs){}
    private record Exposure(int stage){}
    private static final WeakHashMap<ServerPlayer,Tile> sent=new WeakHashMap<>();
    private static final SimpleChannel NET=NetworkRegistry.ChannelBuilder
        .named(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"hollow_sky"))
        .networkProtocolVersion(()->"2").clientAcceptedVersions("2"::equals)
        .serverAcceptedVersions("2"::equals).simpleChannel();
    private static final Arc[] EMPTY=new Arc[0];
    private static Arc[] arcs=EMPTY;
    private static int stage;
    public static Arc[] arcs(){return arcs;}
    public static int stage(){return stage;}
    public static void reset(){arcs=EMPTY;stage=0;}
    public static void register(){
        NET.messageBuilder(Snapshot.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((s,b)->{b.writeVarInt(s.arcs.length);for(var a:s.arcs)b.writeInt(a.x).writeInt(a.z).writeFloat(a.radius).writeFloat(a.phase).writeShort(a.breaks).writeShort(a.sectors).writeFloat(a.spin).writeFloat(a.base).writeFloat(a.tilt);})
            .decoder(HollowHorizon::decode)
            .consumerMainThread((s,ctx)->{arcs=s.arcs;ctx.get().setPacketHandled(true);}).add();
        NET.messageBuilder(Exposure.class,1,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((s,b)->b.writeByte(s.stage)).decoder(b->new Exposure(Math.min(4,b.readUnsignedByte())))
            .consumerMainThread((s,ctx)->{stage=s.stage;ctx.get().setPacketHandled(true);}).add();
    }
    private static Snapshot decode(FriendlyByteBuf b){
        int count=b.readVarInt();
        if(count<0||count>128)throw new IllegalArgumentException("arc count");
        Arc[] a=new Arc[count];
        for(int k=0;k<a.length;k++)a[k]=new Arc(b.readInt(),b.readInt(),b.readFloat(),b.readFloat(),b.readUnsignedShort(),b.readUnsignedShort(),b.readFloat(),b.readFloat(),b.readFloat());
        return new Snapshot(a);
    }
    public static void update(ServerPlayer p,int stage){
        if(p.serverLevel().dimension()!=HollowGate.KEY){sent.remove(p);return;}
        if(p.tickCount%20!=0&&sent.containsKey(p))return;
        int i=Math.floorDiv(p.getBlockX(),128),j=Math.floorDiv(p.getBlockZ(),128);
        var target=PacketDistributor.PLAYER.with(()->p);
        var tile=new Tile(i,j);
        if(!tile.equals(sent.put(p,tile))||p.tickCount%600==0){
            var rng=p.serverLevel().getChunkSource().randomState();
            long seed=rng.getOrCreateRandomFactory(HollowGate.KEY.location()).at(0,19,0).nextLong();
            Arc[] a=Hinterland.get(seed).horizon(i,j);
            NET.send(target,new Snapshot(a));
        }
        NET.send(target,new Exposure(stage));
    }
}

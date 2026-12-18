package dev.voidaperture;

import dev.voidaperture.orbit.OrbitShape.Arm;
import dev.voidaperture.orbit.OrbitShape.Layout;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.*;

/** Paint eligibility and live public effects only; never inventory, sample, ownership, queue, or remote targets. */
final class OrbitVisuals {
    static final int MAX=4,RANGE=88;
    static final boolean FX=Boolean.parseBoolean(System.getProperty("va.orbitVisuals","true"));
    private static final String VERSION="2";
    private static final SimpleChannel NET=NetworkRegistry.ChannelBuilder
        .named(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"orbit_appearance"))
        .networkProtocolVersion(()->VERSION).clientAcceptedVersions(VERSION::equals)
        .serverAcceptedVersions(VERSION::equals).simpleChannel();
    static void register(){
        NET.messageBuilder(Snapshot.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder(Snapshot::write).decoder(Snapshot::read)
            .consumerMainThread((msg,ctx)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->OrbitSilverClient.receive(msg))).add();
    }
    record Shape(BlockPos pos,int layout,int skin,int formed,int enabled,int working){
        Shape{
            pos=pos.immutable();
            if(skin<1||skin>15||formed<0||(formed&~skin)!=0||enabled<0||(enabled&~formed)!=0||working<0||(working&~enabled)!=0)
                throw new IllegalArgumentException("Invalid public Orbit appearance masks");
        }
    }
    record Snapshot(ResourceLocation dimension,List<Shape> shapes){
        Snapshot{shapes=List.copyOf(shapes);if(shapes.size()>MAX)throw new IllegalArgumentException("Orbit snapshot count");}
        void write(FriendlyByteBuf b){
            b.writeResourceLocation(dimension);b.writeVarInt(shapes.size());
            for(var s:shapes){b.writeBlockPos(s.pos);b.writeByte(s.layout);b.writeByte(s.skin);
                b.writeByte(s.formed);b.writeByte(s.enabled);b.writeByte(s.working);}
        }
        static Snapshot read(FriendlyByteBuf b){
            var dim=b.readResourceLocation();int count=b.readVarInt();
            if(count<0||count>MAX)throw new IllegalArgumentException("Orbit snapshot count");
            var out=new ArrayList<Shape>(count);
            for(int i=0;i<count;i++)out.add(new Shape(b.readBlockPos(),b.readUnsignedByte(),b.readUnsignedByte(),
                    b.readUnsignedByte(),b.readUnsignedByte(),b.readUnsignedByte()));
            return new Snapshot(dim,out);
        }
    }
    private record Site(BlockPos pos,Layout layout,OrbitMachine.Station station,int installed,int planned,long epoch){}
    private record Check(Site site,long stamp,int formed,int approved){}
    private final Map<BlockPos,Check> audited=new HashMap<>();
    private final Map<ServerPlayer,Snapshot> sent=new WeakHashMap<>();
    boolean hadViewers(){return !audited.isEmpty()||sent.values().stream().anyMatch(s->!s.shapes.isEmpty());}
    private static int bit(Arm arm){return 1<<arm.ordinal();}
    private static double distance(ServerPlayer p,Site s){
        var g=OrbitVisualLayout.get(s.layout.id);
        return p.distanceToSqr(s.pos.getX()+g.cx,s.pos.getY()+g.cy,s.pos.getZ()+g.cz);
    }
    private static boolean availablePlan(ServerLevel l,OrbitMachine machine,Site site){
        if(site.planned==0)return false;
        for(var frame:OrbitVisualLayout.get(site.layout.id).frames.get(site.planned)){
            var p=site.pos.offset(frame.x(),frame.y(),frame.z());
            if(!OrbitMachine.loaded(l,p)||!MachineBoundary.permits(l,p)||ProjectionClaims.blockedWithoutOrbit(l,p)
                    ||machine.foreign(l,p,site.station)||BuildPrinter.reservedByOther(l,p,site.pos))return false;
        }
        return true;
    }
    void sync(ServerLevel level,OrbitMachine machine,long now){
        var sites=new ArrayList<Site>();
        if(machine.invalid==null){
            for(var station:machine.stations.values()){
                if(station.printed)continue;
                int installed=0;for(var arm:station.arms.keySet())installed|=bit(arm);
                var pending=machine.expansionAppearance.get(station.origin);
                sites.add(new Site(station.origin,station.layout,station,installed,pending==null?0:bit(pending)&~installed,station.epoch));
            }
            for(var core:machine.constructionPermits.keySet())if(!machine.stations.containsKey(core))
                sites.add(new Site(core,Layout.COMPACT_V3,null,0,bit(Arm.E),0));
        }
        var visible=new LinkedHashMap<ServerPlayer,List<Site>>();
        var seen=new LinkedHashSet<Site>();
        for(var player:level.players()){
            if(player.connection==null||player instanceof FakePlayer)continue;
            var near=new ArrayList<Site>(MAX+1);
            for(var site:sites){
                if(distance(player,site)>RANGE*RANGE||!OrbitMachine.loaded(level,site.pos)
                        ||!level.getBlockState(site.pos).is(OrbitMachine.CORE.get())
                        ||!level.getChunkSource().chunkMap.getPlayers(new ChunkPos(site.pos),false).contains(player))continue;
                near.add(site);near.sort(Comparator.comparingDouble(s->distance(player,s)));
                if(near.size()>MAX)near.remove(MAX);
            }
            visible.put(player,near);seen.addAll(near);
        }
        var retained=new HashSet<BlockPos>();for(var s:seen)retained.add(s.pos);
        audited.keySet().retainAll(retained);
        var due=new ArrayList<>(seen);due.sort(Comparator.comparingLong(s->{
            var last=audited.get(s.pos);return last==null?Long.MIN_VALUE:last.stamp;
        }));
        int budget=2;
        for(var s:due){
            var old=audited.get(s.pos);
            if(old!=null&&old.site.equals(s)&&now-old.stamp<40)continue;
            if(budget--<=0)break;
            int formed=0;
            if(s.station!=null){
                var shape=machine.audit(level,s.station,s.station.arms.keySet());
                for(var arm:s.station.arms.keySet())if(shape.permits(arm))formed|=bit(arm);
            }
            audited.put(s.pos,new Check(s,now,formed,availablePlan(level,machine,s)?s.planned:0));
        }
        for(var pair:visible.entrySet()){
            var shapes=new ArrayList<Shape>();
            for(var s:pair.getValue()){
                var c=audited.get(s.pos);
                boolean fresh=c!=null&&c.site.equals(s)&&now>=c.stamp&&now-c.stamp<=90;
                int skin=s.installed|(fresh?c.approved:0),formed=fresh?c.formed:0,enabled=0;
                if(skin==0)continue;
                if(FX&&s.station!=null)for(var arm:s.station.arms.entrySet())if(arm.getValue().enabled())enabled|=bit(arm.getKey());
                enabled&=formed;
                shapes.add(new Shape(s.pos,s.layout.id,skin,formed,enabled,s.station==null?0:
                        enabled&s.station.workSinceDisplay&~(s.station.waitPower|s.station.waitPrice)));
            }
            var packet=new Snapshot(level.dimension().location(),shapes);
            var player=pair.getKey();var last=sent.put(player,packet);
            if(last==null&&shapes.isEmpty())continue;
            if(!packet.equals(last)||!shapes.isEmpty()&&now%40==0)NET.send(PacketDistributor.PLAYER.with(()->player),packet);
        }
    }
}

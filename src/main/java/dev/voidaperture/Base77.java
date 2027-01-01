package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

/** The service area belongs to a single rebuilt site. Adjacent partial sites
 * can share individual services but never count as one finished installation. */
final class Base77 {
    private Base77(){}
    static int level(ServerLevel w,BlockPos machine){
        return Restoration.industrial(w,machine.getCenter())>>3;
    }
    static boolean complete(ServerLevel w,BlockPos at){
        if(w.dimension()!=HollowGate.KEY||!w.isLoaded(at)||Restoration.flags(w,at)!=7)return false;
        var state=w.getBlockState(at);
        return state.is(RuinNodes.dormant())&&state.getValue(LIT)&&Rebuild77.stage(w,at)==3;
    }
    static int rank(ServerLevel w,BlockPos at){
        int stage=Rebuild77.stage(w,at);
        return stage==3&&Relay77.online(w,at)?4:stage;
    }
    static String summary(ServerLevel w,BlockPos at){
        int n=rank(w,at);
        return "工业基地 "+Math.min(3,n)+"/3 · "+(n<3?"物质蓝图右击预览下一期或补修":"接收塔就绪 · "+Relay77.status(w,at));
    }
    static boolean interact(ServerPlayer p,BlockPos at){
        var item=p.getMainHandItem();
        var w=p.serverLevel();
        if(item.is(R2.item("scope"))){
            if(!p.getCooldowns().isOnCooldown(item.getItem())){
                p.getCooldowns().addCooldown(item.getItem(),10);
                inspect(p,at);
            }
            return true;
        }
        boolean plan=item.is(R2.item("plan"));
        if(!plan&&!item.is(R2.item("guide")))return false;
        if(!p.mayBuild())Gate.note(p,"当前无法在此施工或连接轨道");
        else if(Restoration.flags(w,at)!=7)Gate.note(p,"请先修复这座锚的全部三项设施 · 空手右击查看材料");
        else if(plan&&!EyeCore.qualified(p))Gate.note(p,"重建需要收录全部三张遗迹图纸");
        else if(plan)Rebuild77.interact(p,at);
        else Relay77.interact(p,at);
        return true;
    }

    // Server-only snapshot. No request packet, forced chunks or access to inventories.
    record Report(BlockPos at,int radius,int flags,int rank,String relay,int[] counts){}
    private static final SimpleChannel NET=NetworkRegistry.ChannelBuilder
        .named(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"base_report"))
        .networkProtocolVersion(()->"1").clientAcceptedVersions("1"::equals)
        .serverAcceptedVersions("1"::equals).simpleChannel();
    static void register(){
        NET.messageBuilder(Report.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((s,b)->{
                b.writeBlockPos(s.at).writeByte(s.radius).writeByte(s.flags).writeByte(s.rank);
                b.writeUtf(s.relay,256);
                for(int n:s.counts)b.writeVarInt(n);
            })
            .decoder(b->{
                var pos=b.readBlockPos();
                int radius=b.readUnsignedByte(),mask=b.readUnsignedByte(),rank=b.readUnsignedByte();
                String relay=b.readUtf(256);
                int[] counts=new int[9];
                for(int i=0;i<counts.length;i++)counts[i]=b.readVarInt();
                return new Report(pos,radius,mask,rank,relay,counts);
            })
            .consumerMainThread((s,c)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->BaseScreen77.show(s))).add();
    }
    private static void inspect(ServerPlayer p,BlockPos at){
        var w=p.serverLevel();
        int[] data=new int[9];
        int r=Restoration.RADIUS;
        for(int x=(at.getX()-r)>>4;x<=(at.getX()+r)>>4;x++)
            for(int z=(at.getZ()-r)>>4;z<=(at.getZ()+r)>>4;z++){
                var chunk=w.getChunkSource().getChunkNow(x,z);
                if(chunk==null)continue;
                for(var entity:chunk.getBlockEntities().values()){
                    if(!(entity instanceof R2Device d)||d.isRemoved()||at.distSqr(d.getBlockPos())>r*r)continue;
                    int offset=switch(d.id()){case "logic"->0;case "spectrum"->3;case "anneal"->6;default->-1;};
                    if(offset<0)continue;
                    data[offset]++;
                    if(d.rate<0){data[offset+1]++;data[offset+2]-=d.rate;}
                }
            }
        int flags=Restoration.flags(w,at);
        int rank=flags==7?rank(w,at):0;
        NET.send(PacketDistributor.PLAYER.with(()->p),new Report(at,RuinNodes.radius(w,at),flags,rank,Relay77.status(w,at),data));
    }
}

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
        if(!state.is(RuinNodes.dormant())||!state.getValue(LIT))return false;
        var site=City79.site(w,at);
        return site!=null&&site.active>=4||Rebuild77.stage(w,at)==3;
    }
    static int rank(ServerLevel w,BlockPos at){
        int stage=Rebuild77.stage(w,at);
        return stage==3&&Relay77.online(w,at)?4:stage;
    }
    static String summary(ServerLevel w,BlockPos at){
        var s=City79.site(w,at);
        if(s!=null)return City79.THEME[s.theme]+" · 运行 "+s.active+"/5 · "+s.state()
            +(s.active>0?"\n§7空手潜行右击空间锚进入基地":"");
        if(!Rebuild77.exists(w,at))return "持物质蓝图右击预览前哨指挥站";
        int n=rank(w,at);
        return "原接收塔 "+Math.min(3,n)+"/3 · "+(n<3?"持物质蓝图补完原塔":"持物质蓝图可扩建新城 · "+Relay77.status(w,at));
    }
    static boolean interact(ServerPlayer p,BlockPos at){
        var item=p.getMainHandItem();
        var w=p.serverLevel();
        if(item.isEmpty()&&p.isShiftKeyDown()&&City79.site(w,at)!=null){
            City79.enter(p,at);
            return true;
        }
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
        else if(plan){
            if(City79.site(w,at)==null&&Rebuild77.exists(w,at)&&Rebuild77.stage(w,at)<3)Rebuild77.interact(p,at);
            else City79.build(p,at);
        }
        else Relay77.interact(p,at);
        return true;
    }

    // Server-only snapshot. No request packet, forced chunks or access to inventories.
    // Theme -2 denotes an original tower, -1 an undeveloped anchor.
    record Report(BlockPos at,BlockPos center,int radius,int reach,int flags,int rank,int theme,
                  int active,int completed,boolean enabled,boolean printing,boolean online,
                  String state,String energy,String freight,String relay,int[] counts){}
    private static final SimpleChannel NET=NetworkRegistry.ChannelBuilder
        .named(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"base_report"))
        .networkProtocolVersion(()->"3").clientAcceptedVersions("3"::equals)
        .serverAcceptedVersions("3"::equals).simpleChannel();
    static void register(){
        NET.messageBuilder(Report.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((s,b)->{
                b.writeBlockPos(s.at);b.writeBlockPos(s.center);
                b.writeByte(s.radius).writeByte(s.reach).writeByte(s.flags).writeByte(s.rank).writeByte(s.theme);
                b.writeByte(s.active).writeByte(s.completed).writeBoolean(s.enabled).writeBoolean(s.printing).writeBoolean(s.online);
                b.writeUtf(s.state,256);b.writeUtf(s.energy,256);b.writeUtf(s.freight,256);b.writeUtf(s.relay,256);
                for(int n:s.counts)b.writeVarInt(n);
            })
            .decoder(b->{
                var pos=b.readBlockPos();var center=b.readBlockPos();
                int radius=b.readUnsignedByte(),reach=b.readUnsignedByte(),mask=b.readUnsignedByte(),rank=b.readUnsignedByte();
                int theme=b.readByte(),active=b.readUnsignedByte(),completed=b.readUnsignedByte();
                boolean enabled=b.readBoolean(),printing=b.readBoolean(),online=b.readBoolean();
                String state=b.readUtf(256),energy=b.readUtf(256),freight=b.readUtf(256),relay=b.readUtf(256);
                int[] counts=new int[15];
                for(int i=0;i<counts.length;i++)counts[i]=b.readVarInt();
                return new Report(pos,center,radius,reach,mask,rank,theme,active,completed,enabled,printing,online,state,energy,freight,relay,counts);
            })
            .consumerMainThread((s,c)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->BaseScreen77.show(s))).add();
    }
    static void inspect(ServerPlayer p,BlockPos at){
        var w=p.serverLevel();
        var s=City79.site(w,at);
        int flags=Restoration.flags(w,at);
        int theme=s!=null?s.theme:Rebuild77.exists(w,at)?-2:-1;
        int rank=flags!=7?0:s==null?rank(w,at):s.rank(w);
        int active=s==null?Math.min(3,rank):s.active;
        int[] data=new int[15];
        int r=s==null?Restoration.RADIUS:s.reach();
        var center=s==null?at:s.center;
        if(r>0)for(int x=(center.getX()-r)>>4;x<=(center.getX()+r)>>4;x++)
            for(int z=(center.getZ()-r)>>4;z<=(center.getZ()+r)>>4;z++){
                var chunk=w.getChunkSource().getChunkNow(x,z);
                if(chunk==null)continue;
                for(var entity:chunk.getBlockEntities().values()){
                    if(!(entity instanceof R2Device d)||d.isRemoved()||center.distSqr(d.getBlockPos())>r*r)continue;
                    int offset=switch(d.id()){case "logic"->0;case "spectrum"->3;case "anneal"->6;case "well"->9;case "abyss"->12;default->-1;};
                    if(offset<0)continue;
                    data[offset]++;
                    if(d.rate<0){data[offset+1]++;data[offset+2]-=d.rate;}
                }
            }
        String state=s!=null?s.state():flags!=7?"设施 "+Integer.bitCount(flags)+"/3 · 空手右击锚查看修复材料":
            theme==-2&&active<3?"持物质蓝图补完原接收塔":"物质蓝图右击锚预览前哨，潜行右击确认";
        String energy=s==null||active<2?"二期能源中枢投用后可调度":s.enabled?Industry79.status(w,center):"已关闭";
        NET.send(PacketDistributor.PLAYER.with(()->p),new Report(at,center,RuinNodes.radius(w,at),r,flags,rank,
            theme,active,s!=null?s.completed:active,s!=null&&s.enabled,s!=null&&s.printing,Relay77.online(w,at),
            state,energy,s==null||active<3?"三期工业生产区投用后启用":Industry79.freight(w,center),Relay77.status(w,at),data));
    }
}

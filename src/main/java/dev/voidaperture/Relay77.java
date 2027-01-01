package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;

/** A station supplies exactly one receiver. Its prepaid seconds stay with its
 * commissioned identity, never an item tag, player copy, or a particular chunk. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID)
public final class Relay77 extends SavedData {
    private static final int RATE=2, BUFFER=120;
    private record Source(UUID station,UUID owner,ResourceKey<Level> dimension,BlockPos origin){}
    private record Selection(Source source,long time,boolean quoted){}
    private record Release(BlockPos anchor,UUID station,long time){}
    private static final Map<ServerPlayer,Selection> selected=new WeakHashMap<>();
    private static final Map<ServerPlayer,Release> release=new WeakHashMap<>();
    private static final class Link {
        final Source source;
        String message="等待轨道应答";
        long paidUntil=-1;
        Link(Source s){source=s;}
    }
    private final Map<BlockPos,Link> links=new HashMap<>();
    private final Map<UUID,BlockPos> receivers=new HashMap<>();
    private final Map<UUID,Integer> reserve=new HashMap<>();

    private static Relay77 get(ServerLevel w){
        return w.getDataStorage().computeIfAbsent(Relay77::read,Relay77::new,"void_aperture_orbit_relay");
    }
    private static Relay77 read(CompoundTag t){
        var data=new Relay77();
        for(Tag v:t.getList("Links",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)v;
            if(!row.hasUUID("Station")||!row.hasUUID("Owner")||!row.contains("Anchor",Tag.TAG_LONG)
                    ||!row.contains("Origin",Tag.TAG_LONG))continue;
            var dim=ResourceLocation.tryParse(row.getString("World"));
            var id=row.getUUID("Station");
            var at=BlockPos.of(row.getLong("Anchor"));
            if(dim==null||data.links.containsKey(at)||data.receivers.containsKey(id))continue;
            var s=new Source(id,row.getUUID("Owner"),ResourceKey.create(Registries.DIMENSION,dim),BlockPos.of(row.getLong("Origin")));
            data.links.put(at,new Link(s));data.receivers.put(id,at);
        }
        for(Tag v:t.getList("Charges",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)v;
            int seconds=row.getInt("Seconds");
            if(row.hasUUID("Station")&&seconds>0&&seconds<=BUFFER)data.reserve.put(row.getUUID("Station"),seconds);
        }
        return data;
    }
    @Override public CompoundTag save(CompoundTag t){
        var rows=new ListTag();
        links.forEach((at,link)->{
            var s=link.source;
            var row=new CompoundTag();
            row.putUUID("Station",s.station);row.putUUID("Owner",s.owner);
            row.putString("World",s.dimension.location().toString());
            row.putLong("Origin",s.origin.asLong());row.putLong("Anchor",at.asLong());
            rows.add(row);
        });
        t.put("Links",rows);
        var charges=new ListTag();
        reserve.forEach((id,seconds)->{
            var row=new CompoundTag();row.putUUID("Station",id);row.putInt("Seconds",seconds);charges.add(row);
        });
        t.put("Charges",charges);
        return t;
    }

    private static boolean ready(ServerLevel w,OrbitMachine.Station station){
        if(!OrbitMachine.loaded(w,station.origin)||!OrbitMachine.controller(w.getBlockState(station.origin)))return false;
        var chunks=OrbitMachine.chunks(station);
        for(var arm:station.arms.keySet()){
            if(!OrbitMachine.chunksLoaded(w,chunks.get(arm.ordinal()))
                    ||!OrbitMachine.get(w).gate(w,new OrbitMachine.PortKey(station,arm)))return false;
            if(station.printed)return true; // A printed arm audit verifies the entire printer.
        }
        return !station.arms.isEmpty();
    }
    private static void note(ServerPlayer p,String s){p.sendSystemMessage(Component.literal("§b穹轨联动 · §f"+s));}

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void select(PlayerInteractEvent.RightClickBlock e){
        if(e.getHand()!=InteractionHand.MAIN_HAND||e.getUseBlock()==Event.Result.DENY||e.getUseItem()==Event.Result.DENY
                ||!e.getItemStack().is(R2.item("guide"))||!e.getLevel().isLoaded(e.getPos())
                ||!OrbitMachine.controller(e.getLevel().getBlockState(e.getPos())))return;
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        e.setCanceled(true);
        if(!(e.getEntity() instanceof ServerPlayer p)||p instanceof FakePlayer)return;
        var w=p.serverLevel();
        var pos=e.getPos();
        if(!OrbitMachine.may(w,p,pos))return;
        var hollow=w.getServer().getLevel(HollowGate.KEY);
        if(hollow==null){note(p,"折光空腔不可用");return;}
        var s=OrbitMachine.get(w).stations.get(pos);
        if(s==null||!s.owner.equals(p.getUUID())||!ready(w,s)){
            note(p,"请选定本人已登记的穹轨控制器，确认结构完整且已加载。");return;
        }
        var src=new Source(s.id,s.owner,w.dimension(),pos.immutable());
        var data=get(hollow);
        long now=hollow.getGameTime();
        var previous=selected.get(p);
        int left=data.reserve.getOrDefault(s.id,0);
        if(p.isShiftKeyDown()){
            if(previous==null||!previous.quoted||!src.equals(previous.source)||now<previous.time||now-previous.time>600){
                note(p,"先用光导器普通右击选择穹轨并查看预充费用。");return;
            }
            int cost=(BUFFER-left)*RATE;
            if(cost<=0){note(p,"备用联动已满 120 秒。");return;}
            if(!FoldEnergy.tryRelay(w,pos,s.owner,cost)){
                note(p,"预充需要 "+cost+" 折能，请检查本世界折能功能及终端相邻的本人储能设备。");return;
            }
            data.reserve.put(s.id,BUFFER);data.setDirty();
            // The selection is still usable, but charging requires explicit reselection.
            selected.put(p,new Selection(src,previous.time,false));
            note(p,"扣除 "+cost+" 折能，备用联动已满 120 秒。轨道卸载或供能不足时自动使用。");
            return;
        }
        selected.put(p,new Selection(src,now,true));
        var at=data.receivers.get(s.id);
        note(p,at==null?"已选定，30 分钟内持光导器右击四期基地空间锚绑定。":"已绑定空间锚 "+at.toShortString()+"，持光导器在该锚确认解绑。");
        note(p,"双端加载时自动从终端相邻的本人储能设备扣 2 折能/秒，已启动四臂免扣。备用 "+left+" 秒。"
            +(left==BUFFER?"":"30 秒内潜行右击本终端，消耗 "+((BUFFER-left)*RATE)+" 折能补至 120 秒。"));
    }

    static void interact(ServerPlayer p,BlockPos at){
        var w=p.serverLevel();
        if(w.dimension()!=HollowGate.KEY||p instanceof FakePlayer||!OrbitMachine.may(w,p,at)
                ||!p.getMainHandItem().is(R2.item("guide")))return;
        var data=get(w);
        if(p.getCooldowns().isOnCooldown(R2.item("guide")))return;
        p.getCooldowns().addCooldown(R2.item("guide"),10);
        var old=data.links.get(at);
        long now=w.getGameTime();
        if(old!=null){
            if(!p.getUUID().equals(old.source.owner)&&!p.hasPermissions(2)){
                note(p,status(w,at)+" · 仅绑定者或管理员可解绑。");return;
            }
            var pending=release.get(p);
            if(!p.isShiftKeyDown()){
                release.put(p,new Release(at.immutable(),old.source.station,now));
                note(p,status(w,at)+" · 8 秒内潜行右击确认解绑，余量保留在原穹轨。");return;
            }
            if(pending==null||!pending.anchor.equals(at)||!pending.station.equals(old.source.station)||now-pending.time>160){
                note(p,"先普通右击空间锚申请解绑。");return;
            }
            if(now-pending.time<10)return;
            release.remove(p);remove(w,at);note(p,"已解除轨道联动。");return;
        }
        if(p.isShiftKeyDown()){note(p,"请普通右击空间锚绑定。");return;}
        if(!Base77.complete(w,at)){note(p,"请先用物质蓝图完成四期轨道接驳港。");return;}
        var pick=selected.get(p);
        if(pick==null||now<pick.time||now-pick.time>36000||!p.getUUID().equals(pick.source.owner)){
            note(p,"请先持光导器右击自己的穹轨控制器或整机终端。");return;
        }
        var src=pick.source;
        var used=data.receivers.get(src.station);
        if(used!=null){note(p,"该穹轨已绑定 "+used.toShortString()+"，请先到原锚解绑。");return;}
        var from=w.getServer().getLevel(src.dimension);
        var s=station(from,src);
        if(s==null||OrbitMachine.loaded(from,src.origin)&&!ready(from,s)){
            note(p,"穹轨已变更或结构未就绪，请重新选定。");return;
        }
        data.links.put(at.immutable(),new Link(src));data.receivers.put(src.station,at.immutable());
        data.setDirty();selected.remove(p);release.remove(p);
        note(p,"已绑定 "+src.dimension.location()+" "+src.origin.toShortString()+"，每秒检查联动。持光导器再次右击可申请解绑。");
    }
    private static OrbitMachine.Station station(ServerLevel from,Source src){
        if(from==null)return null;
        var s=OrbitMachine.get(from).stations.get(src.origin);
        return s!=null&&src.station.equals(s.id)&&src.owner.equals(s.owner)&&OrbitMoving.active(from,s)?s:null;
    }
    static void remove(ServerLevel w,BlockPos at){
        if(w.dimension()!=HollowGate.KEY)return;
        var data=get(w);var link=data.links.remove(at);
        if(link!=null){data.receivers.remove(link.source.station);data.setDirty();}
    }
    static boolean online(ServerLevel w,BlockPos at){
        if(w.dimension()!=HollowGate.KEY)return false;
        var link=get(w).links.get(at);
        return link!=null&&link.paidUntil>=w.getGameTime();
    }
    static String status(ServerLevel w,BlockPos at){
        if(w.dimension()!=HollowGate.KEY)return "非空腔基地";
        var data=get(w);var link=data.links.get(at);
        if(link==null)return "未绑定 · 用光导器先选穹轨再点空间锚";
        return (online(w,at)?"在线 · ":"离线 · ")+link.message+" · 备用 "+data.reserve.getOrDefault(link.source.station,0)+" 秒";
    }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event){
        if(event.phase!=TickEvent.Phase.END||!(event.level instanceof ServerLevel w)
                ||w.dimension()!=HollowGate.KEY||w.getGameTime()%20!=0)return;
        var data=get(w);
        data.links.forEach((at,link)->{
            link.paidUntil=-1;
            if(!OrbitMachine.loaded(w,at)){link.message="基地未加载";return;}
            if(!Base77.complete(w,at)){link.message="接驳港或原接收塔待修复";return;}

            var src=link.source;
            var from=w.getServer().getLevel(src.dimension);
            var station=station(from,src);
            if(station==null){link.message="原穹轨已失效，请解绑";return;}
            boolean loaded=OrbitMachine.loaded(from,src.origin);
            if(loaded&&!ready(from,station)){link.message="穹轨结构受损或区块未齐";return;}
            if(loaded&&R2Orbit.free(from,station))link.message="四臂已启动";
            else if(loaded&&FoldEnergy.tryRelay(from,src.origin,src.owner,RATE))link.message="轨道供能 2 折能/秒";
            else {
                int left=data.reserve.getOrDefault(src.station,0);
                if(left==0){
                    link.message=!loaded?"轨道未加载":FoldEnergy.enabled(from)?"轨道端缺少本人折能供给":"请启动四臂或启用折能";
                    return;
                }
                if(left==1)data.reserve.remove(src.station);else data.reserve.put(src.station,left-1);
                data.setDirty();link.message="备用供能";
            }
            link.paidUntil=w.getGameTime()+20;
            Rebuild77.pulse(w,at);
            w.sendParticles(ParticleTypes.END_ROD,at.getX()+.5,at.getY()+1.5,at.getZ()+.5,4,.16,.25,.16,.06);
        });
    }
}

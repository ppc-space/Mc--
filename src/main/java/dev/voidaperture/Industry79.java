package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Only positions survive the current scan. No tickets, offline transfers or FoldEnergy. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID)
public final class Industry79 {
    private Industry79(){}
    static int saving(int rank){return Math.min(7,Math.max(0,rank))*5;}
    static int radius(int phase){
        return switch(phase){case 1->16;case 2->24;case 3->36;case 4->48;case 5->72;default->0;};
    }
    private static final Set<String> LOADS=Set.of("well","logic","spectrum","anneal","abyss");
    private static final WeakHashMap<ServerLevel,Map<BlockPos,Bus>> networks=new WeakHashMap<>();
    private static final class Bus {
        BlockPos anchor;
        UUID owner;
        long renewed,lastPulse=Long.MIN_VALUE;
        int cursor,source,moved,previous,limit,rotation;
        String freight="等待调度";
        final List<BlockPos> cells=new ArrayList<>(),loads=new ArrayList<>();
    }
    static void remove(ServerLevel w,BlockPos anchor){
        var buses=networks.get(w);
        if(buses!=null)buses.values().removeIf(bus->anchor.equals(bus.anchor));
    }
    static String status(ServerLevel w,BlockPos center){
        var buses=networks.get(w);
        var bus=buses==null?null:buses.get(center);
        if(bus==null||w.getGameTime()-bus.renewed>=20)return "调度待机";
        if(bus.cells.isEmpty())return "未找到可用的同主电池";
        if(bus.loads.isEmpty())return "未找到可用的同主负载";
        return "电池 "+bus.cells.size()+" · 负载 "+bus.loads.size()+" · 上秒 "+R2Device.le(bus.previous)+" LE";
    }
    static String freight(ServerLevel w,BlockPos center){
        var buses=networks.get(w);
        var bus=buses==null?null:buses.get(center);
        return bus==null||w.getGameTime()-bus.renewed>=20?"等待调度":bus.freight;
    }
    // Read the physical core directly. Frame lookup must not duplicate an endpoint.
    private static R2Device active(ServerLevel w,BlockPos pos,UUID owner){
        var chunk=w.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if(chunk==null||!(chunk.getBlockEntities().get(pos) instanceof R2Device d)||d.isRemoved()
                ||!owner.equals(d.line.owner)||d.line.paused||!d.formed||!w.getWorldBorder().isWithinBounds(pos)
                ||!w.shouldTickBlocksAt(net.minecraft.world.level.ChunkPos.asLong(pos)))return null;
        if(!d.battery()&&!LOADS.contains(d.id())&&!(d.cityDepot&&d.id().equals("depot")))return null;
        // Redstone and frame checks inspect adjacent blocks. Skip unloaded edges.
        for(Direction side:Direction.Plane.HORIZONTAL)if(!w.isLoaded(pos.relative(side)))return null;
        if(!d.line.redstoneOK(w)||!d.structure(w))return null;
        return d;
    }
    private static boolean connected(R2Device d){
        if(!d.battery()&&!LOADS.contains(d.id()))return false;
        for(Direction side:Direction.values())if(d.line.powerFace(side))return true;
        return false;
    }
    private static R2Device endpoint(ServerLevel w,BlockPos pos,UUID owner){
        var d=active(w,pos,owner);
        if(d!=null&&connected(d))return d;
        return null;
    }
    static void tick(ServerLevel w,BlockPos anchor,BlockPos center,int phase,boolean online,UUID owner,boolean enabled){
        if(w.dimension()!=HollowGate.KEY||!w.getServer().isSameThread())return;
        var buses=networks.computeIfAbsent(w,k->new HashMap<>());
        if(phase<2||phase==2&&!enabled||phase>5||owner==null||!w.isLoaded(anchor)||!w.isLoaded(center)){
            buses.remove(center);
            return;
        }
        var bus=buses.computeIfAbsent(center.immutable(),k->new Bus());
        if(bus.renewed==w.getGameTime()&&bus.owner!=null)return;
        bus.owner=owner;bus.anchor=anchor.immutable();bus.renewed=w.getGameTime();
        bus.previous=bus.moved;bus.moved=0;bus.cells.clear();bus.loads.clear();
        // Each pulse lasts four ticks. Overlapping bases still debit the actual source.
        // Phase II can sustain all five simultaneously, including a scan and shielding.
        bus.limit=enabled?336000+(phase-2)*16000:0;
        if(enabled&&phase>=4&&online)bus.limit+=96000;
        var machines=new ArrayList<R2Device>();
        var depots=new ArrayList<R2Device>();
        int r=radius(phase);
        for(int x=(center.getX()-r)>>4;x<=(center.getX()+r)>>4;x++)
            for(int z=(center.getZ()-r)>>4;z<=(center.getZ()+r)>>4;z++){
                var chunk=w.getChunkSource().getChunkNow(x,z);
                if(chunk==null)continue;
                for(var be:chunk.getBlockEntities().values()){
                    if(!(be instanceof R2Device d)||center.distSqr(d.getBlockPos())>r*r)continue;
                    if(active(w,d.getBlockPos(),owner)!=d)continue;
                    if(phase>=3){
                        if(d.cityDepot&&d.id().equals("depot"))depots.add(d);
                        else if(LOADS.contains(d.id()))machines.add(d);
                    }
                    if(enabled&&connected(d))(d.battery()?bus.cells:bus.loads).add(d.getBlockPos());
                }
            }
        if(phase>=3)bus.freight=CityFreight.dispatch(machines,depots,bus.rotation++);
        pulse(w,bus);
    }
    @SubscribeEvent public static void distribute(TickEvent.LevelTickEvent e){
        if(e.phase!=TickEvent.Phase.END||!(e.level instanceof ServerLevel w)||w.dimension()!=HollowGate.KEY)return;
        var buses=networks.get(w);
        if(buses==null)return;
        for(var it=buses.entrySet().iterator();it.hasNext();){
            var entry=it.next();
            var bus=entry.getValue();
            long age=w.getGameTime()-bus.renewed;
            if(age<0||age>20){it.remove();continue;}
            if(age<=0||age>=20||age%4!=0)continue;
            if(!w.isLoaded(entry.getKey())||!w.isLoaded(bus.anchor)||!w.getBlockState(bus.anchor).is(RuinNodes.dormant())){it.remove();continue;}
            pulse(w,bus);
        }
    }
    private static void pulse(ServerLevel w,Bus bus){
        if(bus.lastPulse==w.getGameTime()||bus.cells.isEmpty()||bus.loads.isEmpty())return;
        bus.lastPulse=w.getGameTime();
        int start=Math.floorMod(bus.cursor++,bus.loads.size());
        var targets=new ArrayList<R2Device>();
        for(int i=0;i<bus.loads.size();i++){
            var d=endpoint(w,bus.loads.get((start+i)%bus.loads.size()),bus.owner);
            if(d!=null&&!d.battery())targets.add(d);
        }
        int budget=bus.limit,index=Math.floorMod(bus.source++,bus.cells.size()),exhausted=0;
        // Reserve maintenance first, even after a single batch or with no fuel in slot 0.
        for(int pass=0;pass<2;pass++)for(var target:targets){
            var line=target.line;
            boolean shield=target.id().equals("abyss")&&line.ignited&&line.protect;
            int demand=shield?Production.SHIELD_COST*5:0;
            if(pass==1){
                if(!line.done&&!target.getItem(0).isEmpty())demand+=line.price()*5;
                if(target.id().equals("well")&&line.beam)demand+=100;
            }
            int need=Math.min(budget,Math.min(target.capacity(),demand)-target.energy);
            while(need>0&&exhausted<bus.cells.size()){
                var bank=endpoint(w,bus.cells.get(index),bus.owner);
                int available=bank!=null&&bank.battery()?bank.energy-bank.capacity()/4:0;
                if(available<=0){exhausted++;index=(index+1)%bus.cells.size();continue;}
                int moved=Math.min(need,available);
                bank.energy-=moved;
                target.energy+=moved;
                bus.moved+=moved;budget-=moved;need-=moved;
                bank.setChanged();target.setChanged();
                FactoryIO.mark(bank,"基地送出 "+R2Device.le(moved)+" LE");
                FactoryIO.mark(target,"基地接收 "+R2Device.le(moved)+" LE");
            }
            if(budget<=0||exhausted>=bus.cells.size())return;
        }
    }
}

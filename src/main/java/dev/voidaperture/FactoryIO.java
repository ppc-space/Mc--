package dev.voidaperture;

import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.*;
import java.util.*;

final class FactoryIO {
    static R2Device core(ServerLevel w,BlockPos q){
        if(!w.isLoaded(q))return null;
        if(w.getBlockEntity(q) instanceof R2Device d)return d;
        if(!w.getBlockState(q).is(R2.IRON.get()))return null;
        R2Device result=null;
        for(Direction side:Direction.Plane.HORIZONTAL){
            var p=q.relative(side);
            if(!w.isLoaded(p))return null;
            if(w.getBlockEntity(p) instanceof R2Device d&&d.ironPort(side.getOpposite())){
                if(result!=null||!d.structure(w))return null;
                result=d;
            }
        }
        return result;
    }
    static BlockPos face(R2Device d,Direction side){
        return d.ironPort(side)?d.getBlockPos().relative(side):d.getBlockPos();
    }
    static boolean pair(R2Device from,R2Device to){
        return to!=null&&to!=from&&!to.producer()&&!(from.battery()&&to.battery())&&!Set.of("depot","modified_case").contains(to.id());
    }
    static int need(R2Device d){
        if(d.battery())return 0;
        if(d.id().equals("abyss")&&d.line.ignited)return 2000;
        if(d.id().equals("parallel"))return d.job.isEmpty()?100000:0;
        return d.line.price()+(d.id().equals("well")&&d.line.beam?20:0);
    }
    static void power(ServerLevel w,R2Device from){
        var targets=new ArrayList<R2Device>(6);
        var old=new ArrayList<FoldEnergy.Bank>();
        var net=ApertureManager.get(w);
        for(Direction side:Direction.values()){
            if(!from.line.powerFace(side))continue;
            BlockPos at=face(from,side);
            if(from.line.framed()&&core(w,at)!=from)continue;
            var q=at.relative(side);
            R2Device d=core(w,q);
            if(pair(from,d)&&d.line.powerFace(side.getOpposite())&&!targets.contains(d))targets.add(d);
            if(w.isLoaded(q)&&w.getBlockEntity(q) instanceof FoldEnergy.Bank b&&!b.frozen&&b.owner!=null&&FoldEnergy.enabled(w))old.add(b);
            var a=net.at(new Surface(at,side));
            if(net.locked()||a==null||a.natural()||a.worm()||a.paused||!a.source||!net.ready(w,a))continue;
            if(a.channel!=0&&a.channel!=1)continue;
            var b=FactoryLink.other(w,a);
            if(b==null)continue;
            if(from.energy>=1000&&!from.line.paused&&(from.line.owner==null||from.line.owner.equals(a.owner))){
                int moved=FactoryLink.charge(w,a,b,from.energy/1000);
                if(moved>0){
                    from.energy-=moved*1000;
                    from.setChanged();
                    mark(from,"→ 折跃站 "+moved+" 折能");
                    continue;
                }
            }
            var target=core(b.world(),b.anchor().wall.pos());
            if(pair(from,target)&&target.line.powerFace(b.anchor().wall.face())&&!targets.contains(target))targets.add(target);
        }
        if(!targets.isEmpty()){
            Collections.rotate(targets,from.line.round++%targets.size());
            for(int pass=0;pass<4;pass++)for(var d:targets){
                if(from.energy==0)return;
                if(pass==0&&!d.id().equals("abyss")||pass==1&&d.battery()||pass==2&&d.battery()||pass==3&&!d.battery())continue;
                int amount=Math.min(from.energy,(pass<2?need(d):d.capacity())-d.energy);
                if(amount<=0)continue;
                from.energy-=amount;d.energy+=amount;d.setChanged();from.setChanged();
                mark(from,"→ "+d.getBlockPos().toShortString()+"  "+R2Device.le(amount)+" LE");
                mark(d,"← "+from.getBlockPos().toShortString()+"  "+R2Device.le(amount)+" LE");
            }
        }
        for(var bank:old)if(from.energy>=1000){
            int moved=bank.balance.accept(from.energy/1000);
            if(moved>0){from.energy-=moved*1000;bank.setChanged();from.setChanged();}
        }
    }
    static void mark(R2Device d,String s){d.line.flow=s;d.line.flowTime=d.getLevel().getGameTime();}
    static BaseContainerBlockEntity node(ServerLevel w,BlockPos p){
        var d=core(w,p);if(d!=null)return d;
        if(!w.isLoaded(p))return null;
        var be=w.getBlockEntity(p);
        if(be instanceof RandomizableContainerBlockEntity r
            &&(r instanceof BarrelBlockEntity||r instanceof ChestBlockEntity&&r.getBlockState().getValue(net.minecraft.world.level.block.ChestBlock.TYPE)==net.minecraft.world.level.block.state.properties.ChestType.SINGLE)){
            var t=r.saveWithoutMetadata();if(!t.contains("LootTable")&&!t.contains("Lock"))return r;
        }
        return null;
    }
    static boolean storage(Container c){return !(c instanceof R2Device d)||d.getContainerSize()==45;}
    static void local(ServerLevel w,R2Device d){
        if(d.getContainerSize()==45)return;
        for(Direction side:Direction.values()){
            int mode=d.line.mode(side);
            if(mode<1||mode>3)continue;
            BlockPos at=face(d,side);
            if(core(w,at)!=d)continue;
            var target=node(w,at.relative(side));if(target==null||target==d)continue;
            if(mode==1){
                if(storage(target)&&d.line.ports[side.ordinal()]==1)move(w,target,d,2,false);
                continue;
            }
            if(target instanceof R2Device to&&!storage(to)&&to.line.mode(side.getOpposite())!=1)continue;
            if(d.line.ports[side.ordinal()]==0&&storage(target))continue;
            move(w,d,target,mode,false);
        }
    }
    static R2Device boost(ServerLevel w,BlockPos src){
        for(Direction side:Direction.values()){
            var q=src.relative(side);
            if(w.isLoaded(q)&&w.getBlockEntity(q) instanceof R2Device d&&d.id().equals("merge")&&d.formed&&!d.line.paused&&d.energy>=2000)return d;
        }
        return null;
    }
    // Both endpoints are vanilla single inventories or our own direct slots. No capability callback or in-flight stack.
    static int move(ServerLevel w,BaseContainerBlockEntity from,BaseContainerBlockEntity to,int mode,boolean test){
        if(from==null||to==null)return 0;
        return moveItems(from,to,mode,4,boost(w,from.getBlockPos()),test,null,-1);
    }
    private static String address(Container c){
        return c instanceof BlockEntity be?be.getBlockPos().toShortString():"经洞仓";
    }
    // Local transfers and ordinary apertures share slot, filter and reserve checks.
    static int dispatch(R2Device from,int slot,R2Device to){
        if(from.getLevel()!=to.getLevel()||!from.line.allowed(to))return 0;
        return moveItems(from,to,2,storage(to)?4:1,null,false,null,slot);
    }
    static int moveItems(Container from,Container to,int mode,int limit,R2Device merge,boolean test){
        return moveItems(from,to,mode,limit,merge,test,null,-1);
    }
    // A buffer world is supplied only by same-level ordinary freight. Physical
    // endpoints always determine their own world, including industrial links.
    static int moveItems(Container from,Container to,int mode,int limit,R2Device merge,boolean test,
                         ServerLevel bufferWorld,int sourceSlot){
        if(from==to||storage(from)&&storage(to)||from instanceof BlockEntity a&&a.isRemoved()
                ||to instanceof BlockEntity b&&b.isRemoved())return 0;
        var src=from instanceof R2Device r?r:null;var dst=to instanceof R2Device r?r:null;
        if(src!=null&&src.line.paused||dst!=null&&dst.line.paused)return 0;
        if(src!=null&&!storage(src)&&!src.formed||dst!=null&&!storage(dst)&&!dst.formed)return 0;
        var origin=from instanceof BlockEntity a?a.getLevel():bufferWorld;
        var destination=to instanceof BlockEntity b?b.getLevel():bufferWorld;
        boolean city=sourceSlot>=0;
        for(int index=0;index<(city?1:from.getContainerSize());index++){
            int i=city?sourceSlot:storage(from)?index:8-index;
            if(!storage(from)&&(!src.line.output(i)||mode==3&&i!=7||src.line.filter==1&&i!=8||src.line.filter==2&&i!=7))continue;
            ItemStack v=from.getItem(i);
            if(src!=null&&!src.line.rule.isEmpty()&&!ItemStack.isSameItemSameTags(v,src.line.rule))continue;
            int available=v.getCount()-(src==null?0:src.line.keep);
            if(available<=0||!MachineBoundary.mayHaul(v,origin,destination))continue;
            // Consolidate stored products before opening a fresh slot.
            boolean stackFirst=city&&storage(to);
            for(int pass=0;pass<(stackFirst?2:1);pass++)for(int j=0;j<to.getContainerSize();j++){
                if(!storage(to)&&!dst.line.accept(j,v))continue;
                var t=to.getItem(j);
                if(stackFirst&&t.isEmpty()!=(pass==1))continue;
                if(city&&!storage(to)&&(!t.isEmpty()||j>=dst.line.recipe().inputs().size()))continue;
                if(!t.isEmpty()&&!ItemStack.isSameItemSameTags(v,t))continue;
                int count=Math.min(Math.min(available,merge==null?limit:limit*4),Math.min(v.getMaxStackSize(),to.getMaxStackSize())-t.getCount());
                if(count<=0)continue;
                if(test)return count;
                if(count>limit&&!merge.boost())count=limit;
                var accepted=v.copyWithCount(t.getCount()+count);
                from.removeItem(i,count);to.setItem(j,accepted);from.setChanged();to.setChanged();
                if(src!=null)mark(src,"出库 ×"+count+" → "+address(to));
                if(dst!=null)mark(dst,"入库 ×"+count+" ← "+address(from));
                return count;
            }
        }
        return 0;
    }
    static void probe(ServerLevel w,R2Device d,ServerPlayer p){

        for(Direction side:Direction.values()){
            var at=face(d,side);var q=at.relative(side);
            var n=node(w,q);int mode=d.line.mode(side);
            var endpoint=ApertureManager.get(w).at(new Surface(at,side));
            String info=endpoint!=null?"经洞 "+FactoryLink.LABEL[endpoint.channel]:n==null?"空":n.getDisplayName().getString();
            if(endpoint!=null&&(endpoint.channel>0||endpoint.peer!=null&&endpoint.mode.freight()&&!endpoint.natural()&&!endpoint.worm())){
                var peer=FactoryLink.other(w,endpoint);
                if(peer==null)info+=endpoint.paused?" 已暂停":" 未加载或断开";
                else{
                    info+=" "+peer.address();
                    if(endpoint.source&&peer.station()!=null&&endpoint.mode==SupplyMode.BUFFER){
                        info+=d.line.powerFace(side)?" · 站内 "+peer.station().amount()+" 折能":" · 请开启供能";
                    }else if(endpoint.channel==2||endpoint.channel==0){
                        var local=new FactoryLink.End(w,endpoint);
                        var from=endpoint.source?local:peer;
                        var to=endpoint.source?peer:local;
                        if(endpoint.channel==0){
                            if(!from.anchor().buffer.isEmpty())info+=" · 优先发送洞仓";
                            else if(from.anchor().mode==SupplyMode.EXPRESS&&MachineLink.status(w,local.data(),from.anchor(),to.anchor(),SupplyMode.EXPRESS)!=MachineLink.Status.OK)
                                info+=" · 等待快运供能";
                            else info+=" ×"+Freight.automatic(w,from.anchor(),to.anchor(),true);
                        }else info+=" ×"+(FactoryLink.compatible(from,to,2)?
                            move(from.world(),from.node(),to.node(),from.machine()==null?2:from.machine().line.mode(from.anchor().wall.face()),true):0);
                    }
                }
            }else if(n!=null&&(mode==1||mode==2||mode==3))info+=" ×"+(mode==1?move(w,n,d,2,true):move(w,d,n,mode,true));
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(side+" "+Production.PORT[mode]+" · "+info));
        }
        Gate.note(p,"试送未扣料 · 结果见聊天栏");
    }
    static String preview(ServerLevel w,R2Device d){
        int n=0;var center=new net.minecraft.world.level.ChunkPos(d.getBlockPos());
        for(int x=center.x-2;x<=center.x+2;x++)for(int z=center.z-2;z<=center.z+2;z++){
            var c=w.getChunkSource().getChunkNow(x,z);if(c==null)continue;
            for(var be:c.getBlockEntities().values())if(be instanceof R2Device q&&q.line.donate&&d.line.allowed(q)){
                n++;if(d.line.owner!=null&&w.getServer().getPlayerList().getPlayer(d.line.owner) instanceof ServerPlayer){
                    var p=w.getServer().getPlayerList().getPlayer(d.line.owner);
                    p.sendSystemMessage(net.minecraft.network.chat.Component.literal(q.getBlockPos().toShortString()+" "+q.getItem(0)+" · "+R2Device.le(q.energy)+" LE"));
                }
            }
        }
        return "授权节点 "+n+" · 每秒可能消耗首件原料和能量";
    }
}

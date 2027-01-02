package dev.voidaperture.orbitprint;

import dev.voidaperture.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static dev.voidaperture.orbitprint.Blueprint.*;
import static dev.voidaperture.orbitprint.WarpPreview.*;

/** Server transactions for the selected order. */
@Mod.EventBusSubscriber(modid=OrbitPrint.ID)
public final class WarpSurvival {
    private WarpSurvival(){}
    static boolean survival(ServerPlayer p){
        return p.isAlive()&&p.mayBuild()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL
            &&!(p instanceof net.minecraftforge.common.util.FakePlayer);
    }
    static boolean validPlayer(ServerLevel w,ServerPlayer p,BlockPos origin){
        return p!=null&&p.serverLevel()==w&&survival(p)&&w.getServer().isSameThread()
            &&w.getServer().getPlayerList().getPlayer(p.getUUID())==p
            &&origin.distToCenterSqr(p.position())<=64&&w.mayInteract(p,origin);
    }
    static boolean stationLoaded(ServerLevel w,ServerPlayer p,BlockPos at){
        return at!=null&&w.hasChunkAt(at)&&w.getBlockEntity(at) instanceof Node n&&n.station()&&!n.isRemoved()
            &&n.allowed(p)&&w.getWorldBorder().isWithinBounds(at)&&MachineBoundary.permits(w,at);
    }
    static boolean station(ServerLevel w,Node n,ServerPlayer p){
        return validPlayer(w,p,n.getBlockPos())&&stationLoaded(w,p,n.getBlockPos())
            &&w.getBlockEntity(n.getBlockPos())==n&&FoldWorldProfile.industry(w);
    }
    static BlockPos core(Node n){
        int shift=n.kind==WarpKind.ORBIT?14:WarpPattern.of(n.kind).shift;
        return n.center().relative(n.forward().getOpposite(),shift);
    }
    static boolean clear(ServerLevel w,BlockPos at,ServerPlayer p){
        return clear(w,at,p,null);
    }
    static boolean clear(ServerLevel w,BlockPos at,ServerPlayer p,BlockPos station){
        return w.hasChunkAt(at)&&!w.isOutsideBuildHeight(at)&&w.getWorldBorder().isWithinBounds(at)
            &&w.mayInteract(p,at)&&!ProjectionClaims.blockedForStationPart(w,at,station)&&w.getBlockState(at).isAir()
            &&w.getBlockEntity(at)==null&&WarpBook.get(w).member(at)==null;
    }
    private static boolean creativeStation(ServerLevel w,Node n,ServerPlayer p){
        return p!=null&&p.isCreative()&&p.serverLevel()==w&&n.allowed(p)&&!n.isRemoved()
            &&n.pending==null&&n.target!=null&&w.hasChunkAt(n.getBlockPos())&&w.getBlockEntity(n.getBlockPos())==n;
    }
    static boolean directValid(ServerLevel w,Node n,ServerPlayer p){
        return n.stage==Stage.IN&&p!=null&&p.getUUID().equals(n.creativeBuilder)
            &&(n.localJob==null?creativeStation(w,n,p):n.kind==n.localJob&&HollowAssembly.allowed(w,n,p));
    }
    static void direct(Node n,ServerPlayer p){
        var w=p.serverLevel();
        if(n.stage!=Stage.PLAN||!(p.isCreative()?creativeStation(w,n,p):HollowAssembly.allowed(w,n,p))||!site(w,n,p))return;
        n.localJob=p.isCreative()?null:n.kind;
        n.creativeBuilder=p.getUUID();
        n.stage=Stage.IN;n.started=w.getGameTime();n.sync();
    }
    static void completeDirect(Node n){
        var w=(ServerLevel)n.getLevel();
        var p=w.getServer().getPlayerList().getPlayer(n.creativeBuilder);
        var origin=core(n);
        boolean done=false;
        try{
            long age=w.getGameTime()-n.started;
            if(age<44||age>64||!directValid(w,n,p)||!site(w,n,p))return;
            done=n.kind==WarpKind.ORBIT?place(w,p,n,null):WarpConstruction.place(w,p,n,null);
        }finally{
            n.creativeBuilder=null;n.localJob=null;
            if(done)n.clearTarget();else n.stage=Stage.PLAN;
            if(!n.isRemoved())n.sync();
            if(p!=null)say(p,done?n.kind.title+"已建造，核心坐标 "+origin.toShortString():
                "建造中断，已保留投影。请检查场地、模式和方块保护。");
        }
    }
    private static boolean site(ServerLevel w,Node n,ServerPlayer p){
        if(!p.isCreative()&&HollowAssembly.local(w,n.kind)){
            if(!HollowAssembly.pay(p,n.kind,false)){say(p,"背包需备齐无附加数据的 "+n.kind.plan.materials()+"  临时信标×1。");return false;}
        }else if(!p.isCreative()&&!WarpUpgrade.permits(w,n,p))return false;
        n.coverage();
        if(!n.outside.isEmpty()){n.report(p);n.sync();return false;}
        if(n.kind!=WarpKind.ORBIT)return WarpConstruction.site(w,n,p);
        var origin=core(n);
        // Query entities once. A player in an unoccupied gap is fine.
        var entities=w.getEntities((net.minecraft.world.entity.Entity)null,
            new AABB(n.center()).inflate(15,33,15),e->!e.isSpectator());
        for(int i=-1;i<PrismPlan.TRIO.count();i++){
            BlockPos at=i<0?origin:Printer.target(origin,i,n.turns,PrismPlan.TRIO);
            if(!clear(w,at,p)){
                say(p,"请检查区块、净空、边界和建造权限："+at.toShortString());return false;
            }
            for(var ent:entities)if(ent.getBoundingBox().intersects(new AABB(at))){
                say(p,"施工位置有实体："+at.toShortString());return false;
            }
        }
        return true;
    }
    static void start(Node n,ServerPlayer p){
        if(n.stage!=Stage.PLAN||n.target==null)return;
        ServerLevel w=p.serverLevel();
        if(!FoldWorldProfile.industry(w)){say(p,"生存折跃需要工业模式。");return;}
        if(!station(w,n,p)){
            say(p,"请靠近折跃站并确认操作权限。");return;
        }
        if(!WarpUpgrade.permits(w,n,p))return;
        var entry=WarpBook.get(w).find(n.getBlockPos(),n.kind,n.slot);
        if(entry==null){say(p,"请连接供料箱或从背包交料。");return;}
        if(entry.locked()){say(p,entry.interrupted?"操作曾中断，账目已冻结，请核查。":"该订单正在折跃。");return;}
        if(!entry.order.ready()){
            say(p,entry.core!=null?"本单已部署，请从核心回收："+entry.core.toShortString():"原料不足，请查看当前工单。");return;
        }
        int cost=entry.order.cost();
        if(n.power.amount()+FoldEnergy.availableAt(w,n.getBlockPos(),p.getUUID())<cost){
            say(p,"需要 "+cost+" 折能。用经洞从发电机直充折跃站，或在折跃站旁放蓄能设备。");return;
        }
        if(!site(w,n,p))return;
        entry.pending=n;n.pending=entry;n.operator=p.getUUID();n.stage=Stage.IN;n.started=w.getGameTime();n.sync();
        say(p,"请留在折跃站 8 格内。实体成型后扣 "+cost+" 折能。");
    }
    static void cancel(Node n){
        if(n.creativeBuilder!=null){n.creativeBuilder=null;n.localJob=null;n.stage=Stage.PLAN;}
        if(n.pending==null)return;
        if(n.pending.pending==n)n.pending.pending=null;
        n.pending=null;n.operator=null;n.stage=Stage.PLAN;
    }
    static void complete(Node n){
        var w=(ServerLevel)n.getLevel();
        var p=n.operator==null?null:w.getServer().getPlayerList().getPlayer(n.operator);var entry=n.pending;
        // Recheck placement rights before spending the shared order and station power.
        var actor=station(w,n,p)?p:w.players().stream().filter(q->station(w,n,q))
            .sorted(java.util.Comparator.comparingDouble(q->n.getBlockPos().distToCenterSqr(q.position())))
            .filter(q->site(w,n,q)).findFirst().orElse(null);
        if(actor!=null&&actor!=p){n.operator=actor.getUUID();say(actor,"已接管折跃施工，使用原订单和站点折能。");}
        finish(n,w,actor,entry);
    }
    private static void finish(Node n,ServerLevel w,ServerPlayer p,WarpBook.Entry entry){
        boolean ok=false;
        try{
            if(w.getGameTime()<n.started||w.getGameTime()-n.started>64||!station(w,n,p)||entry.pending!=n
                ||entry.interrupted||WarpBook.get(w).find(n.getBlockPos(),n.kind,n.slot)!=entry||!entry.order.ready()||!site(w,n,p))return;
            int cost=entry.order.cost();
            ok=n.power.pay(w,p.getUUID(),cost,()->n.kind==WarpKind.ORBIT?place(w,p,n,entry):WarpConstruction.place(w,p,n,entry));
            if(ok)say(p,n.kind.title+" #"+(n.slot+1)+" 已落位 · 已扣 "+cost+" 折能。核心 "+core(n).toShortString()
                +(n.kind==WarpKind.ORBIT?"，生产主控器在正上方两格。":"。停机清空后潜行空手右击核心两次回收。"));
        }finally{
            cancel(n);if(ok)n.clearTarget();else n.stage=Stage.PLAN;
            if(!n.isRemoved())n.sync();
            if(!ok&&p==null)for(var other:w.players()){
                if(other.isAlive()&&n.allowed(other)&&n.getBlockPos().distToCenterSqr(other.position())<=1024)
                    say(other,"无人可接管，已保留投影和订单，请靠近折跃站重新部署。");
            }
            if(!ok&&p!=null)say(p,entry.interrupted?"施工异常，订单冻结，请核查。":"折跃取消，未扣折能。请检查站点、供能、保护规则和周围空间。");
        }
    }
    static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private static boolean place(ServerLevel w,ServerPlayer p,Node n,WarpBook.Entry e){
        var origin=core(n);var stationPos=n.getBlockPos();var book=WarpBook.get(w);
        var snapshots=new ArrayList<BlockSnapshot>(PrismPlan.TRIO.count()+1);
        var installed=new ArrayList<BlockEntity>(PrismPlan.TRIO.count()+1);
        var next=e==null?null:e.order.deploy(p.getUUID());
        if(e!=null)book.begin(w,stationPos,e);
        boolean committed=false;
        Printer printer=null;
        try{
            for(int i=-1;i<PrismPlan.TRIO.count();i++){
                var at=i<0?origin:printer.target(i);
                if(!w.hasChunkAt(at)||!w.getBlockState(at).isAir())return false;
                var state=i<0?OrbitPrint.core.defaultBlockState():OrbitPrint.surface(i,n.turns,PrismPlan.TRIO,true);
                var before=BlockSnapshot.create(w.dimension(),w,at);
                if(!w.setBlock(at,state,FLAGS))return false;
                var be=w.getBlockEntity(at);snapshots.add(before);installed.add(be);
                if(i<0){
                    if(!(be instanceof Printer pr))return false;
                    printer=pr;pr.beginWarp(p,n.turns,e==null?null:stationPos);
                }else{
                    if(!(be instanceof Member m))return false;
                    m.bind(printer,i,false);
                }
            }
            if(ForgeEventFactory.onMultiBlockPlace(p,snapshots,Direction.UP)||(e==null?!directValid(w,n,p):
                    !station(w,n,p)||n.pending!=e||e.pending!=n||!stationPos.equals(e.stationPos))||!w.getBlockState(origin).is(OrbitPrint.core))return false;
            n.coverage();if(!n.outside.isEmpty()||e!=null&&!WarpUpgrade.permits(w,n,p))return false;
            for(int j=0;j<snapshots.size();j++){
                var at=snapshots.get(j).getPos();
                if(!w.hasChunkAt(at)||w.getBlockEntity(at)!=installed.get(j)||!w.mayInteract(p,at)
                    ||ProjectionClaims.blocked(w,at)||j>0&&w.getBlockState(at)!=OrbitPrint.surface(j-1,n.turns,PrismPlan.TRIO,true))return false;
            }
            printer.finishWarp();
            if(!printer.verifyProduction(at->true))return false;
            if(e==null){committed=OrbitMachine.commissionCreative(w,p,printer.target(CONSOLE),printer);return committed;}
            if(e.seal!=null&&!OrbitMachine.restoreWarp(w,p,printer.target(CONSOLE),printer,ItemStack.of(e.seal.copy())))return false;
            e.order=next;e.core=origin;e.printer=printer.station;e.seal=null;
            committed=true;return true;
        }finally{
            boolean clean=true;
            if(!committed){
                if(printer!=null)printer.warpRemoval(true);
                for(int k=snapshots.size()-1;k>=0;k--){
                    var old=snapshots.get(k);var at=old.getPos();var be=installed.get(k);
                    if(!w.hasChunkAt(at)){clean=false;continue;}
                    if(w.getBlockState(at).isAir())continue;
                    if(be==null||w.getBlockEntity(at)!=be){clean=false;continue;}
                    if(be instanceof Member m)m.suppressRemoval();
                    if(!old.restore(true,false))clean=false;
                }
            }
            if(clean&&e!=null)book.finish(stationPos,e);
            if(committed)printer.scheduleWarpRefresh();
        }
    }

    record Target(BlockPos pos,BlockState state,BlockEntity be){
        boolean same(ServerLevel w){
            return w.hasChunkAt(pos)&&w.getBlockState(pos)==state&&w.getBlockEntity(pos)==be&&(be==null||!be.isRemoved());
        }
    }
    private record Removal(ServerLevel level,BlockPos at){}
    private static final ThreadLocal<Removal> CHECKING=new ThreadLocal<>();
    public static boolean checkingRemoval(ServerLevel w,BlockPos pos){
        var r=CHECKING.get();return r!=null&&r.level==w&&r.at.equals(pos);
    }
    static boolean mayRemove(ServerLevel w,ServerPlayer p,Target cell){
        if(!cell.same(w)||!w.mayInteract(p,cell.pos)||!w.getWorldBorder().isWithinBounds(cell.pos)
            ||!MachineBoundary.permits(w,cell.pos)||CHECKING.get()!=null)return false;
        CHECKING.set(new Removal(w,cell.pos));
        try{return ForgeHooks.onBlockBreakEvent(w,p.gameMode.getGameModeForPlayer(),p,cell.pos)>=0;}
        finally{CHECKING.remove();}
    }
    static void recover(Printer pr,ServerPlayer p){
        recover(pr,p,false);
    }
    public static void recoverFromConsole(Printer pr,ServerPlayer p){
        if(pr.isWarp()&&pr.getLevel()==p.serverLevel()&&pr.controls(p))recover(pr,p,true);
    }
    private static void recover(Printer pr,ServerPlayer p,boolean confirmed){
        var w=p.serverLevel();var origin=pr.getBlockPos();var stationPos=pr.warpLink;
        if(!validPlayer(w,p,origin)||!pr.controls(p)||!survival(p)){say(p,"仅生存模式可回收。");return;}
        if(!confirmed&&(!p.isShiftKeyDown()||!p.getMainHandItem().isEmpty())){
            say(p,"折跃整机 · 潜行空手右击两次回收。原折跃站 "+stationPos.toShortString());return;
        }
        var book=WarpBook.get(w);var e=book.at(origin);
        if(!stationLoaded(w,p,stationPos)||e==null||!stationPos.equals(e.stationPos)||e.locked()||!e.owns(pr)){
            say(p,"请加载原折跃站并确认订单状态："+stationPos.toShortString());return;
        }
        long now=w.getGameTime();
        if(!confirmed&&(!p.getUUID().equals(pr.confirming)||pr.recoveryUntil<=now||pr.recoveryUntil>now+100)){
            pr.confirming=p.getUUID();pr.recoveryUntil=now+100;say(p,"5 秒内再次潜行空手右击确认，免费收回整机，不返散件。");return;
        }
        pr.recoveryUntil=0;pr.confirming=null;
        var cells=new ArrayList<Target>();
        for(int i=0;i<pr.total();i++){
            var pos=pr.target(i);
            if(!w.hasChunkAt(pos)){say(p,"请加载整阵后再回收。");return;}
            var be=w.getBlockEntity(pos);
            if(be instanceof Member part&&part.belongs(pr,i)&&part.warped()&&!part.wasPaid())
                cells.add(new Target(pos,w.getBlockState(pos),be));
            else if(be instanceof Member part&&part.belongs(pr,i)){
                say(p,"构件归属异常，已停止回收。");return;
            }
        }
        cells.add(new Target(origin,pr.getBlockState(),pr));
        for(var cell:cells)if(!mayRemove(w,p,cell)){say(p,"拆除被阻止："+cell.pos.toShortString());return;}
        if(!validPlayer(w,p,origin)||!stationLoaded(w,p,stationPos)||e.locked()||!e.owns(pr)||cells.stream().anyMatch(c->!c.same(w))){
            say(p,"回收前状态变化，已停止。");return;
        }
        var center=pr.center();var next=e==null?null:e.order.recover();
        if(e!=null)book.begin(w,stationPos,e);
        boolean[] rollbackFailed={false};
        boolean ok=OrbitMachine.withPrinterDismantle(w,p,pr.target(CONSOLE),token->{
            var saved=new ArrayList<BlockSnapshot>();
            boolean committed=false;
            pr.warpRemoval(true);
            try{
                for(var c:cells){
                    if(!c.same(w))return false;
                    saved.add(BlockSnapshot.create(w.dimension(),w,c.pos));
                    if(c.be instanceof Member part)part.suppressRemoval();
                    if(!w.setBlock(c.pos,Blocks.AIR.defaultBlockState(),FLAGS))return false;
                }
                if(!validPlayer(w,p,origin)||!stationLoaded(w,p,stationPos))return false;
                e.seal=OrbitMachine.portableOrbitCore(token)?token.save(new net.minecraft.nbt.CompoundTag()):null;
                committed=true;return true;
            }finally{
                if(!committed){
                    for(int k=saved.size()-1;k>=0;k--){
                        var c=cells.get(k);
                        if(!c.same(w)&&(!w.hasChunkAt(c.pos)||!w.getBlockState(c.pos).isAir()
                            ||!saved.get(k).restore(true,false)))rollbackFailed[0]=true;
                        if(w.hasChunkAt(c.pos)&&w.getBlockEntity(c.pos) instanceof Member part)part.resumeRemoval();
                    }
                    pr.warpRemoval(false);
                }
            }
        });
        if(ok){e.order=next;e.core=null;e.printer=null;}
        if(!rollbackFailed[0])book.finish(stationPos,e);
        if(ok){
            say(p,"整机已封存到原折跃站，重新部署消耗 800 折能。");
            WarpReturn.send(w,center,pr.turns,WarpKind.ORBIT);
        }else say(p,rollbackFailed[0]?"回滚不完整，订单已冻结。":"回收失败。请停用四臂，清空库存、基片、样本和工单，并撤销出货授权。");
    }
    private static boolean protectedAt(ServerLevel w,BlockPos pos){
        if(!w.hasChunkAt(pos))return false;
        if(WarpBook.get(w).member(pos)!=null)return true;
        var block=w.getBlockState(pos).getBlock();
        if(block==DEVICES[0])return WarpBook.get(w).blocked(pos);
        if(block!=OrbitPrint.core&&block!=OrbitPrint.part&&block!=OrbitPrint.console)return false;
        var be=w.getBlockEntity(pos);
        return be instanceof Printer pr&&pr.isWarp()||be instanceof Member m&&m.warped();
    }
    @SubscribeEvent public static void protect(BlockEvent.BreakEvent event){
        if(event.getLevel() instanceof ServerLevel w&&event.getState().is(OrbitPrint.core)
                &&w.getBlockEntity(event.getPos()) instanceof Printer pr&&pr.protectsCore()
                &&!(event.getPlayer().isCreative()&&event.getPlayer().isShiftKeyDown())){
            event.setCanceled(true);
            say(event.getPlayer(),event.getPlayer().isCreative()?"已保护穹轨。潜行破坏核心会拆除整机。":"已保护穹轨。请右键打印核心，选择一键拆除并归还。");
            return;
        }
        if(event.getLevel() instanceof ServerLevel w&&protectedAt(w,event.getPos())
            &&!checkingRemoval(w,event.getPos())){
            event.setCanceled(true);say(event.getPlayer(),"折跃站有工单或构件属于折跃整机。备料可在对应工单中撤回。");
            return;
        }
        if(event.getLevel() instanceof ServerLevel w&&event.getState().is(DEVICES[0])
                &&w.getBlockEntity(event.getPos()) instanceof Node n&&n.power.amount()>0&&!event.getPlayer().isShiftKeyDown()){
            event.setCanceled(true);
            say(event.getPlayer(),"站内还有 "+n.power.amount()+" 折能，潜行拆除会放弃余量。");
        }
    }
    @SubscribeEvent public static void protectBlast(ExplosionEvent.Detonate event){
        if(event.getLevel() instanceof ServerLevel w)event.getAffectedBlocks().removeIf(pos->protectedAt(w,pos)
                ||w.hasChunkAt(pos)&&w.getBlockState(pos).is(OrbitPrint.core)
                &&w.getBlockEntity(pos) instanceof Printer pr&&pr.protectsCore());
    }
}

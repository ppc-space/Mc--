package dev.voidaperture.orbitprint;

import dev.voidaperture.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import static dev.voidaperture.orbitprint.WarpPreview.*;
import static dev.voidaperture.orbitprint.WarpSurvival.*;

/** The small structures use their own real blocks, facing rules, ports and owner registries. */
@Mod.EventBusSubscriber(modid=OrbitPrint.ID)
public final class WarpConstruction {
    private WarpConstruction(){}
    static boolean site(ServerLevel w,Node n,ServerPlayer p){
        var origin=core(n);
        boolean local=HollowAssembly.local(w,n.kind);
        if(n.kind.hollowOnly()&&!local){say(p,"该机型仅能在折光空腔施工。");return false;}
        if(n.kind.device!=null&&(!w.hasChunkAt(origin.above())||!w.isInWorldBounds(origin.above())||!w.isEmptyBlock(origin.above()))){
            say(p,"请保留加工核心上方净空。");return false;
        }
        if(!WarpMachines.vacant(w,origin)){say(p,"控制器位置已有机器记录。");return false;}
        for(var cell:WarpPattern.of(n.kind).pieces(origin,n.turns)){
            var at=cell.at();
            if(!(local?HollowAssembly.space(w,at,p)&&w.isEmptyBlock(at)&&w.getBlockEntity(at)==null:clear(w,at,p))||!WarpMachines.available(w,at,origin)
                ||!w.getEntities((net.minecraft.world.entity.Entity)null,new AABB(at),ent->!ent.isSpectator()).isEmpty()){
                say(p,"请检查结构空间、光路和权限："+at.toShortString());return false;
            }
        }
        return true;
    }
    static boolean place(ServerLevel w,ServerPlayer p,Node n,WarpBook.Entry e){
        var origin=core(n);var stationPos=n.getBlockPos();var book=WarpBook.get(w);
        var pieces=WarpPattern.of(n.kind).pieces(origin,n.turns);
        boolean local=HollowAssembly.local(w,n.kind);
        if(local&&e!=null||n.kind.hollowOnly()&&!local)return false;
        var before=new ArrayList<BlockSnapshot>();
        var installed=new ArrayList<Target>();
        var next=e==null?null:e.order.deploy(p.getUUID());
        boolean committed=false;
        if(e!=null)book.begin(w,stationPos,e);
        try{
            for(var piece:pieces){
                if(piece.state()==null)continue;
                var pos=piece.at();
                if(!(local?HollowAssembly.space(w,pos,p)&&w.isEmptyBlock(pos)&&w.getBlockEntity(pos)==null:clear(w,pos,p)))return false;
                var snap=BlockSnapshot.create(w.dimension(),w,pos);
                if(!w.setBlock(pos,piece.state(),FLAGS))return false;
                before.add(snap);installed.add(new Target(pos,piece.state(),w.getBlockEntity(pos)));
            }
            if(ForgeEventFactory.onMultiBlockPlace(p,before,Direction.UP)||(e==null?!directValid(w,n,p):
                    !station(w,n,p)||n.pending!=e||e.pending!=n||!stationPos.equals(e.stationPos))||e!=null&&!WarpUpgrade.permits(w,n,p)
                ||!WarpMachines.vacant(w,origin)||installed.stream().anyMatch(c->!c.same(w)))return false;
            n.coverage();if(!n.outside.isEmpty())return false;
            for(var cell:pieces){
                var at=cell.at();
                if(!w.hasChunkAt(at)||!w.mayInteract(p,at)||(local?!HollowAssembly.space(w,at,p):ProjectionClaims.blocked(w,at))
                    ||!WarpMachines.available(w,at,origin)||cell.state()==null&&!clear(w,at,p))return false;
            }
            if(n.kind.device!=null&&!w.isEmptyBlock(origin.above()))return false;
            if(!WarpMachines.form(w,origin,p,n.kind))return false;
            if(local&&!p.isCreative()&&!HollowAssembly.pay(p,n.kind,true))return false;
            if(e==null){committed=true;return true;}
            e.turns=n.turns;e.printer=UUID.randomUUID();e.core=origin;
            e.positions=installed.stream().mapToLong(c->c.pos().asLong()).toArray();
            e.order=next;committed=true;return true;
        }finally{
            boolean clean=true;
            if(!committed){
                for(int i=installed.size()-1;i>=0;i--){
                    var c=installed.get(i);
                    if(!w.hasChunkAt(c.pos())){clean=false;continue;}
                    if(w.getBlockState(c.pos()).isAir())continue;
                    if(!w.getBlockState(c.pos()).is(c.state().getBlock())||w.getBlockEntity(c.pos())!=c.be()
                        ||!before.get(i).restore(true,false))clean=false;
                }
            }
            if(clean&&e!=null)book.finish(stationPos,e);
        }
    }

    // The ring's four probes are vanilla blocks. Stop pistons before they detach a probe.
    @SubscribeEvent public static void piston(PistonEvent.Pre event){
        if(!(event.getLevel() instanceof ServerLevel w))return;
        var helper=event.getStructureHelper();
        if(helper==null||!helper.resolve())return;
        var book=WarpBook.get(w);
        if(helper.getToPush().stream().anyMatch(at->book.member(at)!=null)
            ||helper.getToDestroy().stream().anyMatch(at->book.member(at)!=null))event.setCanceled(true);
    }

    /** Return false to pass through ordinary controller actions, including black hole shutdown. */
    public static boolean interact(ServerPlayer p,BlockPos pos){
        if(!p.isShiftKeyDown()||!p.getMainHandItem().isEmpty()||!survival(p))return false;
        var w=p.serverLevel();var book=WarpBook.get(w);var e=book.at(pos);
        if(e==null||e.order.kind==WarpKind.ORBIT)return false;
        var kind=e.order.kind;
        if(!validPlayer(w,p,pos)||e.locked()||kind.device!=null&&!p.getUUID().equals(e.order.owner)&&!p.hasPermissions(2)){say(p,"当前无法回收，请确认订单与权限。");return true;}
        if(!WarpMachines.idle(w,pos,e.order.owner,kind)){
            e.confirmUntil=0;
            if(kind==WarpKind.SINGULARITY)return false;
            say(p,kind.device!=null?"请清空设备库存，结束批次并解除校准。":kind==WarpKind.RING?"请先清空投影仪、领取结算并解除隔离。":"请先停机并解除绑定。");return true;
        }
        if(!stationLoaded(w,p,e.stationPos)){say(p,"请加载原折跃站："+e.stationPos.toShortString());return true;}
        long now=w.getGameTime();
        if(!p.getUUID().equals(e.confirming)||e.confirmUntil<=now||e.confirmUntil>now+100){
            e.confirming=p.getUUID();e.confirmUntil=now+100;
            if(kind.device!=null){
                say(p,"5 秒内再次潜行空手右击回收"+kind.title+"。余能、燃料进度和端口设置将清空。");
                return true;
            }
            say(p,"5 秒内再次潜行空手右击，回收"+kind.title+" #"+(e.slot+1)+"。搬家会清空路由设置与演算进度。");
            return true;
        }
        e.confirmUntil=0;
        if(!recover(w,p,book,e))say(p,e.interrupted?"回滚不完整，订单已冻结。":"请检查区块、结构、权限，并移除附着的孔隙。");
        return true;
    }
    private static boolean recover(ServerLevel w,ServerPlayer p,WarpBook book,WarpBook.Entry e){
        var kind=e.order.kind;var core=e.core;var pattern=WarpPattern.of(kind);
        var cells=new ArrayList<Target>();
        // Older orders own only the cross, never remove anything outside that footprint.
        var pieces=pattern.pieces(core,e.turns);
        if(e.oldFactory()){
            pieces=new ArrayList<>();
            for(long raw:e.positions){
                var pos=BlockPos.of(raw);
                boolean control=pos.equals(core);
                var block=net.minecraft.world.level.block.Block.byItem(R2.item(control?kind.device:"rift_iron_block"));
                pieces.add(new WarpPattern.Piece(pos,block.defaultBlockState(),
                    control?StructureGuide.Role.CORE:StructureGuide.Role.FRAME));
            }
        }
        for(var piece:pieces){
            var at=piece.at();
            if(!w.hasChunkAt(at))return false;
            if(piece.state()==null)continue;
            if(book.member(at)!=e||!w.getBlockState(at).is(piece.state().getBlock()))return false;
            for(var side:Direction.values())if(MachineBoundary.mounted(w,at,side)
                ||MachineBoundary.mounted(w,at.relative(side),side.getOpposite()))return false;
            var c=new Target(at,w.getBlockState(at),w.getBlockEntity(at));
            if(!mayRemove(w,p,c))return false;
            cells.add(c);
        }
        if(cells.size()!=e.positions.length||!validPlayer(w,p,core)||!stationLoaded(w,p,e.stationPos)||book.at(core)!=e||e.locked()
            ||!WarpMachines.idle(w,core,e.order.owner,kind)||cells.stream().anyMatch(c->!c.same(w)))return false;
        var next=e==null?null:e.order.recover();
        var center=e.oldFactory()?core:Printer.offset(core,e.turns,0,0,-pattern.shift);
        // Detach the controller first. Native removal can reset port display states.
        cells.sort(Comparator.comparing(c->!core.equals(c.pos())));
        var snapshots=cells.stream().map(c->BlockSnapshot.create(w.dimension(),w,c.pos())).toList();
        boolean committed=false;
        int removed=0;
        book.begin(w,e.stationPos,e);
        try{
            for(var c:cells){
                if(!w.hasChunkAt(c.pos())||!w.getBlockState(c.pos()).is(c.state().getBlock())
                    ||w.getBlockEntity(c.pos())!=c.be()||!w.setBlock(c.pos(),Blocks.AIR.defaultBlockState(),FLAGS))return false;
                removed++;
            }
            if(!stationLoaded(w,p,e.stationPos))return false;
            e.order=next;e.core=null;e.printer=null;e.positions=new long[0];committed=true;
        }finally{
            boolean restored=true;
            if(!committed&&removed>0){
                for(int i=removed-1;i>=0;i--){
                    var at=cells.get(i).pos();
                    if(!w.hasChunkAt(at)||!w.getBlockState(at).isAir()||!snapshots.get(i).restore(true,false))restored=false;
                }
                if(restored)restored=WarpMachines.form(w,core,p,kind);
            }
            if(restored)book.finish(e.stationPos,e);
        }
        WarpReturn.send(w,center,e.turns,kind);
        say(p,kind.title+" #"+(e.slot+1)+" 已封存。再次部署需 "+kind.move+" 折能。");return true;
    }
}

package dev.voidaperture.orbitprint;

import dev.voidaperture.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import static dev.voidaperture.orbitprint.WarpPreview.*;
import static dev.voidaperture.orbitprint.WarpUpgrade.*;

/** One paid layer at a time. Only the server holds the payment record. */
final class StationLift {
    static final int DURATION=58;
    record Job(int layer,long mask,long start,UUID buyer,boolean paid){
        void write(CompoundTag t,boolean save){
            t.putInt("LiftTier",layer);if(mask>>>24==0)t.putInt("LiftCells",(int)mask);else t.putLong("LiftCells",mask);t.putLong("LiftStart",start);
            if(save&&buyer!=null){t.putUUID("LiftBuyer",buyer);t.putBoolean("LiftPaid",paid);}
        }
    }
    static Job read(CompoundTag t,List<Cell> plan){
        int tier=t.getInt("LiftTier");long mask=t.getLong("LiftCells");
        if(tier<1||tier>5||(mask&~layerMask(plan,tier))!=0)return null;
        return new Job(tier,mask,t.getLong("LiftStart"),t.hasUUID("LiftBuyer")?t.getUUID("LiftBuyer"):null,t.getBoolean("LiftPaid"));
    }
    static long layerMask(List<Cell> plan,int tier){
        long mask=0;
        for(int i=0;i<plan.size();i++)if(plan.get(i).tier()==tier)mask|=1L<<i;
        return mask;
    }
    private static int[] parts(List<Cell> plan,long mask){
        var counts=new int[PARTS.length];
        for(int i=0;i<plan.size();i++)if((mask&(1L<<i))!=0)counts[plan.get(i).part()]++;
        return counts;
    }
    private static boolean matches(ItemStack stack,int part){
        return stack.is(WarpPart.BLOCKS[part].asItem())&&!stack.hasTag()&&MachineBoundary.mayHaul(stack);
    }
    static int count(ServerPlayer p,int part){
        int n=0;
        for(var stack:p.getInventory().items)if(matches(stack,part))n+=stack.getCount();
        return n;
    }
    private static BlockPos at(Node n,Cell c){return n.getBlockPos().offset(c.x(),c.y(),c.z());}
    // The support plane is below y=0. Test only the collision volumes being added.
    // A player operating the console on flat ground may be standing on a future foot.
    static double rise(double feet,double top){
        double height=top-feet;
        return height>0&&height<=1.00001?height:0;
    }
    private record Clearance(BlockPos obstruction,double rise){}
    private static Clearance clearance(ServerLevel w,Node n,ServerPlayer p,long mask,int layer){
        double up=0;
        var plan=n.plan();
        // The crown occupies Y5. On prism stations the four Y3 arms are paid cells.
        int ceiling=Math.min(4,layer);
        for(int y=1;y<=ceiling;y++){
            var centre=n.getBlockPos().above(y);
            if(!w.hasChunkAt(centre)||w.isOutsideBuildHeight(centre)||!w.getBlockState(centre).isAir())return new Clearance(centre,0);
        }
        for(int i=0;i<plan.size();i++)if((mask&(1L<<i))!=0){
            var pos=at(n,plan.get(i));
            if(!WarpSurvival.clear(w,pos,p,n.getBlockPos())||!WarpMachines.available(w,pos,n.getBlockPos()))
                return new Clearance(pos,0);
            for(var local:plan.get(i).state().getCollisionShape(w,pos).toAabbs()){
                var box=local.move(pos);
                if(!w.getEntities(p,box,e->!e.isSpectator()&&e.blocksBuilding).isEmpty())
                    return new Clearance(pos,0);
                if(!box.intersects(p.getBoundingBox()))continue;
                double step=rise(p.getY(),box.maxY);
                if(layer!=1||step==0||p.isPassenger()||p.isVehicle()||p.isSleeping())
                    return new Clearance(pos,0);
                up=Math.max(up,step);
            }
        }
        if(up>0&&!w.noCollision(p,p.getBoundingBox().expandTowards(0,up,0)))
            return new Clearance(p.blockPosition().above(),0);
        return new Clearance(null,up);
    }
    static boolean start(Node n,ServerPlayer p,int layer){
        var w=p.serverLevel();
        if(n.busy()||n.stage==Stage.AIM||layer<1||layer>5)return false;
        var plan=n.plan();long filled=filled(w,n,p);
        if(layer!=Math.min(n.rank,complete(plan,filled))+1)return false;
        long mask=layerMask(plan,layer)&~filled;
        var need=parts(plan,mask);
        if(!p.isCreative()){
            var missing=new StringJoiner("、");
            for(int i=0;i<need.length;i++)if(need[i]>0){
                int gap=need[i]-count(p,i);
                if(gap>0)missing.add(WarpUpgrade.NAMES[i]+" ×"+gap);
            }
            if(missing.length()>0){say(p,"材料不足，还缺 "+missing+"。未扣除材料。");return false;}
        }
        var obstruction=clearance(w,n,p,mask,layer).obstruction();
        if(obstruction!=null){p.closeContainer();say(p,"无法展开，请检查空间、实体和保护区域 "+obstruction.toShortString());return false;}
        if(!p.isCreative()){
            for(int i=0;i<need.length;i++)for(var stack:p.getInventory().items){
                if(need[i]==0)break;
                if(matches(stack,i)){int take=Math.min(stack.getCount(),need[i]);stack.shrink(take);need[i]-=take;}
            }
            p.getInventory().setChanged();
        }
        n.lift=new Job(layer,mask,w.getGameTime(),p.getUUID(),!p.isCreative());
        n.sync();p.closeContainer();p.inventoryMenu.broadcastChanges();
        w.playSound(null,n.getBlockPos(),SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,.48f,1.25f);
        return true;
    }
    static void removed(Node n){
        var job=n.lift;
        if(job!=null&&n.getLevel() instanceof ServerLevel w){
            n.lift=null;
            refund(w,n,job,job.mask);
        }
    }
    private static void refund(ServerLevel w,Node n,Job job,long mask){
        if(!job.paid)return;
        var buyer=job.buyer==null?null:w.getServer().getPlayerList().getPlayer(job.buyer);
        var counts=parts(n.plan(),mask);
        for(int i=0;i<counts.length;i++)if(counts[i]>0){
            var stack=new ItemStack(WarpPart.BLOCKS[i],counts[i]);
            if(buyer!=null&&buyer.isAlive())buyer.getInventory().placeItemBackInInventory(stack);
            else Block.popResource(w,n.getBlockPos().above(),stack);
        }
    }
    static void tick(Node n){
        var w=(ServerLevel)n.getLevel();var job=n.lift;long age=w.getGameTime()-job.start;
        if(age>=0&&age<DURATION)return;
        var p=job.buyer==null?null:w.getServer().getPlayerList().getPlayer(job.buyer);
        if(p==null||p.serverLevel()!=w||!n.allowed(p)||!job.paid&&!p.isCreative()){
            p=w.players().stream().filter(q->n.allowed(q)&&(job.paid?WarpSurvival.survival(q):q.isCreative())
                &&n.getBlockPos().distToCenterSqr(q.position())<=64
                &&clearance(w,n,q,job.mask,job.layer).obstruction()==null)
                .min(java.util.Comparator.comparingDouble(q->n.getBlockPos().distToCenterSqr(q.position()))).orElse(null);
            if(p!=null)say(p,"已接管升阶施工，使用已提交的构件。");
        }
        // Claim the payment before Forge callbacks can remove the controller.
        n.lift=null;n.setChanged();
        var before=new ArrayList<BlockSnapshot>();
        var indices=new ArrayList<Integer>();
        boolean success=false;
        try{
            if(p==null||age<0||p.serverLevel()!=w||!n.allowed(p)||(!job.paid&&!p.isCreative()))return;
            var space=clearance(w,n,p,job.mask,job.layer);
            if(space.obstruction()!=null){say(p,"施工位置被占用："+space.obstruction().toShortString());return;}
            var plan=n.plan();long existing=filled(w,n,p);
            if(complete(plan,existing)<job.layer-1||(layerMask(plan,job.layer)&~existing)!=job.mask)return;
            for(int i=0;i<plan.size();i++)if((job.mask&(1L<<i))!=0){
                var c=plan.get(i);var pos=at(n,c);
                var snap=BlockSnapshot.create(w.dimension(),w,pos);
                if(!WarpSurvival.clear(w,pos,p,n.getBlockPos())||!w.setBlock(pos,c.state(),WarpSurvival.FLAGS))return;
                before.add(snap);indices.add(i);
            }
            if(!before.isEmpty()&&ForgeEventFactory.onMultiBlockPlace(p,before,Direction.UP))return;
            if(n.isRemoved()||w.getBlockEntity(n.getBlockPos())!=n||!n.allowed(p)||complete(plan,filled(w,n,p))<job.layer)return;
            if(space.rise()>0){
                // Only after the placement event accepts the transaction. Never move bystanders.
                if(!w.noCollision(p,p.getBoundingBox().move(0,space.rise(),0)))return;
                p.teleportTo(p.getX(),p.getY()+space.rise(),p.getZ());
            }
            boolean repair=job.layer<=n.rank;
            n.rank=Math.max(n.rank,job.layer);success=true;
            if(repair)say(p,"第 "+job.layer+" 层已修复。");
            else if(w.dimension()==dev.voidaperture.hollow.HollowGate.KEY)
                say(p,"折跃站已展开至 "+n.rank+" 阶。空腔内可使用背包材料和临时信标就地施工。");
            else say(p,"已升至 "+n.rank+" 级，解锁"+WarpKind.fromIndex(n.rank-1).title+"。");
            w.playSound(null,n.getBlockPos(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,.85f,1.15f);
            for(var c:plan)if(c.tier()==job.layer)FormationFx.flash(w,at(n,c),0x65f6ff);
        }finally{
            if(!success){
                long returned=job.mask;
                for(int j=before.size()-1;j>=0;j--){
                    var snap=before.get(j);var pos=snap.getPos();int i=indices.get(j);
                    if(!w.hasChunkAt(pos)||!w.getBlockState(pos).is(n.plan().get(i).block())||!snap.restore(true,false))returned&=~(1L<<i);
                }
                refund(w,n,job,returned);
                if(p!=null)say(p,"展开中断，未安装的构件已退回。");
            }
            if(!n.isRemoved())n.sync();
        }
    }
}

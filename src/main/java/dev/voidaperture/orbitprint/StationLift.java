package dev.voidaperture.orbitprint;

import dev.voidaperture.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import static dev.voidaperture.orbitprint.WarpPreview.*;
import static dev.voidaperture.orbitprint.WarpUpgrade.*;

/** One paid layer at a time. Only the server holds the payment record. */
final class StationLift {
    static final int DURATION=58;
    record Job(int layer,int mask,long start,UUID buyer,boolean paid){
        void write(CompoundTag t,boolean save){
            t.putInt("LiftTier",layer);t.putInt("LiftCells",mask);t.putLong("LiftStart",start);
            if(save&&buyer!=null){t.putUUID("LiftBuyer",buyer);t.putBoolean("LiftPaid",paid);}
        }
    }
    static Job read(CompoundTag t){
        int tier=t.getInt("LiftTier"),mask=t.getInt("LiftCells");
        if(tier<1||tier>5||(mask&~layerMask(tier))!=0)return null;
        return new Job(tier,mask,t.getLong("LiftStart"),t.hasUUID("LiftBuyer")?t.getUUID("LiftBuyer"):null,t.getBoolean("LiftPaid"));
    }
    static int layerMask(int tier){
        int mask=0;
        for(int i=0;i<PLAN.size();i++)if(PLAN.get(i).tier()==tier)mask|=1<<i;
        return mask;
    }
    private static int[] parts(int mask){
        var counts=new int[PARTS.length];
        for(int i=0;i<PLAN.size();i++)if((mask&(1<<i))!=0)counts[PLAN.get(i).part()]++;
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
    private static BlockPos blocked(ServerLevel w,Node n,ServerPlayer p,int mask,int layer){
        // Leave the centre clear for the emitter and the upper arches.
        for(int y=1;y<=layer;y++){
            var centre=n.getBlockPos().above(y);
            if(!w.hasChunkAt(centre)||w.isOutsideBuildHeight(centre)||!w.getBlockState(centre).isAir())return centre;
            if(y==3&&layer>=4)for(var side:Direction.Plane.HORIZONTAL){
                var rail=centre.relative(side);
                if(!w.hasChunkAt(rail)||!w.getBlockState(rail).isAir())return rail;
            }
        }
        for(int i=0;i<PLAN.size();i++)if((mask&(1<<i))!=0){
            var pos=at(n,PLAN.get(i));
            if(!MachineBoundary.permits(w,pos)||!WarpSurvival.clear(w,pos,p)||!WarpMachines.available(w,pos,n.getBlockPos())
                    ||!w.getEntities((net.minecraft.world.entity.Entity)null,new AABB(pos),e->!e.isSpectator()).isEmpty())return pos;
        }
        return null;
    }
    static boolean start(Node n,ServerPlayer p,int layer){
        var w=p.serverLevel();
        if(n.busy()||n.stage==Stage.AIM||layer<1||layer>5)return false;
        int filled=filled(w,n,p);
        if(layer!=Math.min(n.rank,complete(filled))+1)return false;
        int mask=layerMask(layer)&~filled;
        var need=parts(mask);
        if(!p.isCreative()){
            var missing=new StringJoiner("、");
            for(int i=0;i<need.length;i++)if(need[i]>0){
                int gap=need[i]-count(p,i);
                if(gap>0)missing.add(WarpUpgrade.NAMES[i]+" ×"+gap);
            }
            if(missing.length()>0){say(p,"材料不足，还缺 "+missing+"。未扣除材料。");return false;}
        }
        var obstruction=blocked(w,n,p,mask,layer);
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
    private static void refund(ServerLevel w,Node n,Job job,int mask){
        if(!job.paid)return;
        var buyer=job.buyer==null?null:w.getServer().getPlayerList().getPlayer(job.buyer);
        var counts=parts(mask);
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
        // Claim the payment before Forge callbacks can remove the controller.
        n.lift=null;n.setChanged();
        var before=new ArrayList<BlockSnapshot>();
        var indices=new ArrayList<Integer>();
        boolean success=false;
        try{
            if(p==null||age<0||p.serverLevel()!=w||!n.allowed(p)||(!job.paid&&!p.isCreative())
                ||blocked(w,n,p,job.mask,job.layer)!=null)return;
            int existing=filled(w,n,p);
            if(complete(existing)<job.layer-1||(layerMask(job.layer)&~existing)!=job.mask)return;
            for(int i=0;i<PLAN.size();i++)if((job.mask&(1<<i))!=0){
                var c=PLAN.get(i);var pos=at(n,c);
                var snap=BlockSnapshot.create(w.dimension(),w,pos);
                if(!WarpSurvival.clear(w,pos,p)||!w.setBlock(pos,c.block().defaultBlockState().setValue(WarpPart.TURN,c.turn()),WarpSurvival.FLAGS))return;
                before.add(snap);indices.add(i);
            }
            if(!before.isEmpty()&&ForgeEventFactory.onMultiBlockPlace(p,before,Direction.UP))return;
            if(n.isRemoved()||w.getBlockEntity(n.getBlockPos())!=n||!n.allowed(p)||complete(filled(w,n,p))<job.layer)return;
            boolean repair=job.layer<=n.rank;
            n.rank=Math.max(n.rank,job.layer);success=true;
            say(p,repair?"第 "+job.layer+" 层已修复。":"已升至 "+n.rank+" 级，解锁"+WarpKind.fromIndex(n.rank-1).title+"。");
            w.playSound(null,n.getBlockPos(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,.85f,1.15f);
            for(var c:PLAN)if(c.tier()==job.layer)FormationFx.flash(w,at(n,c),0x65f6ff);
        }finally{
            if(!success){
                int returned=job.mask;
                for(int j=before.size()-1;j>=0;j--){
                    var snap=before.get(j);var pos=snap.getPos();int i=indices.get(j);
                    if(!w.hasChunkAt(pos)||!w.getBlockState(pos).is(PLAN.get(i).block())||!snap.restore(true,false))returned&=~(1<<i);
                }
                refund(w,n,job,returned);
                if(p!=null)say(p,"展开中断，未安装的构件已退回。");
            }
            if(!n.isRemoved())n.sync();
        }
    }
}

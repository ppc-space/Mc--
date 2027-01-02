package dev.voidaperture.orbitprint;

import dev.voidaperture.*;
import dev.voidaperture.hollow.HollowGate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import static dev.voidaperture.orbitprint.WarpPreview.*;

/** Local assembly uses the factory beacon's inputs, without remote links or energy in the Hollow. */
final class HollowAssembly {
    static boolean local(Level level,WarpKind kind){
        return kind.device!=null&&level.dimension()==HollowGate.KEY;
    }
    static boolean allowed(ServerLevel w,Node n,ServerPlayer p){
        return local(w,n.kind)&&WarpSurvival.validPlayer(w,p,n.getBlockPos())&&n.station()&&n.allowed(p)
            &&!n.isRemoved()&&n.pending==null&&n.target!=null&&w.hasChunkAt(n.getBlockPos())
            &&w.getBlockEntity(n.getBlockPos())==n;
    }
    static boolean space(ServerLevel w,BlockPos at,ServerPlayer p){
        return w.hasChunkAt(at)&&w.isInWorldBounds(at)&&w.getWorldBorder().isWithinBounds(at)
            &&w.mayInteract(p,at)&&!OrbitMachine.claimed(w,at)&&!CriticalRing.claimed(w,at)
            &&!Singularity.claimed(w,at)&&WarpBook.get(w).member(at)==null;
    }
    static boolean pay(ServerPlayer p,WarpKind kind,boolean commit){
        if(!local(p.serverLevel(),kind))return false;
        var items=p.getInventory().items;
        var need=new java.util.IdentityHashMap<net.minecraft.world.item.Item,Integer>();
        for(int i=0;i<WarpOrder.BILL.size();i++)if(kind.required(i)>0)need.put(WarpMenu.item(kind,i),kind.required(i));
        need.put(R2.item("signal"),1);
        var take=new int[items.size()];
        for(int i=0;i<items.size();i++){
            ItemStack stack=items.get(i);
            if(!WarpMenu.plain(stack))continue;
            var key=stack.getItem();
            int left=need.getOrDefault(key,0);
            take[i]=Math.min(left,stack.getCount());
            if(take[i]==left)need.remove(key);else need.put(key,left-take[i]);
        }
        if(!need.isEmpty())return false;
        if(commit){
            for(int i=0;i<take.length;i++)if(take[i]!=0)items.get(i).shrink(take[i]);
            p.getInventory().setChanged();
        }
        return true;
    }
}

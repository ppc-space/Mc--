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
        var need=new int[]{kind.required(0),kind.required(1),1};
        var take=new int[items.size()];
        var types=new net.minecraft.world.item.Item[]{R2.item(kind.device),R2.item("rift_iron_block"),R2.item("signal")};
        for(int i=0;i<items.size();i++){
            ItemStack stack=items.get(i);
            if(!WarpMenu.plain(stack))continue;
            for(int k=0;k<3;k++)if(need[k]>0&&stack.is(types[k])){
                take[i]=Math.min(need[k],stack.getCount());
                need[k]-=take[i];break;
            }
        }
        if(need[0]+need[1]+need[2]!=0)return false;
        if(commit){
            for(int i=0;i<take.length;i++)if(take[i]!=0)items.get(i).shrink(take[i]);
            p.getInventory().setChanged();
        }
        return true;
    }
}

package dev.voidaperture;

import dev.voidaperture.orbitprint.WarpKind;
import dev.voidaperture.projection.RingAccess;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Use the original controllers and their live ledgers; no duplicate machine tickers or inventories. */
public final class WarpMachines {
    private WarpMachines(){}
    public static boolean vacant(ServerLevel w,BlockPos core){
        var d=ApertureManager.get(w);var s=Singularity.get(w);
        return d.warehouse.warpVacant(core)&&d.relay.warpVacant(core)&&CriticalRing.get(w).warpVacant(core)
            &&!s.locked&&!s.cores.containsKey(core)&&!BuildPrinter.activeAt(w,core);
    }
    public static boolean available(ServerLevel w,BlockPos at,BlockPos core){
        return !BuildPrinter.reservedByOther(w,at,core)&&RingAccess.vacant(w,at);
    }
    public static boolean form(ServerLevel w,BlockPos core,ServerPlayer p,WarpKind kind){
        var state=w.getBlockState(core);
        if(kind.device!=null){
            if(!(w.getBlockEntity(core) instanceof R2Device d)||!kind.device.equals(d.id())||!d.structure(w))return false;
            d.line.owner=p.getUUID();
            d.line.front=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            d.setChanged();
            return true;
        }
        if(kind==WarpKind.RING){
            var pos=core.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite(),2);
            var projector=w.getBlockState(pos);
            projector.getBlock().setPlacedBy(w,pos,projector,p,ItemStack.EMPTY);
        }
        state.getBlock().setPlacedBy(w,core,state,p,ItemStack.EMPTY);
        var data=ApertureManager.get(w);
        return switch(kind){
            case WAREHOUSE->data.warehouse.warpForm(w,core,p.getUUID());
            case RELAY->data.relay.warpForm(w,core,p.getUUID());
            case RING->CriticalRing.get(w).warpForm(w,core,p);
            case SINGULARITY->Singularity.get(w).warpForm(w,core,p);
            default->false;
        };
    }
    public static boolean idle(ServerLevel w,BlockPos core,UUID owner,WarpKind kind){
        if(kind.device!=null){
            return w.getBlockEntity(core) instanceof R2Device d&&kind.device.equals(d.id())
                &&owner.equals(d.line.owner)&&d.isEmpty()&&d.progress==0&&d.job.isEmpty()
                &&d.line.batch==0&&java.util.Arrays.stream(d.line.locks).allMatch(ItemStack::isEmpty);
        }
        var data=ApertureManager.get(w);
        return switch(kind){
            case WAREHOUSE->data.warehouse.warpIdle(core,owner);
            case RELAY->data.relay.warpIdle(core,owner);
            case RING->CriticalRing.get(w).warpIdle(w,core,owner);
            case SINGULARITY->Singularity.get(w).warpIdle(core,owner);
            default->false;
        };
    }
}

package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.items.IItemHandler;

/** Only ever offer finished goods, through the receiving face. No chunk tickets or world drops. */
public final class AutoOutput {
    private AutoOutput(){}
    private static final ThreadLocal<Boolean> BUSY=new ThreadLocal<>();
    static boolean busy(){return BUSY.get()!=null;}

    private static BlockEntity adjacent(ServerLevel world,BlockPos from,Direction side){
        BlockPos at=from.relative(side);
        if(busy()||!world.getServer().isSameThread()||!world.hasChunkAt(at)
            ||!world.getWorldBorder().isWithinBounds(at)||!MachineBoundary.permits(world,from)
            ||!MachineBoundary.permits(world,at))return null;
        var be=world.getBlockEntity(at);
        return be==null||be.isRemoved()?null:be;
    }

    public static int send(ServerLevel world,BlockPos from,Direction side,ItemStack stack){
        if(!MachineBoundary.mayHaul(stack))return 0;
        var target=adjacent(world,from,side);
        if(target==null)return 0;
        BUSY.set(true);
        try{
            var dst=target.getCapability(ForgeCapabilities.ITEM_HANDLER,side.getOpposite()).resolve().orElse(null);
            if(dst==null)return 0;
            // One accepting slot per call. Recheck its actual remainder, even after simulation.
            for(int i=0;i<dst.getSlots();i++){
                int slot=i;
                int sent=OutputSettings.transfer(stack.getCount(),
                    n->n-dst.insertItem(slot,stack.copyWithCount(n),true).getCount(),
                    n->n-dst.insertItem(slot,stack.copyWithCount(n),false).getCount());
                if(sent>0)return sent;
            }
            return 0;
        }finally{BUSY.remove();}
    }

    /** Use the same revocable output views as passive pipes, including order and filter limits. */
    static void pushPort(ServerLevel world,BlockEntity port,Direction side){
        var pos=port.getBlockPos();
        var target=adjacent(world,pos,side);
        if(target==null)return;
        IItemHandler items=port.getCapability(ForgeCapabilities.ITEM_HANDLER,side).resolve().orElse(null);
        if(items!=null){
            for(int i=0;i<items.getSlots();i++){
                var offer=items.extractItem(i,64,true);
                if(offer.isEmpty())continue;
                int n=send(world,pos,side,offer);
                if(n>0){items.extractItem(i,n,false);return;}
            }
        }
        var src=port.getCapability(ForgeCapabilities.FLUID_HANDLER,side).resolve().orElse(null);
        if(src==null)return;
        var offer=src.drain(1000,FluidAction.SIMULATE);
        if(offer.isEmpty())return;
        int sent;
        BUSY.set(true);
        try{
            var dst=target.getCapability(ForgeCapabilities.FLUID_HANDLER,side.getOpposite()).resolve().orElse(null);
            if(dst==null)return;
            sent=OutputSettings.transfer(offer.getAmount(),n->dst.fill(offer.copy(),FluidAction.SIMULATE),n->{
                var proposed=offer.copy();proposed.setAmount(n);
                return dst.fill(proposed,FluidAction.EXECUTE);
            });
            if(sent==0)return;
        }finally{BUSY.remove();}
        src.drain(sent,FluidAction.EXECUTE);
    }
}

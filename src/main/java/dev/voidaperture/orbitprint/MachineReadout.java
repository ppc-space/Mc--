package dev.voidaperture.orbitprint;

import dev.voidaperture.FoldEnergy;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Read only loaded machines. No order creation, chunk loading or inventory serialization. */
public final class MachineReadout {
    private MachineReadout(){}
    public static Class<? extends BlockEntity> stationType(){return WarpPreview.Node.class;}
    public static BlockPos read(ServerLevel w,BlockEntity be,CompoundTag out){
        if(be instanceof WarpPreview.Node n){
            boolean link=n.getBlockState().is(WarpPreview.DEVICES[1]);
            if(!link&&!n.getBlockState().is(WarpPreview.DEVICES[0]))return null;
            var at=link?n.getBlockPos():n.link;
            if(at!=null&&n.valid(at,1))out.putInt("Supply",FoldEnergy.availableAt(w,at,n.owner));
            if(n.busy()){
                out.putInt("Done",(int)Math.max(0,Math.min(44,w.getGameTime()-n.started)));
                out.putInt("Total",44);
            }
            return null;
        }
        var p=be instanceof Printer core?core:be instanceof Member m?m.controller():null;
        if(p==null)return null;
        if(p.phase==Printer.Phase.FORMED)return p.target(Blueprint.CONSOLE);
        if(p.phase==Printer.Phase.PRINTING||p.phase==Printer.Phase.PAUSED){
            out.putInt("Done",p.built.cardinality());
            out.putInt("Total",Blueprint.SIZE);
            out.putInt("Rate",Blueprint.BATCH);
            if(p.phase==Printer.Phase.PAUSED)out.putInt("Status",5);
        }
        return null;
    }
}

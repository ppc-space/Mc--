package dev.voidaperture.orbitprint;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Inert occupancy marker. No per-member ticker or renderer. */
final class Member extends BlockEntity {
    private BlockPos origin;
    private UUID station;
    private int index=-1;
    private boolean paid;

    Member(BlockPos pos,BlockState state){super(OrbitPrint.memberType,pos,state);}
    void bind(Printer core,int slot){
        origin=core.getBlockPos();station=core.station;index=slot;paid=true;setChanged();
    }
    @Override public boolean onlyOpCanSetNbt(){return true;}
    @Override protected void saveAdditional(CompoundTag t){
        super.saveAdditional(t);
        if(station!=null){t.putUUID("Station",station);t.putLong("Origin",origin.asLong());t.putInt("Slot",index);t.putBoolean("Paid",paid);}
    }
    @Override public void load(CompoundTag t){
        super.load(t);
        if(t.hasUUID("Station")){
            station=t.getUUID("Station");origin=BlockPos.of(t.getLong("Origin"));index=t.getInt("Slot");paid=t.getBoolean("Paid");
        }
    }
    boolean belongs(Printer p,int slot){
        return p.station.equals(station)&&p.getBlockPos().equals(origin)&&slot==index&&worldPosition.equals(p.target(slot));
    }
    private boolean valid(){return station!=null&&index>=0&&index<Blueprint.SIZE&&worldPosition.equals(Printer.target(origin,index));}
    @Override public void onLoad(){
        super.onLoad();
        if(level!=null&&!level.isClientSide)level.scheduleTick(worldPosition,OrbitPrint.part,60+Math.floorMod(index,120));
    }
    // 核心区块卸载时延迟检查，避免把仍在使用的构件当作孤立方块拆掉。
    void checkParent(){
        if(!valid()){level.removeBlock(worldPosition,false);return;}
        if(!level.hasChunkAt(origin)){level.scheduleTick(worldPosition,OrbitPrint.part,400);return;}
        if(!(level.getBlockEntity(origin) instanceof Printer pr&&belongs(pr,index)))level.removeBlock(worldPosition,false);
    }
    void removed(){
        if(!valid()||!paid)return;
        paid=false;
        var item=Printer.item(Blueprint.PLAN.get(index).material());
        if(item!=null)Block.popResource(level,worldPosition,new ItemStack(item));
        if(level.hasChunkAt(origin)&&level.getBlockEntity(origin) instanceof Printer p&&belongs(p,index))p.damaged(index);
    }
    boolean reclaim(){boolean value=paid;paid=false;return value;}
}

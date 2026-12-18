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
    private int index=-1,turns;
    private boolean paid;

    Member(BlockPos pos,BlockState state){super(OrbitPrint.memberType,pos,state);}
    void bind(Printer core,int slot){
        origin=core.getBlockPos();station=core.station;index=slot;turns=core.turns;paid=slot<Blueprint.SIZE;setChanged();
        if(paid)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    @Override public boolean onlyOpCanSetNbt(){return true;}
    @Override protected void saveAdditional(CompoundTag t){
        super.saveAdditional(t);
        if(station!=null){t.putInt("Turns",turns);t.putUUID("Station",station);t.putLong("Origin",origin.asLong());t.putInt("Slot",index);t.putBoolean("Paid",paid);}
    }
    @Override public void load(CompoundTag t){
        super.load(t);
        if(t.contains("Pick")){handleUpdateTag(t);return;}
        if(t.hasUUID("Station")){
            turns=t.getInt("Turns")&3;station=t.getUUID("Station");origin=BlockPos.of(t.getLong("Origin"));index=t.getInt("Slot");paid=t.getBoolean("Paid");
        }
    }
    boolean belongs(Printer p,int slot){
        return p.station.equals(station)&&p.getBlockPos().equals(origin)&&slot==index&&worldPosition.equals(p.target(slot));
    }
    private boolean valid(){return station!=null&&index>=0&&index<Blueprint.TOTAL&&worldPosition.equals(Printer.target(origin,index,turns));}
    @Override public void onLoad(){
        super.onLoad();
        if(level!=null&&!level.isClientSide)level.scheduleTick(worldPosition,getBlockState().getBlock(),60+Math.floorMod(index,120));
    }
    // 核心区块卸载时延迟检查，避免把仍在使用的构件当作孤立方块拆掉。
    void checkParent(){
        if(!valid()){level.removeBlock(worldPosition,false);return;}
        if(!level.hasChunkAt(origin)){level.scheduleTick(worldPosition,getBlockState().getBlock(),400);return;}
        if(!(level.getBlockEntity(origin) instanceof Printer pr&&belongs(pr,index))){release();return;}
        boolean formed=pr.phase==Printer.Phase.FORMED;
        if(index>=Blueprint.SIZE&&!formed){release();return;}
        if(index==Blueprint.CONSOLE&&getBlockState().is(OrbitPrint.part)){
            upgradeFrame(pr,formed);return;
        }
        var expected=OrbitPrint.surface(index,turns,formed);
        if(getBlockState()!=expected)level.setBlock(worldPosition,expected,Block.UPDATE_CLIENTS);
    }
    // Keep the original paid frame. A normal removal would refund it and pause the printer.
    void upgradeFrame(Printer pr,boolean formed){
        if(!paid||!belongs(pr,Blueprint.CONSOLE)||!getBlockState().is(OrbitPrint.part))return;
        paid=false;
        if(level.setBlock(worldPosition,OrbitPrint.surface(index,turns,formed),Block.UPDATE_CLIENTS)
            &&level.getBlockEntity(worldPosition) instanceof Member replacement)replacement.bind(pr,index);
        else paid=true;
    }
    void removed(){
        if(valid()&&index>=Blueprint.SIZE){
            if(level.hasChunkAt(origin)&&level.getBlockEntity(origin) instanceof Printer p&&belongs(p,index))p.volumeBroken();
            return;
        }
        if(!valid()||!paid)return;
        paid=false;
        var item=Printer.item(Blueprint.PLAN.get(index).material());
        if(item!=null)Block.popResource(level,worldPosition,new ItemStack(item));
        if(level.hasChunkAt(origin)&&level.getBlockEntity(origin) instanceof Printer p&&belongs(p,index))p.damaged(index);
    }
    @Override public CompoundTag getUpdateTag(){
        CompoundTag t=new CompoundTag();t.putInt("Pick",index+1);return t;
    }
    @Override public void handleUpdateTag(CompoundTag t){index=t.getInt("Pick")-1;}
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
    Printer controller(){
        if(index!=Blueprint.CONSOLE||!valid()||!level.hasChunkAt(origin))return null;
        return level.getBlockEntity(origin) instanceof Printer p&&belongs(p,index)?p:null;
    }
    void open(net.minecraft.world.entity.player.Player p){
        if(valid()&&level.hasChunkAt(origin)&&level.getBlockEntity(origin) instanceof Printer pr&&belongs(pr,index))
            PrintMenu.open(p,pr);
    }
    ItemStack pick(){
        if(index<0||index>=Blueprint.SIZE)return ItemStack.EMPTY;
        var item=Printer.item(Blueprint.PLAN.get(index).material());
        return item==null?ItemStack.EMPTY:new ItemStack(item);
    }
    // Return each paid cell in place. Never also issue a drop for that cell.
    void release(){
        if(valid()&&index>=Blueprint.SIZE){
            station=null;
            level.removeBlock(worldPosition,false);return;
        }
        if(!valid()||!paid)return;
        var state=Printer.materialState(index,turns);
        if(state!=null){
            paid=false;
            if(level.setBlock(worldPosition,state,Block.UPDATE_ALL))return;
            paid=true;
        }
        level.scheduleTick(worldPosition,getBlockState().getBlock(),80);
    }
}

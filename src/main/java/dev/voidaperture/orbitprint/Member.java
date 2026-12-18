package dev.voidaperture.orbitprint;

import java.util.UUID;
import dev.voidaperture.OrbitMachine;
import dev.voidaperture.orbit.OrbitShape.Arm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import java.util.function.BooleanSupplier;

/** Occupancy marker with server-side extraction on the four ground-level output faces. */
final class Member extends BlockEntity {
    private BlockPos origin;
    private UUID station;
    private int index=-1,turns;
    private boolean paid;
    private long outputGeneration;
    private LazyOptional<IItemHandler> itemOutput;
    private LazyOptional<IFluidHandler> fluidOutput;

    Member(BlockPos pos,BlockState state){super(OrbitPrint.memberType,pos,state);}
    void bind(Printer core,int slot){
        boolean changed=!core.station.equals(station)||!core.getBlockPos().equals(origin)||index!=slot||turns!=core.turns;
        origin=core.getBlockPos();station=core.station;index=slot;turns=core.turns;paid=slot<Blueprint.SIZE;setChanged();
        if(changed)retireOutputs();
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
            int newTurns=t.getInt("Turns")&3,newIndex=t.getInt("Slot");
            UUID newStation=t.getUUID("Station");
            BlockPos newOrigin=BlockPos.of(t.getLong("Origin"));
            boolean changed=newTurns!=turns||newIndex!=index||!newStation.equals(station)||!newOrigin.equals(origin);
            turns=newTurns;station=newStation;origin=newOrigin;index=newIndex;paid=t.getBoolean("Paid");
            if(changed)retireOutputs();
        }
    }
    boolean belongs(Printer p,int slot){
        return p.station.equals(station)&&p.getBlockPos().equals(origin)&&slot==index&&worldPosition.equals(p.target(slot));
    }
    private boolean valid(){return station!=null&&index>=0&&index<Blueprint.TOTAL&&worldPosition.equals(Printer.target(origin,index,turns));}
    private Direction outputFace(){
        if(index<0||index>=Blueprint.SIZE)return null;
        var cell=Blueprint.PLAN.get(index);
        if(cell.y()!=2||cell.material()!=Blueprint.Material.FRAME)return null;
        Direction side=null;
        if(cell.z()==0){
            if(cell.x()==14)side=Direction.EAST;
            if(cell.x()==-14)side=Direction.WEST;
        }else if(cell.x()==0){
            if(cell.z()==-14)side=Direction.NORTH;
            if(cell.z()==14)side=Direction.SOUTH;
        }
        if(side!=null)for(int i=0;i<turns;i++)side=side.getClockWise();
        return side;
    }
    private boolean liveOutput(ServerLevel world,Direction side,Printer printer,UUID identity){
        return level==world&&world.getServer().isSameThread()&&!isRemoved()
            &&side==outputFace()&&paid&&valid()&&identity.equals(station)
            &&world.hasChunkAt(worldPosition)&&world.getBlockEntity(worldPosition)==this
            &&world.hasChunkAt(origin)&&world.getBlockEntity(origin)==printer
            &&printer.phase==Printer.Phase.FORMED&&printer.built.get(index)&&belongs(printer,index)
            &&getBlockState()==OrbitPrint.surface(index,turns,true);
    }
    private record Output(ServerLevel world,BlockPos console,Arm arm,UUID owner,BooleanSupplier live){
        IItemHandler items(){return OrbitMachine.memberOutputItems(world,console,arm,owner,live);}
        IFluidHandler fluids(){return OrbitMachine.memberOutputFluids(world,console,arm,owner,live);}
    }
    private boolean ownerCanUse(ServerLevel world,UUID owner){
        var player=world.getServer().getPlayerList().getPlayer(owner);
        // Machine-wide claim and world-border checks remain in the production gate, even offline.
        return player==null||world.mayInteract(player,worldPosition);
    }
    private Output output(ServerLevel world,Direction side,UUID identity,long generation){
        if(!world.getServer().isSameThread()||outputGeneration!=generation||level!=world
            ||!identity.equals(station)||!valid()||!world.hasChunkAt(origin)
            ||!(world.getBlockEntity(origin) instanceof Printer printer)
            ||!liveOutput(world,side,printer,identity))return null;
        UUID owner=printer.productionOwner();
        if(owner==null||!ownerCanUse(world,owner))return null;
        Arm arm=switch(side){
            case EAST->Arm.E;case NORTH->Arm.N;case WEST->Arm.W;case SOUTH->Arm.S;
            default->throw new IllegalStateException("Orbit output must face horizontally");
        };
        return new Output(world,printer.target(Blueprint.CONSOLE).immutable(),arm,owner,
            ()->outputGeneration==generation&&liveOutput(world,side,printer,identity)
                &&owner.equals(printer.productionOwner())&&ownerCanUse(world,owner));
    }
    @Override public <T> LazyOptional<T> getCapability(Capability<T> cap,Direction side){
        if(cap!=ForgeCapabilities.ITEM_HANDLER&&cap!=ForgeCapabilities.FLUID_HANDLER)
            return super.getCapability(cap,side);
        if(side==null||side!=outputFace()||!(level instanceof ServerLevel world)
            ||!world.getServer().isSameThread()||isRemoved()||!paid||!valid()
            ||!world.hasChunkAt(worldPosition)||world.getBlockEntity(worldPosition)!=this)
            return super.getCapability(cap,side);
        UUID identity=station;
        long generation=outputGeneration;
        // Pipes may cache this view before authorization or across changes in sample/version.
        if(cap==ForgeCapabilities.ITEM_HANDLER){
            if(itemOutput==null)itemOutput=LazyOptional.of(()->new IItemHandler(){
                private IItemHandler current(){var at=output(world,side,identity,generation);return at==null?null:at.items();}
                public int getSlots(){return 9;}
                public ItemStack getStackInSlot(int slot){var h=current();return h==null?ItemStack.EMPTY:h.getStackInSlot(slot);}
                public int getSlotLimit(int slot){return slot>=0&&slot<9?64:0;}
                public boolean isItemValid(int slot,ItemStack stack){return false;}
                public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){return stack;}
                public ItemStack extractItem(int slot,int amount,boolean simulate){var h=current();return h==null?ItemStack.EMPTY:h.extractItem(slot,amount,simulate);}
            });
            return itemOutput.cast();
        }
        if(fluidOutput==null)fluidOutput=LazyOptional.of(()->new IFluidHandler(){
            private IFluidHandler current(){var at=output(world,side,identity,generation);return at==null?null:at.fluids();}
            public int getTanks(){return 1;}
            public FluidStack getFluidInTank(int tank){var h=current();return h==null?FluidStack.EMPTY:h.getFluidInTank(tank);}
            public int getTankCapacity(int tank){return tank==0?4000:0;}
            public boolean isFluidValid(int tank,FluidStack stack){return false;}
            public int fill(FluidStack stack,FluidAction action){return 0;}
            public FluidStack drain(FluidStack stack,FluidAction action){var h=current();return h==null?FluidStack.EMPTY:h.drain(stack,action);}
            public FluidStack drain(int amount,FluidAction action){var h=current();return h==null?FluidStack.EMPTY:h.drain(amount,action);}
        });
        return fluidOutput.cast();
    }
    @Override public void invalidateCaps(){
        super.invalidateCaps();
        retireOutputs();
    }
    private void retireOutputs(){
        outputGeneration++;
        var items=itemOutput;var fluids=fluidOutput;
        itemOutput=null;fluidOutput=null;
        if(items!=null)items.invalidate();
        if(fluids!=null)fluids.invalidate();
    }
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

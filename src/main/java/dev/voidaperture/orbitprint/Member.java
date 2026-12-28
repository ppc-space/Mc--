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
public final class Member extends BlockEntity {
    private BlockPos origin;
    private UUID station;
    private int index=-1,turns;
    static final java.util.Set<Member> visible=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    static final java.util.Set<net.minecraft.core.SectionPos> dirty=new java.util.HashSet<>();
    int tile(){return prism==PrismPlan.TRIO&&index>=0&&index<prism.count()?(index<<2)|turns:-1;}
    // A predicted block interaction can recreate the local BE after its initial packet.
    // Resolve only real client blocks at positions confirmed by the printer's built mask.
    static final java.util.Set<Member> pending=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    static void reconcile(){
        if(pending.isEmpty())return;
        var it=pending.iterator();
        while(it.hasNext()){
            var m=it.next();
            if(m.isRemoved()||m.tile()>=0){it.remove();continue;}
            for(var p:Printer.CLIENT_PRINTERS){
                if(p.isRemoved()||p.prism!=PrismPlan.TRIO||p.getLevel()!=m.level)continue;
                var rel=m.worldPosition.subtract(p.center());
                int reverse=(4-p.turns)&3;
                int slot=PrismPlan.TRIO.slot(Blueprint.rotatedX(reverse,rel.getX(),rel.getZ()),rel.getY(),
                    Blueprint.rotatedZ(reverse,rel.getX(),rel.getZ()));
                if(slot<0||!p.built.get(slot)||!p.target(slot).equals(m.worldPosition))continue;
                m.index=slot;m.turns=p.turns;m.prism=PrismPlan.TRIO;
                visible.add(m);dirty.add(net.minecraft.core.SectionPos.of(m.worldPosition));
                it.remove();break;
            }
        }
    }
    private void updateMesh(boolean present){
        if(level==null||!level.isClientSide)return;
        if(present&&tile()<0&&getBlockState().getValue(OrbitPrint.SKIN)>=33)pending.add(this);
        else pending.remove(this);
        if(present&&tile()>=0)visible.add(this);
        else if(!visible.remove(this))return;
        dirty.add(net.minecraft.core.SectionPos.of(worldPosition));
    }
    @Override public void setRemoved(){updateMesh(false);super.setRemoved();}
    @Override public void onChunkUnloaded(){updateMesh(false);super.onChunkUnloaded();}
    net.minecraft.world.phys.shapes.VoxelShape piece(){
        if(prism!=PrismPlan.TRIO||index<0||index>=prism.count())return net.minecraft.world.phys.shapes.Shapes.block();
        var b=TripodCells.at(index).bounds();
        double x=b[0],z=b[2],X=b[3],Z=b[5];
        for(int i=0;i<turns;i++){
            double a=x,A=X;x=1-Z;X=1-z;z=a;Z=A;
        }
        return net.minecraft.world.phys.shapes.Shapes.box(x,b[1],z,X,b[4],Z);
    }
    private PrismPlan prism;
    private boolean paid,suppressRemoval,warped;
    boolean warped(){return warped;}
    private long outputGeneration;
    private LazyOptional<IItemHandler> itemOutput;
    private LazyOptional<IFluidHandler> fluidOutput;

    Member(BlockPos pos,BlockState state){super(OrbitPrint.memberType,pos,state);}
    void bind(Printer core,int slot){bind(core,slot,slot<core.required());}
    void bind(Printer core,int slot,boolean refundable){
        boolean changed=!core.station.equals(station)||!core.getBlockPos().equals(origin)||index!=slot||turns!=core.turns;
        prism=core.prism;warped=core.isWarp();
        origin=core.getBlockPos();station=core.station;index=slot;turns=core.turns;paid=slot<core.required()&&refundable;suppressRemoval=false;setChanged();
        if(changed)retireOutputs();
        if(slot<core.required())level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    boolean wasPaid(){return paid;}
    void suppressRemoval(){suppressRemoval=true;retireOutputs();}
    void resumeRemoval(){suppressRemoval=false;}
    @Override public boolean onlyOpCanSetNbt(){return true;}
    @Override protected void saveAdditional(CompoundTag t){
        super.saveAdditional(t);
        t.putBoolean("PrismBlocks",prism!=null);t.putBoolean("PrismFX",prism==PrismPlan.R5);t.putBoolean("Tripod",prism==PrismPlan.TRIO);
        if(warped)t.putBoolean("WarpMember",true);
        if(station!=null){t.putInt("Turns",turns);t.putUUID("Station",station);t.putLong("Origin",origin.asLong());t.putInt("Slot",index);t.putBoolean("Paid",paid);}
    }
    @Override public void load(CompoundTag t){
        super.load(t);
        if(t.contains("Pick")){handleUpdateTag(t);return;}
        prism=t.getBoolean("Tripod")?PrismPlan.TRIO:PrismPlan.read(t.getBoolean("PrismBlocks"),t.getBoolean("PrismFX"));
        warped=t.getBoolean("WarpMember");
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
    private boolean valid(){return station!=null&&index>=0&&index<(prism!=null?prism.count():Blueprint.TOTAL)&&worldPosition.equals(Printer.target(origin,index,turns,prism));}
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
            &&side==outputFace()&&!suppressRemoval&&valid()&&identity.equals(station)
            &&world.hasChunkAt(worldPosition)&&world.getBlockEntity(worldPosition)==this
            &&world.hasChunkAt(origin)&&world.getBlockEntity(origin)==printer
            &&printer.phase==Printer.Phase.FORMED&&printer.built.get(index)&&belongs(printer,index)
            &&getBlockState()==OrbitPrint.surface(index,turns,prism,true);
    }
    private record Output(ServerLevel world,BlockPos console,Arm arm,UUID owner,BooleanSupplier live){
        IItemHandler items(){return OrbitMachine.memberOutputItems(world,console,arm,owner,live);}
        IFluidHandler fluids(){return OrbitMachine.memberOutputFluids(world,console,arm,owner,live);}
    }
    private Output output(ServerLevel world,Direction side,UUID identity,long generation){
        if(!world.getServer().isSameThread()||outputGeneration!=generation||level!=world
            ||!identity.equals(station)||!valid()||!world.hasChunkAt(origin)
            ||!(world.getBlockEntity(origin) instanceof Printer printer)
            ||!liveOutput(world,side,printer,identity))return null;
        UUID owner=printer.productionOwner();
        if(owner==null)return null;
        Arm arm=switch(side){
            case EAST->Arm.E;case NORTH->Arm.N;case WEST->Arm.W;case SOUTH->Arm.S;
            default->throw new IllegalStateException("Orbit output must face horizontally");
        };
        return new Output(world,printer.target(Blueprint.CONSOLE).immutable(),arm,owner,
            ()->outputGeneration==generation&&liveOutput(world,side,printer,identity)
                &&owner.equals(printer.productionOwner()));
    }
    @Override public <T> LazyOptional<T> getCapability(Capability<T> cap,Direction side){
        if(cap!=ForgeCapabilities.ITEM_HANDLER&&cap!=ForgeCapabilities.FLUID_HANDLER)
            return super.getCapability(cap,side);
        if(side==null||side!=outputFace()||!(level instanceof ServerLevel world)
            ||!world.getServer().isSameThread()||isRemoved()||suppressRemoval||!valid()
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
        super.onLoad();updateMesh(true);
        if(level!=null&&!level.isClientSide)level.scheduleTick(worldPosition,getBlockState().getBlock(),60+Math.floorMod(index,120));
    }
    // 核心区块卸载时延迟检查，避免把仍在使用的构件当作孤立方块拆掉。
    void checkParent(){
        if(!valid()){level.removeBlock(worldPosition,false);return;}
        if(!level.hasChunkAt(origin)){level.scheduleTick(worldPosition,getBlockState().getBlock(),400);return;}
        if(!(level.getBlockEntity(origin) instanceof Printer pr&&belongs(pr,index))){release();return;}
        if(warped)return;
        boolean formed=pr.phase==Printer.Phase.FORMED;
        if(prism==null&&index>=Blueprint.SIZE&&!formed){release();return;}
        if(index==Blueprint.CONSOLE&&getBlockState().is(OrbitPrint.part)){
            upgradeFrame(pr,formed);return;
        }
        var expected=OrbitPrint.surface(index,turns,prism,formed);
        if(getBlockState()!=expected)level.setBlock(worldPosition,expected,Block.UPDATE_CLIENTS);
    }
    // Preserve refund provenance across replacement, without a drop or a false damage event.
    void upgradeFrame(Printer pr,boolean formed){
        if(!belongs(pr,Blueprint.CONSOLE)||!getBlockState().is(OrbitPrint.part))return;
        boolean refundable=paid;
        suppressRemoval();
        if(level.setBlock(worldPosition,OrbitPrint.surface(index,turns,prism,formed),Block.UPDATE_CLIENTS)
            &&level.getBlockEntity(worldPosition) instanceof Member replacement)replacement.bind(pr,index,refundable);
        else resumeRemoval();
    }
    void removed(){
        if(suppressRemoval||!valid())return;
        if(prism==null&&index>=Blueprint.SIZE){
            if(level.hasChunkAt(origin)&&level.getBlockEntity(origin) instanceof Printer p&&belongs(p,index))p.volumeBroken();
            return;
        }
        if(paid){
            paid=false;
            var item=Printer.item(Printer.ingredient(index,prism));
            if(item!=null)Block.popResource(level,worldPosition,new ItemStack(item));
        }
        if(level.hasChunkAt(origin)&&level.getBlockEntity(origin) instanceof Printer p&&belongs(p,index))p.damaged(index);
    }
    @Override public CompoundTag getUpdateTag(){
        CompoundTag t=new CompoundTag();t.putInt("Pick",index+1);t.putInt("Turns",turns);t.putBoolean("PrismBlocks",prism!=null);t.putBoolean("PrismFX",prism==PrismPlan.R5);t.putBoolean("Tripod",prism==PrismPlan.TRIO);return t;
    }
    @Override public void handleUpdateTag(CompoundTag t){turns=t.getInt("Turns")&3;index=t.getInt("Pick")-1;prism=t.getBoolean("Tripod")?PrismPlan.TRIO:PrismPlan.read(t.getBoolean("PrismBlocks"),t.getBoolean("PrismFX"));updateMesh(true);}
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
    public void updatePrism(int mode){
        var printer=controller();
        if(printer!=null)printer.setVisualMode(mode);
    }
    Printer controller(){
        if(index!=Blueprint.CONSOLE||!valid()||!level.hasChunkAt(origin))return null;
        return level.getBlockEntity(origin) instanceof Printer p&&belongs(p,index)?p:null;
    }
    void open(net.minecraft.world.entity.player.Player p){
        if(warped){WarpPreview.say(p,"折跃整机 · 请在塔脚打印核心潜行空手右击两次回收。");return;}
        if(valid()&&level.hasChunkAt(origin)&&level.getBlockEntity(origin) instanceof Printer pr&&belongs(pr,index))
            PrintMenu.open(p,pr);
    }
    ItemStack pick(){
        if(index<0||index>=(prism!=null?prism.count():Blueprint.SIZE))return ItemStack.EMPTY;
        var item=Printer.item(Printer.ingredient(index,prism));
        return item==null?ItemStack.EMPTY:new ItemStack(item);
    }
    // Paid members become their original materials in place. Free members and visual volumes vanish.
    void release(){
        if(!valid())return;
        suppressRemoval();
        boolean changed;
        if(prism==null&&index>=Blueprint.SIZE||!paid)changed=level.removeBlock(worldPosition,false);
        else{
            var state=Printer.materialState(index,turns,prism);
            changed=state!=null&&level.setBlock(worldPosition,state,Block.UPDATE_ALL);
        }
        if(!changed){
            resumeRemoval();
            level.scheduleTick(worldPosition,getBlockState().getBlock(),80);
        }
    }
}

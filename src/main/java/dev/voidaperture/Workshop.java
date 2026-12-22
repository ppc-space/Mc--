package dev.voidaperture;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.*;
import static dev.voidaperture.Industry.*;

final class Workshop extends BlockEntity {
    static final int OUT=6, SIZE=7;
    static final String GEN="fold_generator", PRESS="manual_press";
    static final class Device extends Block implements EntityBlock {
        final String id;
        final List<Job> recipes;
        Device(String id){
            super(Properties.of().strength(4,10).sound(SoundType.METAL).requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK));
            this.id=id;
            recipes=jobs().stream().filter(j->j.station().equals(id)).toList();
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){
            return !c.getItemInHand().hasTag()&&MachineBoundary.permits(c.getLevel(),c.getClickedPos())?defaultBlockState():null;
        }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Workshop(p,s);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState s,BlockEntityType<T> t){
            return level.isClientSide||t!=Industry.TYPE.get()?null:(w,p,b,e)->((Workshop)e).step((ServerLevel)w);
        }
        @Override public void setPlacedBy(Level l,BlockPos p,BlockState state,LivingEntity who,ItemStack stack){
            if(!l.isClientSide&&who instanceof Player player&&l.getBlockEntity(p) instanceof Workshop m){
                m.owner=player.getUUID();m.setChanged();
            }
        }
        @Override public InteractionResult use(BlockState s,Level l,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
            if(player instanceof ServerPlayer p&&l.getBlockEntity(pos) instanceof Workshop m){
                if(!active(l))p.displayClientMessage(Component.literal("当前为旧配方。管理员可用 /va energy industry 预览升级。"),false);
                else if(!m.canUse(p))p.displayClientMessage(Component.literal("当前无法操作此设备"),true);
                else if(FoldEnergy.drainMachine(p.serverLevel(),p,m,p.getMainHandItem()))return InteractionResult.CONSUME;
                else p.openMenu(new SimpleMenuProvider((i,inv,user)->new WorkshopMenu(i,inv,m),getName()));
            }
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override public void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){
            if(!next.is(this)&&!l.isClientSide&&l.getBlockEntity(p) instanceof Workshop m){
                m.retired=true;
                for(int i=0;i<SIZE;i++){
                    var stack=m.slots.getStackInSlot(i);m.slots.setStackInSlot(i,ItemStack.EMPTY);
                    if(!stack.isEmpty())Containers.dropItemStack(l,p.getX()+.5,p.getY()+.5,p.getZ()+.5,stack);
                }
            }
            super.onRemove(s,l,p,next,moving);
        }
    }

    final Device device;
    UUID owner;
    final OutputSettings output=new OutputSettings();
    int selected,queued,progress,status,energy;
    boolean paused,boost,continuous,retired;
    private FoldGeneratorBudget generator=new FoldGeneratorBudget();
    final FoldEnergyBalance received=new FoldEnergyBalance(SupplyMode.CAPACITY);
    final ItemStackHandler slots=new ItemStackHandler(SIZE){
        @Override protected void onContentsChanged(int index){setChanged();}
        @Override public boolean isItemValid(int index,ItemStack stack){
            return accepts(index,stack);
        }
    };
    Workshop(BlockPos p,BlockState s){super(Industry.TYPE.get(),p,s);device=(Device)s.getBlock();}
    boolean generator(){return GEN.equals(device.id);}
    Job job(){return generator()?null:device.recipes.get(selected);}
    boolean canUse(Player p){
        return !retired&&!isRemoved()&&p.isAlive()&&!p.isSpectator()&&p.mayBuild()&&level==p.level()&&active(level)
            &&worldPosition.distToCenterSqr(p.position())<=64&&level.hasChunkAt(worldPosition)
            &&level.getBlockEntity(worldPosition)==this&&level.mayInteract(p,worldPosition)&&MachineBoundary.permits(level,worldPosition);
    }
    boolean accepts(int i,ItemStack s){
        if(i<0||i>=OUT||s.isEmpty())return false;
        if(generator())return i==0&&s.is(item("fold_fuel_chip"))&&plain(s);
        return i<job().inputs().size()&&job().inputs().get(i).accepts(s);
    }
    boolean working(){return continuous||queued>0;}
    int powerDemand(){
        if(generator()||!working()||paused||!ready(job())||!outputFits(job().output().stack()))return 0;
        int wanted=PRESS.equals(device.id)?4:job().energy();
        return Math.max(0,wanted-received.amount());
    }
    int feed(ItemStack offered,int limit){
        if(paused||!working()||offered.isEmpty()||limit<=0)return 0;
        for(int i=0;i<OUT;i++){
            if(!accepts(i,offered))continue;
            int each=generator()?1:job().inputs().get(i).count();
            int n=SupplyMode.request(each,queued,continuous,slots.getStackInSlot(i).getCount(),Math.min(offered.getCount(),limit));
            if(n<=0)return 0;
            return n-slots.insertItem(i,offered.copyWithCount(n),false).getCount();
        }
        return 0;
    }
    boolean emptyInputs(){for(int i=0;i<OUT;i++)if(!slots.getStackInSlot(i).isEmpty())return false;return true;}
    boolean control(int action){
        if(action>=9&&action<=15)output.toggle(action==9?6:action-10);
        else if(action==0||action==1){
            if(generator()||working()||!emptyInputs())return false;
            selected=Math.floorMod(selected+(action==0?-1:1),device.recipes.size());
            progress=0;boost=false;
        }else if(action>=2&&action<=5){
            if(working())return false;
            int count=new int[]{1,4,16,64}[action-2];
            if(count==64&&!PRESS.equals(device.id)&&!generator())return false;
            queued=count;paused=false;
        }else if(action==6&&working())paused=!paused;
        else if(action==7){
            queued=0;progress=0;continuous=false;paused=false;boost=false;
        }else if(action==8&&!working()&&(generator()||device.id.equals("continuous_conditioner"))){
            continuous=true;paused=false;
        }else return false;
        setChanged();return true;
    }
    int ticks(){return generator()?50:job().ticks()/(boost?2:1);}
    int cost(){return generator()?0:boost?4:job().energy();}
    int value(int key){
        var g=generator.snapshot();
        return switch(key){
            case 0->IndustryCatalog.MACHINES.indexOf(device.id);
            case 1->selected;
            case 2->continuous?-1:queued;
            case 3->generator()?g.remaining():progress;
            case 4->ticks();
            case 5->cost();
            case 6->status;
            case 7->energy&65535;
            case 8->generator()?g.stored():received.amount();
            case 9->paused?1:0;
            case 10->emptyInputs()?1:0;
            case 11->output.bits();
            default->0;
        };
    }
    private boolean outputFits(ItemStack result){
        ItemStack stored=slots.getStackInSlot(OUT);
        return stored.isEmpty()||ItemStack.isSameItemSameTags(stored,result)&&stored.getCount()+result.getCount()<=stored.getMaxStackSize();
    }
    private boolean ready(Job j){
        for(int i=0;i<j.inputs().size();i++){
            var s=slots.getStackInSlot(i);var need=j.inputs().get(i);
            if(!need.accepts(s)||s.getCount()<need.count())return false;
        }
        return true;
    }
    private void finish(){
        progress=0;boost=false;if(queued>0)queued--;setChanged();
    }
    private boolean commit(Job j,ItemStack result){
        if(retired||isRemoved()||!working()||paused||j!=job()||!ready(j)||!outputFits(result))return false;
        int produced=result.getCount()+slots.getStackInSlot(OUT).getCount();
        for(int i=0;i<j.inputs().size();i++)slots.extractItem(i,j.inputs().get(i).count(),false);
        slots.setStackInSlot(OUT,result.copyWithCount(produced));
        finish();return true;
    }
    // In a loaded border chunk vanilla can skip block-entity ticks. Index only live
    // server instances and deduplicate against the normal ticker by game time.
    private static final Map<ServerLevel,Set<Workshop>> LOADED=new WeakHashMap<>();
    private long lastStep=Long.MIN_VALUE;
    @Override public void onLoad(){
        super.onLoad();
        if(level instanceof ServerLevel w)
            LOADED.computeIfAbsent(w,k->Collections.newSetFromMap(new WeakHashMap<>())).add(this);
    }
    static void finishTick(ServerLevel w){
        var machines=LOADED.get(w);
        if(machines==null)return;
        for(var m:List.copyOf(machines)){
            if(m.isRemoved()||m.level!=w){machines.remove(m);continue;}
            if(m.lastStep==w.getGameTime())continue;
            var at=m.worldPosition;
            var chunk=w.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
            if(chunk!=null&&chunk.getBlockEntity(at,net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK)==m)
                m.step(w);
        }
    }
    private void step(ServerLevel w){
        if(lastStep==w.getGameTime())return;
        lastStep=w.getGameTime();
        if(!w.getWorldBorder().isWithinBounds(worldPosition))return;
        if(retired||owner==null||!active(w)||!MachineBoundary.permits(w,worldPosition)){status=6;return;}
        if((w.getGameTime()+worldPosition.asLong())%10==0){
            energy=received.amount()+FoldEnergy.availableAt(w,worldPosition,owner);
            if(!generator()&&!slots.getStackInSlot(OUT).isEmpty()){
                output.next(i->{
                    int sent=AutoOutput.send(w,worldPosition,Direction.from3DDataValue(i),slots.getStackInSlot(OUT));
                    if(sent>0)slots.extractItem(OUT,sent,false);
                    return sent>0;
                });
            }
        }
        if(paused){status=5;return;}
        if(generator()){generate(w);return;}
        if(!working()){status=0;return;}
        Job j=job();
        if(!ready(j)){status=2;return;}
        var result=j.output().stack();
        if(!outputFits(result)){status=3;return;}
        if(j.fuel()&&!FoldFuelPolicy.permitsIndustry(w)){status=7;return;}
        energy=received.amount()+FoldEnergy.availableAt(w,worldPosition,owner);
        if(progress==0)boost=PRESS.equals(device.id)&&energy>=4;
        if(energy<cost()){
            if(boost){progress*=2;boost=false;}
            else {status=4;return;}
        }
        status=1;
        if(progress+1<ticks()){progress++;setChanged();return;}
        boolean ok=received.payWithBackup(cost(),
            (rest,work)->FoldEnergy.tryWork(w,worldPosition,owner,rest,work),()->commit(j,result));
        if(!ok)status=4;
    }
    private void generate(ServerLevel w){
        var before=generator.snapshot();
        if(!working()&&before.remaining()==0&&before.stored()==0){status=0;return;}
        if(!FoldFuelPolicy.permitsIndustry(w)){status=7;return;}
        if(output.enabled()==0){status=9;return;}
        // Burn at most one chip at a time. Unstarted chips remain real, reclaimable stacks.
        generator.running(true);
        if(working()&&before.remaining()==0&&before.stored()<400&&accepts(0,slots.getStackInSlot(0))){
            generator.queue(1,n->slots.extractItem(0,n,false).getCount());
            if(queued>0)queued--;
        }
        int made=generator.generate(true);
        int sent=generator.emit(true,8,n->FoldEnergy.deposit(w,worldPosition,owner,n,output.enabled()));
        status=sent>0||made>0?1:before.stored()>0?8:working()?2:0;
        if(made>0||sent>0)setChanged();
    }
    @Override public boolean onlyOpCanSetNbt(){return true;}
    @Override protected void saveAdditional(CompoundTag t){
        super.saveAdditional(t);
        if(owner!=null)t.putUUID("Owner",owner);
        t.put("Inventory",slots.serializeNBT());t.putInt("OutputFaces",output.bits());
        if(received.amount()>0)t.putInt("ReceivedFoldEnergy",received.amount());
        t.putString("Recipe",generator()?"":job().output().id());
        t.putInt("Queue",queued);t.putInt("Progress",progress);
        t.putBoolean("Paused",paused);t.putBoolean("Auto",continuous);t.putBoolean("Boost",boost);
        var g=generator.snapshot();t.putInt("Burn",g.remaining());t.putInt("Buffer",g.stored());
    }
    @Override public void load(CompoundTag t){
        super.load(t);
        owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;
        received.restore(0);
        if(owner!=null&&!generator()&&t.contains("ReceivedFoldEnergy",net.minecraft.nbt.Tag.TAG_INT))
            received.restore(t.getInt("ReceivedFoldEnergy"));
        output.restore(t.contains("OutputFaces")?t.getInt("OutputFaces"):OutputSettings.DEFAULT);
        var inv=t.getCompound("Inventory");inv.putInt("Size",SIZE);slots.deserializeNBT(inv);
        int match=-1;
        for(int i=0;i<device.recipes.size();i++)if(device.recipes.get(i).output().id().equals(t.getString("Recipe")))match=i;
        selected=Math.max(0,match);
        paused=t.getBoolean("Paused");boost=PRESS.equals(device.id)&&t.getBoolean("Boost");
        continuous=(generator()||device.id.equals("continuous_conditioner"))&&t.getBoolean("Auto");
        queued=Math.max(0,Math.min(64,t.getInt("Queue")));
        progress=Math.max(0,Math.min(ticks()-1,t.getInt("Progress")));
        if(!generator()&&match<0){queued=0;progress=0;continuous=false;boost=false;}
        if(generator())generator=FoldGeneratorBudget.restore(new FoldGeneratorBudget.Snapshot(1,0,
            Math.max(0,Math.min(399,t.getInt("Burn"))),Math.max(0,Math.min(400,t.getInt("Buffer"))),false));
    }
    // Never expose the mutable inventory. Inputs can only be supplied; only finished goods can leave.
    private LazyOptional<IItemHandler> port=LazyOptional.of(Port::new);
    private final class Port implements IItemHandler{
        boolean live(){return level instanceof ServerLevel w&&w.getServer().isSameThread()&&!retired&&!isRemoved()&&active(w)
            &&owner!=null&&w.hasChunkAt(worldPosition)&&w.getBlockEntity(worldPosition)==Workshop.this&&MachineBoundary.permits(w,worldPosition);}
        public int getSlots(){return SIZE;}
        public int getSlotLimit(int i){return 64;}
        public ItemStack getStackInSlot(int i){return live()&&i>=0&&i<SIZE?slots.getStackInSlot(i).copy():ItemStack.EMPTY;}
        public boolean isItemValid(int i,ItemStack s){return live()&&accepts(i,s);}
        public ItemStack insertItem(int i,ItemStack s,boolean simulate){return isItemValid(i,s)?slots.insertItem(i,s,simulate):s;}
        public ItemStack extractItem(int i,int n,boolean simulate){return !AutoOutput.busy()&&i==OUT&&n>0&&live()?slots.extractItem(i,n,simulate):ItemStack.EMPTY;}
    }
    @Override public <T> LazyOptional<T> getCapability(Capability<T> cap,Direction side){
        if(cap==ForgeCapabilities.ITEM_HANDLER)return port.cast();
        return super.getCapability(cap,side);
    }
    @Override public void invalidateCaps(){super.invalidateCaps();port.invalidate();}
    @Override public void reviveCaps(){super.reviveCaps();port=LazyOptional.of(Port::new);}
}

package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import java.util.*;

final class R2Device extends BaseContainerBlockEntity implements WorldlyContainer {
    static final int[] RATE={2000,8000,30000,80000},CAP={20000,40000,80000,160000},
        BANK={1000000,7500000,20000000,64000000},COST={800,2000,6000,18000};
    static final class Housing extends BaseEntityBlock {
        final String id;
        Housing(String id){
            super(Properties.of().strength(3,8).lightLevel(s->s.getValue(BlockStateProperties.LIT)?9:0)
                    .sound(id.equals("modified_case")?SoundType.WOOD:SoundType.METAL));
            this.id=id;registerDefaultState(defaultBlockState().setValue(BlockStateProperties.LIT,false).setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH));
        }
        @Override public void setPlacedBy(Level w,BlockPos pos,BlockState state,net.minecraft.world.entity.LivingEntity placer,ItemStack stack){
            if(placer instanceof ServerPlayer p&&w.getBlockEntity(pos) instanceof R2Device d){
                d.line.front=p.getDirection().getOpposite();w.setBlock(pos,state.setValue(BlockStateProperties.HORIZONTAL_FACING,d.line.front),2);d.line.owner=p.getUUID();d.setChanged();
                d.itemFacesChanged();
            }
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(BlockStateProperties.LIT,BlockStateProperties.HORIZONTAL_FACING);}
        @Override public RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new R2Device(p,s);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){
            return l.isClientSide||id.equals("modified_case")?null:createTickerHelper(t,R2.TYPE.get(),R2Device::tick);
        }
        @Override public InteractionResult use(BlockState s,Level w,BlockPos pos,Player p,InteractionHand h,BlockHitResult hit){
            if(p instanceof ServerPlayer sp&&w.getBlockEntity(pos) instanceof R2Device d&&w.mayInteract(p,pos)){
                if(dev.voidaperture.orbitprint.WarpConstruction.interact(sp,pos))return InteractionResult.CONSUME;
                if(id.equals("depot")&&h==InteractionHand.MAIN_HAND&&p.getMainHandItem().is(Items.HOPPER)
                        &&w.dimension()==dev.voidaperture.hollow.HollowGate.KEY){
                    if(!p.mayBuild()||!d.line.edit(sp)||d.line.owner==null)
                        Gate.note(sp,"仅货栈放置者或管理员可切换工业城物流");
                    else{
                        d.cityDepot=!d.cityDepot;d.setChanged();
                        Gate.note(sp,d.cityDepot?"已加入工业城物流 · 同主三期城内自动收发 · 红石信号暂停":"已退出工业城物流");
                    }
                    return InteractionResult.CONSUME;
                }
                if(!p.isShiftKeyDown()){
                    if(id.equals("vault")&&d.canOpen(p))R2Vault.open(sp,d,false);else sp.openMenu(d);
                }
                if(!id.equals("modified_case"))Gate.note(sp,d.reading());
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
        @Override public void onRemove(BlockState old,Level w,BlockPos pos,BlockState next,boolean move){
            if(!next.is(this)&&w.getBlockEntity(pos) instanceof R2Device d){
                Containers.dropContents(w,pos,d);w.updateNeighbourForOutputSignal(pos,this);
            }
            super.onRemove(old,w,pos,next,move);
        }
    }
    @Override public int[] getSlotsForFace(Direction side){
        if(stacks.size()==45)return java.util.stream.IntStream.range(0,45).toArray();
        return switch(itemMode(side)){case 1->new int[]{0,1,2,3};case 2->new int[]{8,7,6,5};case 3->new int[]{7};default->new int[0];};
    }
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack stack,Direction side){
        return stacks.size()==45||itemMode(side)==1&&!line.paused&&line.accept(slot,stack);
    }
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction side){
        return stacks.size()==45||extractable(slot,stack,side)>0;
    }
    private int extractable(int slot,ItemStack stack,Direction side){
        int mode=itemMode(side);
        if(line.paused||slot<0||slot>=getContainerSize()||!line.output(slot)
                ||(mode!=2&&(mode!=3||slot!=7))
                ||!(line.filter==0||line.filter==1&&slot==8||line.filter==2&&slot==7)
                ||stack.isEmpty()
                ||(!line.rule.isEmpty()&&!ItemStack.isSameItemSameTags(stack,line.rule)))return 0;
        return Math.max(0,stack.getCount()-line.keep);
    }
    private int itemMode(Direction side){
        return side==null||!itemPortsActive||isRemoved()?0:line.mode(side);
    }
    private boolean itemFace(Direction side){
        int mode=itemMode(side);
        return mode>=1&&mode<=3;
    }
    private final Map<Direction,ItemPort> itemPorts=new EnumMap<>(Direction.class);
    private final IItemHandler inventory=new InvWrapper(this);
    private boolean itemPortsActive=true;
    @Override public <T> LazyOptional<T> getCapability(Capability<T> cap,Direction side){
        if(cap!=ForgeCapabilities.ITEM_HANDLER||stacks.size()==45)return super.getCapability(cap,side);
        return itemFace(side)?itemPorts.computeIfAbsent(side,ItemPort::new).capability.cast():LazyOptional.empty();
    }
    void itemFacesChanged(){
        if(stacks.size()==45)return;
        for(Direction side:Direction.values()){
            if(itemFace(side))continue;
            var old=itemPorts.remove(side);
            if(old!=null)old.capability.invalidate();
        }
        if(level!=null)level.updateNeighborsAt(worldPosition,getBlockState().getBlock());
    }
    @Override public void invalidateCaps(){
        itemPortsActive=false;
        super.invalidateCaps();
        var old=List.copyOf(itemPorts.values());
        itemPorts.clear();
        for(var port:old)port.capability.invalidate();
    }
    @Override public void reviveCaps(){
        super.reviveCaps();
        itemPortsActive=true;
    }
    private final class ItemPort implements IItemHandler {
        private final Direction side;
        private final LazyOptional<IItemHandler> capability=LazyOptional.of(()->this);
        ItemPort(Direction side){this.side=side;}
        private boolean liveSlot(int slot){
            return slot>=0&&slot<getContainerSize()&&capability.isPresent()&&itemFace(side);
        }
        // Keep inventory indices stable while the face is reconfigured.
        @Override public int getSlots(){return getContainerSize();}
        @Override public int getSlotLimit(int slot){return liveSlot(slot)?getMaxStackSize():0;}
        @Override public ItemStack getStackInSlot(int slot){
            if(!liveSlot(slot)||line.paused)return ItemStack.EMPTY;
            var stack=getItem(slot);
            if(itemMode(side)==1&&slot<4)return stack.copy();
            int count=extractable(slot,stack,side);
            return count>0?stack.copyWithCount(count):ItemStack.EMPTY;
        }
        @Override public boolean isItemValid(int slot,ItemStack stack){
            return liveSlot(slot)&&itemMode(side)==1&&line.acceptsIngredient(slot,stack);
        }
        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){
            if(!liveSlot(slot)||!canPlaceItemThroughFace(slot,stack,side))return stack;
            return inventory.insertItem(slot,simulate?stack:stack.copy(),simulate);
        }
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate){
            if(!liveSlot(slot)||amount<=0)return ItemStack.EMPTY;
            var stack=getItem(slot);
            int count=Math.min(Math.min(amount,stack.getMaxStackSize()),extractable(slot,stack,side));
            if(count<=0)return ItemStack.EMPTY;
            return simulate?stack.copyWithCount(count):removeItem(slot,count);
        }
    }
    final Production line=new Production(this);
    final NonNullList<ItemStack> stacks;
    int energy,burn,progress,rate;
    boolean shielding;
    String job="",status="待机";
    private UUID link=UUID.randomUUID();
    boolean formed,oldFrame,cityDepot;
    R2Device(BlockPos p,BlockState s){
        super(R2.TYPE.get(),p,s);
        stacks=NonNullList.withSize(switch(id()){case "modified_case","depot","vault"->45;default->9;},ItemStack.EMPTY);
    }
    @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(){return id().equals("abyss")?new net.minecraft.world.phys.AABB(worldPosition).inflate(2,0,2).expandTowards(0,7,0):
            new net.minecraft.world.phys.AABB(worldPosition).inflate(id().equals("parallel")?3:1,2,id().equals("parallel")?3:1);}
    String id(){return ((Housing)getBlockState().getBlock()).id;}
    int tier(){return id().startsWith("energy")?id().charAt(6)-48:0;}
    boolean battery(){return id().startsWith("energy")&&id().endsWith("1");}
    boolean producer(){return id().equals("harvester")||id().equals("polar")||id().startsWith("energy")&&id().endsWith("0");}
    int capacity(){return id().equals("abyss")?20000000:battery()?BANK[tier()]:producer()?CAP[tier()]:160000;}
    static String le(int n){return java.math.BigDecimal.valueOf(n,3).stripTrailingZeros().toPlainString();}
    String reading(){
        if(id().equals("depot")&&level instanceof ServerLevel depotWorld&&depotWorld.dimension()==dev.voidaperture.hollow.HollowGate.KEY){
            if(!cityDepot)return "持漏斗右击加入三期工业城物流";
            return line.redstoneOK(depotWorld)?"工业城物流 · 已加入 · 持漏斗右击退出":"工业城物流 · 红石信号已暂停收发";
        }
        return status+" · "+le(energy)+" / "+le(capacity())+" LE · "+le(rate)+" LE/t"+(progress>0?" · "+progress+" t":"");}
    @Override protected Component getDefaultName(){return getBlockState().getBlock().getName();}
    @Override protected AbstractContainerMenu createMenu(int i,Inventory inv){
        return stacks.size()==45?new ChestMenu(MenuType.GENERIC_9x5,i,inv,this,5):new FactoryMenu(i,inv,this);
    }
    @Override public int getContainerSize(){return stacks.size();}
    @Override public boolean isEmpty(){return stacks.stream().allMatch(ItemStack::isEmpty);}
    @Override public ItemStack getItem(int i){return stacks.get(i);}
    @Override public ItemStack removeItem(int i,int n){var v=ContainerHelper.removeItem(stacks,i,n);if(!v.isEmpty())setChanged();return v;}
    @Override public ItemStack removeItemNoUpdate(int i){return ContainerHelper.takeItem(stacks,i);}
    @Override public void setItem(int i,ItemStack v){stacks.set(i,v);setChanged();}
    @Override public void clearContent(){stacks.clear();setChanged();}
    @Override public boolean stillValid(Player p){return Container.stillValidBlockEntity(this,p);}
    @Override protected void saveAdditional(CompoundTag t){
        super.saveAdditional(t);if(cityDepot)t.putBoolean("CityDepot",true);t.putBoolean("WorkshopFrame",!oldFrame);line.save(t);ContainerHelper.saveAllItems(t,stacks);t.putInt("LE",energy);t.putInt("Fuel",burn);
        t.putInt("Work",progress);t.putString("Job",job);t.putUUID("Link",link);
    }
    @Override public void load(CompoundTag t){
        super.load(t);cityDepot=t.getBoolean("CityDepot");oldFrame=!t.getBoolean("WorkshopFrame");line.load(t);stacks.clear();ContainerHelper.loadAllItems(t,stacks);
        energy=Math.max(0,Math.min(capacity(),t.getInt("LE")));burn=Math.max(0,t.getInt("Fuel"));
        progress=t.getInt("Work");job=t.getString("Job");if(t.hasUUID("Link"))link=t.getUUID("Link");
        if(!t.contains("Factory")&&progress>0&&line.recipe()!=null)line.legacy=true;
    }
    static void bind(ServerPlayer p,ItemStack stack,R2Device d){
        if(!d.canOpen(p))return;
        var t=stack.getOrCreateTag();t.putLong("Vault",d.worldPosition.asLong());t.putUUID("Link",d.link);
        t.putString("Level",p.level().dimension().location().toString());Gate.note(p,"已绑定统储中枢");
    }
    static void remote(ServerPlayer p,ItemStack stack,boolean mode){
        // Never grant elevated permissions from an item or a client-controlled tag.
        if(mode){
            var terminal=p.getOffhandItem();
            if(terminal.is(R2.item("tab"))&&p.hasPermissions(2)){
                terminal.getOrCreateTag().putBoolean("ModeBound",true);
                Gate.note(p,"映影仪已绑定 · 潜行使用基维片切换");return;
            }
        }
        if(mode||p.isShiftKeyDown()&&stack.hasTag()&&stack.getTag().getBoolean("ModeBound")){
            if(!p.hasPermissions(2)){Gate.note(p,"切换游戏模式需要管理员权限");return;}
            var next=GameType.byId((p.gameMode.getGameModeForPlayer().getId()+1)%4);
            p.setGameMode(next);return;
        }
        var t=stack.getTag();
        if(t!=null&&t.hasUUID("Link"))for(ServerLevel w:p.server.getAllLevels()){
            if(!w.dimension().location().toString().equals(t.getString("Level")))continue;
            BlockPos pos=BlockPos.of(t.getLong("Vault"));
            if(w.isLoaded(pos)&&w.getBlockEntity(pos) instanceof R2Device d&&d.link.equals(t.getUUID("Link"))
                    &&d.id().equals("vault")&&d.canOpen(p)&&w.mayInteract(p,pos)){
                int price=w==p.level()?0:1000;
                if(d.energy<price){Gate.note(p,"跨维度访问需要 1 LE");return;}
                d.energy-=price;d.setChanged();
                R2Vault.open(p,d,true);return;
            }
        }
        Gate.note(p,"请主手持基维片右击统储中枢绑定，并保持节点加载");
    }
    // All values are milli-LE. New ordinary fuel yields 25 milli-LE per burn tick. Saved remainders are already milli-LE.
    void generate(ServerLevel w){
        int space=capacity()-energy;
        if(space<=0){status="内储已满";return;}
        if(id().equals("harvester")){
            for(Direction side:Direction.values()){
                var q=worldPosition.relative(side);
                if(w.isLoaded(q)&&w.getBlockState(q).getLightEmission(w,q)>=10){rate=Math.min(space,20);break;}
            }
            status=rate>0?"拾光":"需要相邻亮度 ≥ 10 的光源";
        }else{
            int limit= Math.min(space,RATE[tier()]);
            if(id().equals("polar"))limit=Math.min(space,8000);
            while(rate<limit){
                if(burn==0){
                    var fuel=getItem(0);
                    if(fuel.isEmpty()||line.reserveFuel&&fuel.is(R2.item("freq"))&&fuel.getCount()==1)break;
                    boolean special=fuel.is(R2.item("freq"))&&id().equals("polar");
                    int ticks=special?1600000:ForgeHooks.getBurnTime(fuel,RecipeType.SMELTING);
                    if(ticks<200)break;
                    var remainder=fuel.getCraftingRemainingItem();
                    if(!remainder.isEmpty()&&fuel.getCount()>1)break;
                    if(!remainder.isEmpty()&&!getItem(8).isEmpty())break;
                    fuel.shrink(1);if(!remainder.isEmpty())setItem(8,remainder);burn=special?ticks:(int)Math.min(Integer.MAX_VALUE,25L*ticks);
                }
                int n=Math.min(limit-rate,burn);burn-=n;rate+=n;
            }
            status=rate>0?"跃迁放能":"首格放入燃烧值 ≥ 200 的燃料";
        }
        energy+=rate;if(rate>0)setChanged();
    }
    UUID identity(){return link;}
    boolean activate(){
        if(!id().equals("energy31")||energy<BANK[3])return false;
        energy-=BANK[3];setChanged();return true;
    }
    boolean boost(){
        if(!id().equals("merge")||!formed||energy<2000)return false;
        energy-=2000;setChanged();return true;
    }
    void share(ServerLevel w){FactoryIO.power(w,this);}
    static final Set<R2Device> ACTIVE=Collections.newSetFromMap(new WeakHashMap<>());
    public static boolean protectedWorld(ServerLevel w){
        return Production.protection(w)!=null;
    }
    FactoryPlan frame(){return oldFrame?FactoryPlan.OLD:FactoryPlan.of(id());}
    Direction frameFace(){return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);}
    boolean ironPort(Direction side){
        if(!line.framed()||!side.getAxis().isHorizontal())return false;
        var offset=BlockPos.ZERO.relative(side);
        for(var cell:frame().facing(frameFace())){
            if(cell.offset().getY()>0)break;
            if(cell.offset().equals(offset))return cell.part()==FactoryPlan.Part.IRON;
        }
        return false;
    }
    record Fault(BlockPos at,String message){}
    Fault missing(ServerLevel w){
        if(!line.framed())return null;
        if(!oldFrame&&(!w.isLoaded(worldPosition.above())||!w.isEmptyBlock(worldPosition.above())))
            return new Fault(worldPosition.above(),"核心上方需留空");
        var cells=frame().facing(frameFace());
        for(int i=1;i<cells.size();i++){
            var cell=cells.get(i);
            var at=worldPosition.offset(cell.offset());
            if(!w.isLoaded(at))return new Fault(at,"结构区块未加载");
            if(!w.getBlockState(at).is(cell.part().block(id())))return new Fault(at,"缺少"+cell.part().label+" · 点定位");
        }
        return null;
    }
    boolean structure(ServerLevel w){return missing(w)==null;}
    record Work(String output,int ticks,int price,List<String> inputs){}
    static final Map<String,Work> WORK=Map.ofEntries(
        Map.entry("well",new Work("prism",80,800,List.of("blank"))),
        Map.entry("grow",new Work("slice",120,2000,List.of("raw_refraction"))),
        Map.entry("forge",new Work("phase_tungsten_ingot",160,6000,List.of("rift_iron_ingot","minecraft:iron_ingot"))),
        Map.entry("kettle",new Work("freq",160,6000,List.of("raw_refraction","minecraft:redstone"))),
        Map.entry("anneal",new Work("anchor",240,18000,List.of("base","terminal_spatial_matter","fluid"))),
        Map.entry("logic",new Work("matrix",240,18000,List.of("carrier","slice","prism"))),
        Map.entry("spectrum",new Work("real",240,18000,List.of("guidebase"))),
        Map.entry("abyss",new Work("gap_shard",200,18000,List.of("anti"))),
        Map.entry("basic",new Work("blank",100,800,List.of("minecraft:glass"))));
    boolean room(int slot,Item item){
        var s=getItem(slot);return s.isEmpty()||s.is(item)&&!s.hasTag()&&s.getCount()<s.getMaxStackSize();
    }
    void output(int slot,Item item){
        if(getItem(slot).isEmpty())setItem(slot,new ItemStack(item));else getItem(slot).grow(1);
    }
    void work(ServerLevel w){
        String k=id();
        if(k.equals("parallel")){
            StringBuilder key=new StringBuilder();boolean roomForOre=false;
            for(int i=0;i<4;i++){
                var v=getItem(i);
                if(v.isEmpty()){key.append("-;");continue;}
                if(!line.sample(v)){status="前四格仅接受原矿";return;}
                key.append(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(v.getItem())).append(';');
                roomForOre|=room(i+5,v.getItem());
            }
            if(!roomForOre){
                if(key.toString().equals("-;-;-;-;")&&!job.isEmpty()){job="";progress=0;setChanged();}
                status="检查四臂样本与尾部产物槽";return;
            }
            String sample=key.toString();
            if(!sample.equals(job)){
                if(!job.isEmpty()){status="先停机清空产物并解除校准";return;}
            if(energy<100000){status="校准需要 100 LE";return;}
                energy-=100000;progress=0;job=sample;setChanged();
            }
            if(++progress>=1200){
                for(int i=0;i<4;i++){
                    var v=getItem(i);if(!v.isEmpty()&&room(i+5,v.getItem()))output(i+5,v.getItem());
                }
                progress=0;line.finish();
            }
            status="原矿复制";setChanged();return;
        }
        line.process(w);
    }
    // Only R2 processing inputs are exposed. Never touch general inventories,
    // outputs, older machines, warp structures, unloaded chunks or valuables in arbitrary slots.
    void absorb(ServerLevel w){
        int cx=worldPosition.getX()>>4,cz=worldPosition.getZ()>>4;
        int remaining=18000;
        for(int x=cx-2;x<=cx+2;x++)for(int z=cz-2;z<=cz+2;z++){
            var chunk=w.getChunkSource().getChunkNow(x,z);
            if(chunk==null)continue;
            for(var be:chunk.getBlockEntities().values()){
                if(!(be instanceof R2Device d)||d==this||!d.formed||d.isRemoved()||!line.allowed(d)||d.progress>0||!d.line.donate)continue;
                String k=d.id();
                if(!Set.of("well","grow","forge","kettle","energy02","energy12","energy22").contains(k))continue;
                int n=Math.min(remaining,Math.min(d.energy,capacity()-energy));
                if(n>0){energy+=n;remaining-=n;d.energy-=n;d.setChanged();setChanged();}
                var recipe=WORK.get(k.startsWith("energy")?"basic":k);
                var input=d.getItem(0);
                if(input.is(R2.item(recipe.inputs.get(0)))&&!input.hasTag()&&room(7,R2.item("gap_shard"))){
                    input.shrink(1);d.progress=0;d.setChanged();output(7,R2.item("gap_shard"));setChanged();
                    var pos=d.worldPosition;
                    w.sendParticles(ParticleTypes.REVERSE_PORTAL,pos.getX()+.5,pos.getY()+1.12,pos.getZ()+.5,7,.2,.22,.2,.02);
                }
            }
        }
    }
    static void tick(Level level,BlockPos pos,BlockState s,R2Device d){
        if(!(level instanceof ServerLevel w))return;
        d.rate=0;d.shielding=false;
        var fault=d.missing(w);
        d.formed=fault==null&&d.line.redstoneOK(w);
        if(d.formed&&d.line.paused)d.status="已暂停";
        else if(!d.formed)d.status=fault==null?"红石锁定":fault.message();
        else if(d.producer()||d.battery()){
            if(d.producer())d.generate(w);else d.status="储能";
            if(d.energy>0)d.share(w);
        }else if(d.id().equals("abyss")&&d.line.ignited){
            d.line.maintain();d.shielding=d.rate==-Production.SHIELD_COST;
            if((!d.line.done||d.line.continuous)&&d.getItem(0).is(R2.item("anti"))&&d.energy>=18000){
                int maintenance=d.rate;d.work(w);if(d.rate!=maintenance)d.rate+=maintenance;
            }
        }
        else if(d.line.done)d.status="单批完成 · 点击启动";
        else d.work(w);
        if(d.formed&&!d.line.paused&&w.getGameTime()%20==0)FactoryIO.local(w,d);
        boolean active=d.formed&&(d.rate!=0||d.battery()&&d.energy>0||d.status.equals("原矿复制"));
        if(d.id().equals("abyss")){
            if(d.shielding)ACTIVE.add(d);else ACTIVE.remove(d);
            if(!d.getItem(1).is(Items.NETHER_STAR)&&d.line.absorbing){d.line.absorbing=false;d.setChanged();}
            // An ignited collector can run outside the Hollow without paying for a nonexistent shield.
            boolean collecting=d.formed&&!d.line.paused&&d.line.absorbing
                &&(active||d.line.ignited&&w.dimension()!=HollowGate.KEY);
            if(collecting&&w.getGameTime()%20==0)d.absorb(w);
            active|=collecting;
        }
        if(active!=s.getValue(BlockStateProperties.LIT))w.setBlock(pos,s.setValue(BlockStateProperties.LIT,active),2);
        if(active&&w.getGameTime()%8==0)w.sendParticles(ParticleTypes.END_ROD,pos.getX()+.5,pos.getY()+1.15,pos.getZ()+.5,2,.18,.06,.18,.01);
    }
}

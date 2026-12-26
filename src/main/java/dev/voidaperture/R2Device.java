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
import java.util.*;

final class R2Device extends BaseContainerBlockEntity {
    static final int[] RATE={2000,8000,30000,80000},CAP={20000,40000,80000,160000},
        BANK={1000000,7500000,20000000,64000000},COST={800,2000,6000,18000};
    static final class Housing extends BaseEntityBlock {
        final String id;
        Housing(String id){
            super(Properties.of().strength(3,8).lightLevel(s->s.getValue(BlockStateProperties.LIT)?9:0)
                    .sound(id.equals("modified_case")?SoundType.WOOD:SoundType.METAL));
            this.id=id;registerDefaultState(defaultBlockState().setValue(BlockStateProperties.LIT,false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(BlockStateProperties.LIT);}
        @Override public RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new R2Device(p,s);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){
            return l.isClientSide||id.equals("modified_case")?null:createTickerHelper(t,R2.TYPE.get(),R2Device::tick);
        }
        @Override public InteractionResult use(BlockState s,Level w,BlockPos pos,Player p,InteractionHand h,BlockHitResult hit){
            if(p instanceof ServerPlayer sp&&w.getBlockEntity(pos) instanceof R2Device d&&w.mayInteract(p,pos)){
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
    final NonNullList<ItemStack> stacks;
    private int energy,burn,progress,rate;
    private String job="",status="待机";
    private UUID link=UUID.randomUUID();
    private boolean formed;
    R2Device(BlockPos p,BlockState s){
        super(R2.TYPE.get(),p,s);
        stacks=NonNullList.withSize(switch(id()){case "modified_case","depot","vault"->45;default->9;},ItemStack.EMPTY);
    }
    @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(){return new net.minecraft.world.phys.AABB(worldPosition).inflate(1,2,1);}
    String id(){return ((Housing)getBlockState().getBlock()).id;}
    int tier(){return id().startsWith("energy")?id().charAt(6)-48:0;}
    boolean battery(){return id().startsWith("energy")&&id().endsWith("1");}
    boolean producer(){return id().equals("harvester")||id().equals("polar")||id().startsWith("energy")&&id().endsWith("0");}
    int capacity(){return battery()?BANK[tier()]:producer()?CAP[tier()]:160000;}
    static String le(int n){return java.math.BigDecimal.valueOf(n,3).stripTrailingZeros().toPlainString();}
    String reading(){return status+" · "+le(energy)+" / "+le(capacity())+" LE · "+le(rate)+" LE/t"+(progress>0?" · "+progress+" t":"");}
    @Override protected Component getDefaultName(){return getBlockState().getBlock().getName();}
    @Override protected AbstractContainerMenu createMenu(int i,Inventory inv){
        return stacks.size()==45?new ChestMenu(MenuType.GENERIC_9x5,i,inv,this,5):new ChestMenu(MenuType.GENERIC_9x1,i,inv,this,1);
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
        super.saveAdditional(t);ContainerHelper.saveAllItems(t,stacks);t.putInt("LE",energy);t.putInt("Fuel",burn);
        t.putInt("Work",progress);t.putString("Job",job);t.putUUID("Link",link);
    }
    @Override public void load(CompoundTag t){
        super.load(t);stacks.clear();ContainerHelper.loadAllItems(t,stacks);
        energy=Math.max(0,Math.min(capacity(),t.getInt("LE")));burn=Math.max(0,t.getInt("Fuel"));
        progress=t.getInt("Work");job=t.getString("Job");if(t.hasUUID("Link"))link=t.getUUID("Link");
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
    // All values are milli-LE. A fuel tick contributes exactly one milli-LE.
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
                    if(fuel.isEmpty())break;
                    int ticks=fuel.is(R2.item("freq"))&&id().equals("polar")?160000:ForgeHooks.getBurnTime(fuel,RecipeType.SMELTING);
                    if(ticks<200)break;
                    var remainder=fuel.getCraftingRemainingItem();
                    if(!remainder.isEmpty()&&fuel.getCount()>1)break;
                    fuel.shrink(1);if(fuel.isEmpty())setItem(0,remainder);burn=ticks;
                }
                int n=Math.min(limit-rate,burn);burn-=n;rate+=n;
            }
            status=rate>0?"跃迁放能":"首格放入燃烧值 ≥ 200 的燃料";
        }
        energy+=rate;if(rate>0)setChanged();
    }
    boolean activate(){
        if(!id().equals("energy31")||energy<BANK[3])return false;
        energy-=BANK[3];setChanged();return true;
    }
    boolean boost(){
        if(!id().equals("merge")||!formed||energy<2000)return false;
        energy-=2000;setChanged();return true;
    }
    void send(R2Device target){
        if(target.id().equals("depot")||target==this||target.producer()||target.id().equals("modified_case")||battery()&&target.battery())return;
        int n=Math.min(energy,target.capacity()-target.energy);
        if(n>0){energy-=n;target.energy+=n;setChanged();target.setChanged();}
    }
    void share(ServerLevel w){
        var network=ApertureManager.get(w);
        for(Direction side:Direction.values()){
            if(energy<=0)break;
            var q=worldPosition.relative(side);
            if(w.isLoaded(q)&&w.getBlockEntity(q) instanceof R2Device d)send(d);
            if(energy>=1000&&w.isLoaded(q)&&w.getBlockEntity(q) instanceof FoldEnergy.Bank bank&&!bank.frozen&&bank.owner!=null&&FoldEnergy.enabled(w)){
                int moved=bank.balance.accept(energy/1000);
                if(moved>0){energy-=moved*1000;bank.setChanged();setChanged();}
            }
            var a=network.at(new Surface(worldPosition,side));
            if(network.locked()||a==null||a.natural()||a.worm()||a.paused||!a.source||!network.ready(w,a))continue;
            var b=network.peer(a);
            if(b!=null&&!b.paused&&network.ready(w,b)&&w.getBlockEntity(b.wall.pos()) instanceof R2Device d)send(d);
        }
    }
    static final Set<R2Device> ACTIVE=Collections.newSetFromMap(new WeakHashMap<>());
    public static boolean protectedWorld(ServerLevel w){
        return ACTIVE.stream().anyMatch(d->d.level!=null&&!d.isRemoved()&&d.level.getServer()==w.getServer()&&d.level.isLoaded(d.worldPosition)&&d.formed);
    }
    boolean structure(ServerLevel w){
        if(id().startsWith("energy")||Set.of("harvester","depot","vault","merge").contains(id()))return true;
        for(Direction dir:Direction.Plane.HORIZONTAL){
            var at=worldPosition.relative(dir);
            if(!w.isLoaded(at)||!w.getBlockState(at).is(R2.IRON.get()))return false;
        }
        return true;
    }
    private record Work(String output,int ticks,int price,List<String> inputs){}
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
    boolean signal(ServerLevel w){
        for(Direction dir:Direction.Plane.HORIZONTAL)for(int i=1;i<=32;i++){
            BlockPos pos=worldPosition.relative(dir,i);
            if(!w.isLoaded(pos))break;
            if(w.getBlockEntity(pos) instanceof R2Device d&&d.id().equals("well")&&d.formed&&d.energy>=20){
                d.energy-=20;d.setChanged();
                if(w.getGameTime()%5==0)for(int j=1;j<i;j++){
                    var q=worldPosition.relative(dir,j);w.sendParticles(ParticleTypes.END_ROD,q.getX()+.5,q.getY()+1.45,q.getZ()+.5,1,0,0,0,0);}
                return true;
            }
        }
        return false;
    }
    void work(ServerLevel w){
        String k=id();
        if(k.equals("parallel")){
            StringBuilder key=new StringBuilder();boolean roomForOre=false;
            for(int i=0;i<4;i++){
                var v=getItem(i);
                if(v.isEmpty()){key.append("-;");continue;}
                if(v.hasTag()||!v.is(net.minecraftforge.common.Tags.Items.ORES)){status="前四格仅接受原矿";return;}
                key.append(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(v.getItem())).append(';');
                roomForOre|=room(i+5,v.getItem());
            }
            if(!roomForOre){
                if(key.toString().equals("-;-;-;-;")&&!job.isEmpty()){job="";progress=0;setChanged();}
                status="检查四臂样本与尾部产物槽";return;
            }
            String sample=key.toString();
            if(!sample.equals(job)){
                if(energy<100000){status="校准需要 100 LE";return;}
                energy-=100000;progress=0;job=sample;setChanged();
            }
            if(++progress>=1200){
                for(int i=0;i<4;i++){
                    var v=getItem(i);if(!v.isEmpty()&&room(i+5,v.getItem()))output(i+5,v.getItem());
                }
                progress=0;
            }
            status="原矿复制";setChanged();return;
        }
        Work recipe=WORK.get(k.startsWith("energy")?"basic":k);
        if(recipe==null){status="在线";return;}
        if(Set.of("logic","spectrum","anneal").contains(k)&&w.dimension()!=HollowGate.KEY){status="仅限折光空腔";return;}
        for(int i=0;i<recipe.inputs.size();i++)if(!getItem(i).is(R2.item(recipe.inputs.get(i)))){
            status="按顺序放入 "+String.join(" + ",recipe.inputs);return;
        }
        String extra=switch(k){case "grow"->"carrier";case "forge"->"base";case "kettle"->"guidebase";default->null;};
        var result=R2.item(recipe.output);
        if(!room(8,result)||extra!=null&&!room(7,R2.item(extra))){status="产物槽已满";return;}
        if(k.equals("anneal")&&!HollowGate.isAuthentic(w,getItem(1))){status="间隙物质缺少有效来源";return;}
        int price=k.startsWith("energy")?COST[tier()]:recipe.price;
        if(energy<price){status="缺能 · 已保留进度";return;}
        if(k.equals("spectrum")&&!signal(w)){status="缺少直线 32 格内的锁光井信号";return;}
        status="运行";rate=-price;energy-=price;
        if(++progress>=recipe.ticks){
            if(k.equals("anneal")&&!HollowGate.consume(w,getItem(1),UUID.randomUUID(),HollowGate.Use.ORBIT_HEART)){
                status="需要未使用的遗失碑间隙物质";progress=0;setChanged();return;
            }
            for(int i=0;i<recipe.inputs.size();i++)if(!k.equals("anneal")||i!=1)getItem(i).shrink(1);
            output(8,result);if(extra!=null)output(7,R2.item(extra));progress=0;
        }
        setChanged();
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
                if(!(be instanceof R2Device d)||d==this||!d.formed||d.isRemoved())continue;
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
        d.rate=0;
        d.formed=d.structure(w)&&!w.hasNeighborSignal(pos);
        if(!d.formed)d.status="检查四面隙铁块与红石信号";
        else if(d.producer()||d.battery()){
            if(d.producer())d.generate(w);else d.status="储能";
            if(d.energy>0)d.share(w);
        }else d.work(w);
        boolean active=d.formed&&(d.rate!=0||d.battery()&&d.energy>0||d.status.equals("原矿复制"));
        if(d.id().equals("abyss")){
            if(active){
                ACTIVE.add(d);
                if(w.getGameTime()%20==0&&d.getItem(1).is(Items.NETHER_STAR))d.absorb(w);
            }else ACTIVE.remove(d);
        }
        if(active!=s.getValue(BlockStateProperties.LIT))w.setBlock(pos,s.setValue(BlockStateProperties.LIT,active),2);
        if(active&&w.getGameTime()%8==0)w.sendParticles(ParticleTypes.END_ROD,pos.getX()+.5,pos.getY()+1.15,pos.getZ()+.5,2,.18,.06,.18,.01);
    }
}

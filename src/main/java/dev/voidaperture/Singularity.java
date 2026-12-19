package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import dev.voidaperture.projection.*;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import static dev.voidaperture.SingularityBlocks.*;
import static dev.voidaperture.SingularityShape.*;
import static dev.voidaperture.WarehouseBlocks.*;
import static dev.voidaperture.Gate.note;

/** One ledger per dimension; no block NBT can clone stock or a route. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID)
public final class Singularity extends SavedData {
    static final String NAME="void_aperture_singularity";
    static final Direction[] DIR={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};
    final Map<BlockPos,Station> cores=new HashMap<>(),claims=new HashMap<>();
    // Ephemeral index: do not expose or scan unrelated owners' stations for each dial.
    private final Map<UUID,Set<Station>> compassOwners=new HashMap<>();
    boolean locked;
    static boolean loaded(ServerLevel l,BlockPos pos){
        return l.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null;
    }
    static Singularity get(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(Singularity::load,()->{
            var d=new Singularity();
            var root=l.getServer().getWorldPath(LevelResource.ROOT);
            if(!Files.notExists(DimensionType.getStorageFolder(l.dimension(),root).resolve("data").resolve(NAME+".dat"))){
                d.locked=true;LogUtils.getLogger().error("Unreadable singularity ledger. Back up and restore data before continuing.");
            }
            return d;
        },NAME);
    }
    public static boolean isController(net.minecraft.world.level.block.state.BlockState state){return state.is(SingularityBlocks.CORE.get());}
    public static boolean claimed(ServerLevel l,BlockPos p){
        var d=get(l);return d.locked||d.claims.containsKey(p);
    }
    static boolean plain(ItemStack s){return !s.isEmpty()&&!s.hasTag()&&!ProjectionRules.isVirtual(s)&&!HollowGate.isExclusive(s);}
    static boolean sample(ItemStack s){
        if(!plain(s))return false;
        var i=s.getItem();
        return i==Items.IRON_INGOT||i==Items.COPPER_INGOT||i==Items.COAL||i==Items.STONE
                ||i==VoidAperture.ASSIMILATED.get()||i==VoidAperture.STABLE.get();
    }
    /** No callback or inventory auto-insert between preflight, claim and delivery. */
    public static boolean assemble(ServerPlayer p,ProjectionPlan plan){
        var proof=plan.receipt();
        if(proof==null||!plan.owner.equals(p.getUUID())||!p.serverLevel().getServer().isSameThread()
                ||ProjectionBridge.open(p,new BlockPos(plan.origin.x(),plan.origin.y(),plan.origin.z()))!=plan)return false;
        var inv=p.getInventory();int slot=inv.getFreeSlot();if(slot<0)return false;
        int[] debit=new int[inv.items.size()];var costs=new java.util.HashMap<Item,Integer>();
        costs.put(PART.get(),6);costs.put(Items.CRYING_OBSIDIAN,2);
        if(FoldWorldProfile.industry(p.serverLevel())){
            costs.put(Industry.item("reinforced_chassis"),1);costs.put(Industry.item("phase_alloy_plate"),4);
            costs.put(Industry.item("gravity_coil"),2);
        }
        for(int i=0;i<debit.length;i++){
            var s=inv.items.get(i);
            if(!plain(s))continue;
            int need=costs.getOrDefault(s.getItem(),0);
            if(need>0){debit[i]=Math.min(need,s.getCount());costs.put(s.getItem(),need-debit[i]);}
        }
        var output=new ItemStack(KIT.get());
        if(costs.values().stream().anyMatch(n->n!=0)||!plain(output)||!inv.items.get(slot).isEmpty()||!plan.assemble(p.getUUID(),proof))return false;
        for(int i=0;i<debit.length;i++)if(debit[i]>0)inv.items.get(i).shrink(debit[i]);
        inv.setItem(slot,output);inv.setChanged();return true;
    }

    static final class Station {
        final BlockPos pos;
        final Direction front;
        final UUID owner,id;
        final Line line=new Line();
        final List<Cell> layout;
        final Map<BlockPos,Cell> cells=new LinkedHashMap<>();
        BlockPos mouth,left,right;
        boolean formed,live;
        int goal;
        long revision;
        Item specimen;
        Phase phase=Phase.IDLE;
        Station(BlockPos pos,Direction front,UUID owner,UUID id){
            this.pos=pos.immutable();this.front=front;this.owner=owner;this.id=id;
            int facing=Arrays.asList(DIR).indexOf(front);
            if(facing<0)throw new IllegalArgumentException("invalid facing");
            layout=rotated(facing);
            for(var c:layout){
                BlockPos p=at(c);cells.put(p,c);
                if(c.center())mouth=p;
                if(c.type()=='I')left=p;
                if(c.type()=='O')right=p;
            }
        }
        BlockPos at(Cell c){return pos.offset(c.x(),c.y(),c.z());}
        boolean stable(){return goal>0&&line.stable(goal);}
        boolean empty(){return specimen==null&&line.count==0;}
        ItemStack stack(int n){return n<=0||specimen==null?ItemStack.EMPTY:new ItemStack(specimen,n);}
        CompoundTag save(){
            CompoundTag t=new CompoundTag();t.putUUID("ID",id);t.putUUID("Owner",owner);t.putLong("Core",pos.asLong());
            t.putString("Front",front.name());t.putBoolean("Formed",formed);t.putString("Mode",phase.name());
            t.putInt("Goal",goal);t.putInt("Elapsed",line.elapsed);t.putInt("Progress",line.progress);t.putInt("Stock",line.count);
            if(specimen!=null)t.putString("Specimen",Objects.requireNonNull(ForgeRegistries.ITEMS.getKey(specimen)).toString());
            return t;
        }
        static Station read(CompoundTag t){
            for(String k:List.of("Front","Mode"))if(!t.contains(k,Tag.TAG_STRING))throw new IllegalArgumentException(k);
            for(String k:List.of("Goal","Elapsed","Progress","Stock"))if(!t.contains(k,Tag.TAG_INT))throw new IllegalArgumentException(k);
            if(!t.contains("Core",Tag.TAG_LONG)||!t.contains("Formed",Tag.TAG_BYTE))throw new IllegalArgumentException("invalid station");
            var a=new Station(BlockPos.of(t.getLong("Core")),Direction.valueOf(t.getString("Front")),t.getUUID("Owner"),t.getUUID("ID"));
            a.formed=t.getBoolean("Formed");a.phase=Phase.valueOf(t.getString("Mode"));a.goal=t.getInt("Goal");
            a.line.elapsed=t.getInt("Elapsed");a.line.progress=t.getInt("Progress");a.line.count=t.getInt("Stock");
            if(t.contains("Specimen")){
                a.specimen=ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(t.getString("Specimen")));
                if(a.specimen==null||!sample(a.stack(1)))throw new IllegalArgumentException("invalid sample");
            }
            if(a.goal<0||a.goal>72000||a.line.elapsed<0||a.line.elapsed>a.goal||a.line.progress<0||a.line.progress>=72000
                    ||a.line.count<0||a.line.count>576||a.specimen==null&&(a.line.count>0||a.line.progress>0)
                    ||!a.formed&&a.phase!=Phase.IDLE||a.formed&&a.goal==0||a.phase==Phase.GATE&&!a.empty()
                    ||(a.phase==Phase.GATE||a.phase==Phase.WHITE||!a.empty())&&!a.stable())
                throw new IllegalArgumentException("invalid singularity state");
            return a;
        }
    }
    static Singularity load(CompoundTag tag){
        var d=new Singularity();
        try{
            if(tag.getInt("Version")!=1||!(tag.get("Cores") instanceof ListTag items)
                    ||!items.isEmpty()&&items.getElementType()!=Tag.TAG_COMPOUND)throw new IllegalArgumentException("bad collection");
            Set<UUID> ids=new HashSet<>();
            for(Tag t:items){
                var a=Station.read((CompoundTag)t);
                if(!ids.add(a.id)||d.cores.put(a.pos,a)!=null)throw new IllegalArgumentException("duplicate core");
                d.indexCompass(a);
                if(a.formed)for(var p:a.cells.keySet())if(d.claims.put(p,a)!=null)throw new IllegalArgumentException("duplicate cell");
            }
        }catch(RuntimeException e){d.locked=true;LogUtils.getLogger().error("Invalid singularity ledger; no further updates",e);}
        return d;
    }
    @Override public boolean isDirty(){return !locked&&super.isDirty();}
    @Override public CompoundTag save(CompoundTag t){
        if(locked)throw new IllegalStateException("locked");
        t.putInt("Version",1);ListTag list=new ListTag();for(var a:cores.values())list.add(a.save());t.put("Cores",list);return t;
    }
    boolean warpForm(ServerLevel l,BlockPos core,ServerPlayer p){
        var a=cores.get(core);
        if(locked||a==null||!a.owner.equals(p.getUUID())||inspect(l,a,p)!=null)return false;
        if(a.goal==0)a.goal=DURATION.get();
        for(var cell:a.cells.keySet())claims.put(cell,a);
        a.live=true;a.formed=true;change(l,a,a.stable()?Phase.IDLE:Phase.CALCULATING);
        return true;
    }
    boolean warpIdle(BlockPos core,UUID owner){
        var a=cores.get(core);
        return !locked&&a!=null&&owner.equals(a.owner)&&a.empty()&&a.phase==Phase.IDLE;
    }
    void placed(ServerLevel l,BlockPos p,Direction f,ServerPlayer who){
        if(locked||cores.containsKey(p)||claims.containsKey(p)||!HollowGate.permitsMachine(l,p))return;
        var a=new Station(p,f,who.getUUID(),UUID.randomUUID());
        cores.put(a.pos,a);indexCompass(a);setDirty();
    }
    private void indexCompass(Station a){compassOwners.computeIfAbsent(a.owner,x->new HashSet<>()).add(a);}
    private void forgetCompass(Station a){
        var stations=compassOwners.get(a.owner);
        if(stations!=null&&stations.remove(a)&&stations.isEmpty())compassOwners.remove(a.owner);
    }
    private record Fault(BlockPos pos,String reason,boolean sleeping){}
    private Fault inspect(ServerLevel l,Station a,ServerPlayer builder){
        var domain=ApertureManager.get(l);
        if(locked||domain.locked()||!HollowGate.permitsMachine(l,a.pos))return new Fault(a.pos,"当前维度或存档已锁定",true);
        for(var p:a.cells.keySet())if(!loaded(l,p))return new Fault(p,"等待区块载入",true);
        for(var e:a.cells.entrySet()){
            BlockPos p=e.getKey();var c=e.getValue();
            if(l.isOutsideBuildHeight(p)||!l.getWorldBorder().isWithinBounds(p))return new Fault(p,"超出建造范围",false);
            if(builder!=null&&!l.mayInteract(builder,p))return new Fault(p,"无建造权限",false);
            if(claims.get(p)!=null&&claims.get(p)!=a||domain.warehouse.station(p)!=null||domain.relay.station(p)!=null||CriticalRing.claimed(l,p)||OrbitMachine.claimed(l,p))
                return new Fault(p,"结构冲突",false);
            var state=l.getBlockState(p);
            String error=switch(c.type()){
                case 'F' -> state.is(FRAME.get())?null:"缺少实相框架";
                case 'I','O' -> state.is(PORT.get())&&l.getBlockEntity(p) instanceof WarehousePort?null:"缺少实相端口";
                case 'C' -> state.is(CORE.get())&&state.getValue(FACING)==a.front?null:"核心或朝向已改变";
                case 'L' -> state.is(LENS.get())&&state.getValue(FACING)==DIR[c.facing()]?null:"缺少朝内聚焦镜";
                case '+' -> state.isAir()&&state.getFluidState().isEmpty()?null:"五格光路必须净空";
                default -> "未知部件";
            };
            if(error!=null)return new Fault(p,error,false);
        }
        return null;
    }
    boolean ready(ServerLevel l,Station a){
        if(a==null||locked||!a.formed||cores.get(a.pos)!=a||!a.live||inspect(l,a,null)!=null)return false;
        for(var p:a.cells.keySet())if(!l.isPositionEntityTicking(p))return false;
        return true;
    }
    private void resetPorts(ServerLevel l,Station a){
        a.revision++;
        for(var p:List.of(a.left,a.right))if(loaded(l,p)&&l.getBlockEntity(p) instanceof WarehousePort port)port.singularity.invalidate();
    }
    private void display(ServerLevel l,Station a){
        if(loaded(l,a.pos)){
            var s=l.getBlockState(a.pos);
            Phase mode=a.live?a.phase:Phase.IDLE;
            if(s.is(CORE.get())&&s.getValue(PHASE)!=mode)l.setBlock(a.pos,s.setValue(PHASE,mode),Block.UPDATE_CLIENTS);
        }
        for(var p:List.of(a.left,a.right)){
            if(!loaded(l,p)||claims.get(p)!=null&&claims.get(p)!=a)continue;
            var s=l.getBlockState(p);if(!s.is(PORT.get()))continue;
            var external=ApertureManager.get(l);
            if(external.warehouse.station(p)!=null||external.relay.station(p)!=null)continue;
            boolean input=a.left.equals(p);
            var role=a.live&&a.phase==Phase.WHITE?(input?Role.RELAY_INPUT:Role.RELAY_OUTPUT):Role.UNBOUND;
            var next=s.setValue(ROLE,role);
            if(role!=Role.UNBOUND)next=next.setValue(FACING,DIR[a.cells.get(p).facing()]);
            if(s!=next)l.setBlock(p,next,Block.UPDATE_CLIENTS);
        }
    }
    private void change(ServerLevel l,Station a,Phase phase){
        a.phase=phase;
        resetPorts(l,a);setDirty();display(l,a);
    }
    private void suspend(ServerLevel l,Station a,boolean broken){
        if(!a.live&&!broken)return;
        a.live=false;
        if(broken){
            a.formed=false;
            for(var p:a.cells.keySet())claims.remove(p,a);
            a.phase=Phase.IDLE;
        }
        resetPorts(l,a);setDirty();display(l,a);
    }
    static void removed(ServerLevel l,BlockPos p){
        var d=get(l);if(d.locked)return;
        var a=d.claims.get(p);if(a!=null)d.suspend(l,a,true);
        var c=d.cores.get(p);
        if(c!=null&&c.empty()){d.cores.remove(p);d.forgetCompass(c);d.setDirty();}
    }
    private void collect(ServerPlayer p,Station a){
        if(a.specimen==null){note(p,"没有可领取的样本或库存");return;}
        if(a.line.count>0){
            int n=a.line.extract(0,64,false);p.setItemInHand(InteractionHand.MAIN_HAND,a.stack(n));note(p,"已取出 "+n+" 个普通产物。");
        }else{
            a.line.stop();p.setItemInHand(InteractionHand.MAIN_HAND,a.stack(1));a.specimen=null;
            note(p,"原样本已归还，切换模式前不保留未完成周期。");
        }
        setDirty();
    }
    private boolean canUsePanel(ServerPlayer p,ServerLevel l,Station a){
        return a!=null && !locked && p.level()==l && l.getServer().isSameThread()
                && a.owner.equals(p.getUUID()) && p.mayBuild() && p.isAlive() && !p.isSpectator()
                && p.distanceToSqr(Vec3.atCenterOf(a.pos))<=36 && loaded(l,a.pos)
                && l.mayInteract(p,a.pos) && l.getBlockState(a.pos).is(CORE.get())
                && l.getBlockState(a.pos).getValue(FACING)==a.front;
    }
    void openPanel(ServerPlayer p,BlockPos pos){
        var l=p.serverLevel();var a=cores.get(pos);
        if(!canUsePanel(p,l,a)){note(p,"仅核心所有者可在近处操作");return;}
        p.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id,inv,viewer)->new SingularityMenu(id,inv,this,l,a),
                net.minecraft.network.chat.Component.translatable("screen.void_aperture.singularity.title")));
    }
    boolean panelValid(ServerPlayer p,ServerLevel l,Station a){
        // The instance check prevents a menu for a removed/rebuilt core from controlling its replacement.
        return a!=null && cores.get(a.pos)==a && canUsePanel(p,l,a);
    }
    BuildPrinter.Blueprint printPlan(ServerLevel l, ServerPlayer p, Station a){
        if(!BuildPrinter.AVAILABLE||!panelValid(p,l,a)||p.isCreative()||a.formed)return null;
        return constructionPlan(l,a,false);
    }
    BuildPrinter.Blueprint layerPlan(ServerLevel l,ServerPlayer p,Station a){
        return panelValid(p,l,a)?constructionPlan(l,a,true):null;
    }
    private BuildPrinter.Blueprint constructionPlan(ServerLevel l,Station a,boolean readOnly){
        var cells=new ArrayList<BuildPrinter.Cell>();
        for(var c:a.layout){
            var at=a.at(c);
            var port=PORT.get().defaultBlockState().setValue(FACING,DIR[c.facing()]);
            switch(c.type()){
                case 'C' -> cells.add(BuildPrinter.Cell.existing(at, st->st.is(CORE.get())&&st.getValue(FACING)==a.front));
                case 'F' -> cells.add(BuildPrinter.Cell.place(at,FRAME.get().defaultBlockState(),st->st.is(FRAME.get())));
                case 'I','O' -> cells.add(BuildPrinter.Cell.place(at,port,st->st.is(PORT.get())&&l.getBlockEntity(at) instanceof WarehousePort));
                case 'L' -> cells.add(BuildPrinter.Cell.place(at,LENS.get().defaultBlockState().setValue(FACING,DIR[c.facing()])));
                case '+' -> cells.add(BuildPrinter.Cell.clear(at));
                default -> throw new IllegalStateException("Unknown singularity cell");
            }
        }
        return new BuildPrinter.Blueprint(BuildPrinter.Kind.SINGULARITY,1,l,a.pos,a.owner,
            (actor,at)->(readOnly||!actor.isCreative()&&!a.formed)&&panelValid(actor,l,a),cells,
            at->readOnly?ProjectionClaims.blockedExceptOwnSingularity(l,at,claims.get(at)==a):ProjectionClaims.blocked(l,at));
    }
    record PanelView(int phase,int flags,int count,int elapsed,int goal,int period,int progress,int specimen,
                     int faultCode,BlockPos core,BlockPos fault){}
    PanelView panelView(ServerPlayer p,ServerLevel l,Station a){
        if(!panelValid(p,l,a))return null;
        var f=inspect(l,a,p);
        int fault=0;
        if(f!=null){
            fault=switch(f.reason()){
                case "当前维度或存档已锁定" -> 1;
                case "等待区块载入" -> 2;
                case "超出建造范围" -> 3;
                case "无建造权限" -> 4;
                case "结构冲突" -> 5;
                case "缺少实相框架" -> 6;
                case "缺少实相端口" -> 7;
                case "核心或朝向已改变" -> 8;
                case "缺少朝内聚焦镜" -> 9;
                case "五格光路必须净空" -> 10;
                default -> 11;
            };
        }
        boolean valid=f==null;
        boolean ready=valid && a.formed && a.live && a.cells.keySet().stream().allMatch(l::isPositionEntityTicking);
        if(valid && a.formed && !ready)fault=12;
        int flags=(a.formed?1:0)|(ready?2:0)|(a.stable()?4:0)|(ENTRY.get()?8:0)|(PRODUCTION.get()?16:0)
                |(p.getMainHandItem().isEmpty()?32:0)
                |(sample(p.getOffhandItem()) && a.specimen==null?64:0);
        if(a.phase==Phase.WHITE && ready && a.specimen!=null && a.line.count<576 &&
                (FoldEnergy.enabled(l)?FoldEnergy.availableAt(l,a.pos,a.owner)<whiteCost(a):FoldWorldProfile.forbidUnmetered(l)))
            flags|=SingularityMenu.ENERGY_WAIT;
        return new PanelView(a.phase.ordinal(),flags,a.line.count,a.line.elapsed,a.goal,PERIOD.get(),a.line.progress,
                a.specimen==null?0:Item.getId(a.specimen),fault,a.pos,f==null?a.pos:f.pos());
    }
    boolean panelAction(ServerPlayer p,ServerLevel l,Station a,int action){
        if(!panelValid(p,l,a)||!p.getMainHandItem().isEmpty())return false;
        // Preflight loaded cells, reciprocal structure claims and build permissions for all mode mutations.
        if(action==SingularityMenu.FORM){
            if(a.formed || BuildPrinter.activeAt(l,a.pos) || inspect(l,a,p)!=null)return false;
            if(a.goal==0)a.goal=DURATION.get();
            for(var cell:a.cells.keySet())claims.put(cell,a);
            a.live=true;a.formed=true;
            change(l,a,a.stable()?Phase.IDLE:Phase.CALCULATING);return true;
        }
        if(action==SingularityMenu.PAUSE && (a.phase==Phase.GATE||a.phase==Phase.WHITE)){
            a.line.stop();change(l,a,Phase.IDLE);return true;
        }
        if(action==SingularityMenu.COLLECT && (a.phase==Phase.IDLE||a.phase==Phase.WHITE)
                && (a.line.count>0||a.phase==Phase.IDLE&&a.specimen!=null)){
            collect(p,a);return true;
        }
        if(inspect(l,a,p)!=null||!ready(l,a)||!a.stable())return false;
        if(action==SingularityMenu.GATE && ENTRY.get() && a.phase==Phase.IDLE && a.empty()){
            change(l,a,Phase.GATE);
            note(p,"入口开放；关闭面板后，在核心非正面空手右击确认，再步入镜心。");return true;
        }
        if(action==SingularityMenu.WHITE && PRODUCTION.get() && a.phase==Phase.IDLE){
            change(l,a,Phase.WHITE);return true;
        }
        if(action==SingularityMenu.SAMPLE && PRODUCTION.get() && a.phase==Phase.WHITE && a.specimen==null){
            var hand=p.getOffhandItem();
            if(!sample(hand))return false;
            a.specimen=hand.getItem();hand.shrink(1);p.getInventory().setChanged();setDirty();return true;
        }
        return false;
    }

    void use(ServerPlayer p,BlockPos pos){
        var l=p.serverLevel();var a=cores.get(pos);boolean shift=p.isShiftKeyDown();
        if(locked||a==null||!a.owner.equals(p.getUUID())||!p.mayBuild()||p.isSpectator()||!p.isAlive()
                ||p.distanceToSqr(Vec3.atCenterOf(pos))>36||!l.mayInteract(p,pos)||!loaded(l,pos)){
            note(p,"仅核心所有者可在近处操作");return;
        }
        var hand=p.getMainHandItem();
        if(shift&&hand.isEmpty()&&a.phase==Phase.IDLE&&!a.empty()){collect(p,a);return;}
        if(!a.formed){
            if(BuildPrinter.activeAt(l,a.pos)){note(p,"请先完成或取消施工。");return;}
            var problem=inspect(l,a,p);
            if(problem!=null){note(p,problem.reason()+" · "+problem.pos().toShortString());return;}
            if(a.goal==0)a.goal=DURATION.get();
            for(var cell:a.cells.keySet())claims.put(cell,a);
            a.live=true;a.formed=true;
            change(l,a,a.stable()?Phase.IDLE:Phase.CALCULATING);
            note(p,"已核验 48 个实体及 5 格净空 · "+(a.stable()?"已恢复，空手开门或持普通样本生产。":"演算 "+a.line.elapsed+"/"+a.goal));return;
        }
        if(!ready(l,a)){note(p,"请检查光路、镜片与已加载区块");return;}
        if(a.phase==Phase.CALCULATING){note(p,"演算 "+a.line.elapsed+"/"+a.goal+"，完成后空手开门或持真实样本生产");return;}
        if(shift&&hand.isEmpty()&&a.phase!=Phase.IDLE){
            a.line.stop();change(l,a,Phase.IDLE);note(p,"已停机。潜行空手领取产物，再领回原样本。");return;
        }
        if(a.phase==Phase.GATE){
            if(!hand.isEmpty()){note(p,"潜行空手关闭入口，方可切换生产");return;}
            var result=HollowGate.confirm(p,a.id,a.mouth,p.blockPosition());
            note(p,result==HollowGate.Result.ARMED?"入口已确认 · 10 秒内走进镜心；返回碑可撤离。":"确认失败 "+result+"，请站在安全地面并留足头顶空间。");return;
        }
        if(a.phase==Phase.WHITE){
            if(!hand.isEmpty()&&a.specimen==null&&sample(hand)){
                a.specimen=hand.getItem();hand.shrink(1);setDirty();note(p,"锁定 1 件真实样本");return;
            }
            if(hand.isEmpty()&&a.line.count>0){collect(p,a);return;}
            note(p,"白洞 · 产物 "+a.line.count+"/576 · "+(a.specimen==null?"左口等候样本":"潜行空手可暂停"));return;
        }
        if(!a.empty()&&hand.isEmpty()&&!shift){note(p,"潜行空手先取净样本和库存，或持相同样本续产。");return;}
        if(hand.isEmpty()&&!shift){
            if(!ENTRY.get()){note(p,"服务端已关闭入口");return;}
            change(l,a,Phase.GATE);note(p,"入口通往折隙维度。站稳后再次空手右击确认，或潜行空手关闭。");return;
        }
        if(!PRODUCTION.get()||!hand.isEmpty()&&(!sample(hand)||a.specimen!=null&&a.specimen!=hand.getItem())){
            note(p,"仅支持普通铁锭、铜锭、煤、石头、稳定或同化碎片；禁用映像和探索专属物。");return;
        }
        if(a.specimen==null&&!hand.isEmpty()){a.specimen=hand.getItem();hand.shrink(1);}
        change(l,a,Phase.WHITE);
        note(p,"白洞启动 · 左口锁样，右口出货，每 "+PERIOD.get()+" 个有效刻产 1 件。");
    }
    static boolean permits(ServerLevel l,UUID id,BlockPos mouth,UUID player,boolean returning){
        var data=get(l);var a=data.claims.get(mouth);
        return a!=null&&a.mouth.equals(mouth)&&a.owner.equals(player)&&a.id.equals(id)&&a.stable()
                &&(returning||a.phase==Phase.GATE&&ENTRY.get())&&data.ready(l,a);
    }
    /** Nearest real owner-accessible open mouth in this dimension. Never creates chunk tickets. */
    static Vec3 compassTarget(ServerPlayer p,Vec3 origin){
        ServerLevel l=p.serverLevel();var data=get(l);
        if(data.locked||!ENTRY.get()||p.isSpectator()||!p.isAlive()||!l.getServer().isSameThread())return null;
        Station best=null;double bestDistance=Double.POSITIVE_INFINITY;
        for(var candidate:data.compassOwners.getOrDefault(p.getUUID(),Set.of())){
            if(candidate.phase!=Phase.GATE
                    ||!candidate.stable()||!candidate.live||!candidate.formed)continue;
            var target=Vec3.atCenterOf(candidate.mouth);
            double distance=origin.distanceToSqr(target);
            if(!CompassMath.nearer(distance,best==null?-1:candidate.mouth.compareTo(best.mouth),bestDistance))continue;
            if(!data.ready(l,candidate) || !l.mayInteract(p,candidate.mouth))continue;
            best=candidate;bestDistance=distance;
        }
        return best==null?null:Vec3.atCenterOf(best.mouth);
    }
    @SubscribeEvent public static void denyBreak(BlockEvent.BreakEvent event){
        if(!(event.getLevel() instanceof ServerLevel l)||!event.getState().is(CORE.get()))return;
        var d=get(l);var a=d.cores.get(event.getPos());
        if(d.locked||a==null||!a.owner.equals(event.getPlayer().getUUID())||!a.empty()||a.phase!=Phase.IDLE){
            event.setCanceled(true);if(event.getPlayer() instanceof ServerPlayer p)note(p,"请先停机，领取全部产出与样本，再由所有者拆机。");
        }
    }
    @SubscribeEvent public static void guardClearance(BlockEvent.EntityPlaceEvent e){
        if(!(e.getLevel() instanceof ServerLevel l))return;
        var d=get(l);var a=d.claims.get(e.getPos());
        if(a!=null&&a.cells.get(e.getPos()).type()=='+')e.setCanceled(true);
    }
    private static int whiteCost(Station a){
        var id=ForgeRegistries.ITEMS.getKey(a.specimen);
        return FoldWhiteWork.cost(id==null?null:id.toString());
    }
    private static boolean whiteWork(ServerLevel l,Station a,int period){
        if(!FoldEnergy.enabled(l))return !FoldWorldProfile.forbidUnmetered(l)&&a.line.produce(period);
        return FoldWhiteWork.advance(a.line,period,whiteCost(a),FoldEnergy.availableAt(l,a.pos,a.owner),
                (fee,step)->FoldEnergy.tryWork(l,a.pos,a.owner,fee,step));
    }
    private void advance(ServerLevel l){
        if(locked)return;
        for(var a:List.copyOf(cores.values())){
            if(!a.formed)continue;
            var trouble=inspect(l,a,null);
            if(trouble!=null){suspend(l,a,!trouble.sleeping());continue;}
            boolean eligible=true;
            for(var p:a.cells.keySet())if(!l.isPositionEntityTicking(p)){eligible=false;break;}
            if(!eligible){suspend(l,a,false);continue;}
            if(!a.live){a.live=true;resetPorts(l,a);display(l,a);}
            boolean whiteStep=false;
            if(a.phase==Phase.CALCULATING){
                if(a.line.calculate(a.goal))setDirty();
                if(a.stable()){
                    change(l,a,Phase.IDLE);
                    if(l.getPlayerByUUID(a.owner) instanceof ServerPlayer p)note(p,"演算完成。空手开门，持真实普通样本生产，潜行空手启用左口。");
                }
            }else if(a.phase==Phase.WHITE){
                if(!PRODUCTION.get()||a.specimen!=null&&!sample(a.stack(1))){change(l,a,Phase.IDLE);continue;}
                whiteStep=a.specimen!=null&&whiteWork(l,a,PERIOD.get());
                if(whiteStep)setDirty();
            }else if(a.phase==Phase.GATE&&!ENTRY.get()){change(l,a,Phase.IDLE);continue;}
            if((a.phase==Phase.CALCULATING || a.phase==Phase.WHITE && (!FoldEnergy.enabled(l)&&!FoldWorldProfile.forbidUnmetered(l) || whiteStep))
                    && l.getGameTime()%5==0)
                l.sendParticles(a.phase==Phase.WHITE?ParticleTypes.END_ROD:ParticleTypes.PORTAL,
                    a.mouth.getX()+.5,a.mouth.getY()+.5,a.mouth.getZ()+.5,10,.35,.35,.35,.025);
        }
    }
    @SubscribeEvent public static void update(TickEvent.LevelTickEvent e){
        if(e.phase==TickEvent.Phase.END&&e.level instanceof ServerLevel l)get(l).advance(l);
    }
}

package dev.voidaperture.orbitprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.registries.ForgeRegistries;
import static dev.voidaperture.orbitprint.Blueprint.*;

/** The server is the sole authority for inventory, membership and formation. */
public final class Printer extends BlockEntity {
    enum Phase { IDLE, PREVIEW, PRINTING, PAUSED, FORMED }
    Phase phase=Phase.IDLE;
    final BitSet built=new BitSet(SIZE),manual=new BitSet(SIZE);
    int turns;
    String heading(){return switch(turns){case 1->"东";case 2->"南";case 3->"西";default->"北";};}
    boolean controls(Player p){return p.mayBuild()&&level.mayInteract(p,worldPosition)&&!p.isSpectator();}
    UUID station=UUID.randomUUID();
    private UUID owner;
    BlockPos warpLink;
    long recoveryUntil;
    UUID confirming,operator;
    // Volunteering is scoped to this print and this connected player instance.
    private ServerPlayer standby;
    boolean eligible(Player p){
        return p instanceof ServerPlayer sp&&(!freePrinting||sp.isCreative())
            &&mayUse(sp,sp.isCreative()?GameType.CREATIVE:GameType.SURVIVAL)&&!sp.isRemoved()
            &&sp.serverLevel().getServer().getPlayerList().getPlayer(sp.getUUID())==sp;
    }
    int standbyState(Player p){
        if(phase!=Phase.PRINTING||isWarp()||p.getUUID().equals(operator)||!eligible(p))return 0;
        return standby==p?2:standby==null?1:0;
    }
    boolean volunteer(ServerPlayer p){
        int state=standbyState(p);
        if(state==0)return false;
        if(state==1&&!freePrinting&&!enough(needed(),count(p))){tell(p,"接班需要备齐剩余材料");return false;}
        standby=state==1?p:null;
        tell(p,standby==null?"已取消接班":"已登记，原施工者离开后自动接班。离开 32 格范围即取消。");
        return true;
    }
    private void nearby(String msg){
        if(level instanceof ServerLevel w)for(var player:w.players())
            if(player.isAlive()&&controls(player)&&worldPosition.distToCenterSqr(player.position())<=1024)
                tell(player,worldPosition.toShortString()+" · "+msg);
    }
    private boolean warpVisual;
    public boolean isWarp(){return warpLink!=null||warpVisual;}
    void beginWarp(Player owner,int facing,BlockPos link){
        turns=facing;warpLink=link==null?null:link.immutable();claim(owner);
    }
    void finishWarp(){
        built.set(0,required());phase=Phase.FORMED;checked=true;formedAt=level.getGameTime();
        nextCheck=formedAt+40;sync();
    }
    private int warpRefreshTicks;
    void scheduleWarpRefresh(){warpRefreshTicks=3;}

    // Replay only committed cells, grouped by section, to players tracking that chunk.
    // Read the live section so a later block change can never be undone by this refresh.
    private void refreshWarp(ServerLevel w){
        var sections=new HashMap<SectionPos,it.unimi.dsi.fastutil.shorts.ShortSet>();
        for(int i=-1;i<total();i++){
            var at=i<0?worldPosition:target(i);
            if(!w.hasChunkAt(at)||i>=0&&!ours(i))continue;
            sections.computeIfAbsent(SectionPos.of(at),k->new it.unimi.dsi.fastutil.shorts.ShortOpenHashSet())
                .add(SectionPos.sectionRelativePos(at));
        }
        var source=w.getChunkSource();
        sections.forEach((key,cells)->{
            var chunk=source.getChunkNow(key.x(),key.z());
            if(chunk==null)return;
            var viewers=source.chunkMap.getPlayers(chunk.getPos(),false);
            if(viewers.isEmpty())return;
            var section=chunk.getSection(w.getSectionIndexFromSectionY(key.y()));
            var packet=new net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket(key,cells,section);
            for(var viewer:viewers)viewer.connection.send(packet);
        });
        var data=getUpdatePacket();
        for(var viewer:source.chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(worldPosition),false))
            viewer.connection.send(data);
    }

    static final Set<Printer> CLIENT_PRINTERS=Collections.newSetFromMap(new WeakHashMap<>());
    PrismPlan prism=PrismPlan.TRIO;
    int required(){return prism!=null?prism.count():SIZE;}
    static Material ingredient(int slot,PrismPlan prism){return prism!=null?prism.ingredient(slot):PLAN.get(slot).material();}
    int[] needed(){
        if(prism==null)return remaining(built);
        int[] result=new int[Material.values().length];
        for(int i=built.nextClearBit(0);i<required();i=built.nextClearBit(i+1))result[ingredient(i,prism).ordinal()]++;
        return result;
    }
    int total(){return prism!=null?prism.count():TOTAL;}
    TripodLight.Field lightField;
    int visualRefresh,visualMode;
    public void setVisualMode(int mode){
        if(prism==null||visualMode==mode)return;
        visualMode=mode;
        if(mode==0&&lightField!=null&&level instanceof ServerLevel w)lightField.clear(w);
        level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    @Override public void onLoad(){
        super.onLoad();
        if(level instanceof ServerLevel)HandBuild.loaded.add(this);
        if(level!=null&&level.isClientSide){
            CLIENT_PRINTERS.add(this);Member.dirty.add(net.minecraft.core.SectionPos.of(worldPosition));
            if(phase==Phase.FORMED)visualRefresh=2;
        }
    }
    @Override public void setRemoved(){
        if(level instanceof ServerLevel)HandBuild.loaded.remove(this);
        if(level!=null&&level.isClientSide&&CLIENT_PRINTERS.remove(this))Member.dirty.add(net.minecraft.core.SectionPos.of(worldPosition));
        super.setRemoved();
    }
    @Override public void onChunkUnloaded(){
        if(level!=null&&level.isClientSide&&CLIENT_PRINTERS.remove(this))Member.dirty.add(net.minecraft.core.SectionPos.of(worldPosition));
        super.onChunkUnloaded();
    }
    void warpRemoval(boolean active){dismantling=active;}
    private boolean warpActive(ServerLevel world){
        if(!isWarp())return true;
        var e=WarpBook.get(world).at(worldPosition);
        return e!=null&&e.stationPos.equals(warpLink)&&!e.interrupted&&e.owns(this);
    }
    UUID productionOwner(){return owner;}
    public BlockPos corePosition(){return getBlockPos();}
    long formedAt;
    private long nextCheck;
    private boolean checked;
    private boolean migrateConsole, freePrinting, dismantling;
    Printer(BlockPos pos,BlockState state){super(OrbitPrint.printerType,pos,state);}
    @Override public boolean onlyOpCanSetNbt(){return true;}
    @Override public AABB getRenderBoundingBox(){return new AABB(worldPosition).inflate(32,124,32);}
    // Old stations without Turns keep their north-facing coordinates.
    static BlockPos offset(BlockPos origin,int turns,int x,int y,int z){
        return origin.offset(rotatedX(turns,x,z),y,rotatedZ(turns,x,z));
    }
    static BlockPos target(BlockPos origin,int index,int turns,PrismPlan prism){
        if(prism!=null){
            var v=prism.get(index);
            return offset(origin,turns,v.x(),v.y(),v.z()-14);
        }
        if(index>=SIZE){
            var v=VOLUME.get(index-SIZE);return offset(origin,turns,v.x(),v.y(),v.z()-14);
        }
        Cell c=PLAN.get(index);return offset(origin,turns,c.x(),c.y(),c.z()-14);
    }
    BlockPos target(int index){return target(worldPosition,index,turns,prism);}
    public BlockPos outputPosition(Direction face){return center().relative(face,14).above(2);}
    BlockPos center(){return offset(worldPosition,turns,0,0,-14);}
    static Item item(Material m){
        Item i=ForgeRegistries.ITEMS.getValue(OrbitPrint.id(m.path));return i==Items.AIR?null:i;
    }
    static BlockState materialState(int slot,int turns,PrismPlan prism){
        var v=prism!=null?prism.get(slot):null;
        Cell c=prism!=null?new Cell(v.x(),v.y(),v.z(),ingredient(slot,prism)):PLAN.get(slot);
        if(!(item(c.material()) instanceof BlockItem bi))return null;
        var state=bi.getBlock().defaultBlockState();
        var facing=net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
        if(!state.hasProperty(facing))return state;
        Direction d=c.x()<0?Direction.WEST:c.x()>0?Direction.EAST:c.z()<0?Direction.NORTH:Direction.SOUTH;
        for(int i=0;i<turns;i++)d=d.getClockWise();
        return state.setValue(facing,d);
    }
    void claim(Player p){if(owner==null){owner=p.getUUID();setChanged();}}
    private CompoundTag display(CompoundTag t){
        t.putBoolean("PrismBlocks",prism!=null);t.putBoolean("PrismFX",prism==PrismPlan.R5);t.putBoolean("Tripod",prism==PrismPlan.TRIO);
        if(isWarp())t.putBoolean("WarpVisual",true);
        t.putInt("Turns",turns);t.putLongArray("Manual",manual.toLongArray());t.putString("Phase",phase.name());t.putLongArray("Built",built.toLongArray());t.putLong("FormedAt",formedAt);return t;
    }
    @Override public CompoundTag getUpdateTag(){
        var tag=display(new CompoundTag());
        tag.putByte("PrismMode",(byte)visualMode);
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override protected void saveAdditional(CompoundTag t){
        super.saveAdditional(t);if(warpLink!=null)t.putLong("WarpLink",warpLink.asLong());t.putBoolean("EmbeddedConsole",!migrateConsole);t.putBoolean("ConfirmVolume",needsConfirmation);display(t);t.putBoolean("FreePrinting",freePrinting);t.putUUID("Station",station);if(owner!=null)t.putUUID("Owner",owner);
    }
    @Override public void load(CompoundTag t){
        super.load(t);
        var previousPhase=phase;
        prism=t.getBoolean("Tripod")?PrismPlan.TRIO:PrismPlan.read(t.getBoolean("PrismBlocks"),t.getBoolean("PrismFX"));
        try{phase=Phase.valueOf(t.getString("Phase"));}catch(IllegalArgumentException e){phase=Phase.IDLE;}
        built.clear();built.or(BitSet.valueOf(t.getLongArray("Built")));built.clear(required(),Math.max(required(),built.length()));
        turns=t.getInt("Turns")&3;manual.clear();manual.or(BitSet.valueOf(t.getLongArray("Manual")));manual.and(built);
        formedAt=t.getLong("FormedAt");
        warpVisual=t.getBoolean("WarpVisual");
        visualMode=Math.max(0,Math.min(2,t.getByte("PrismMode")));
        warpLink=t.contains("WarpLink",net.minecraft.nbt.Tag.TAG_LONG)?BlockPos.of(t.getLong("WarpLink")):null;
        freePrinting=t.getBoolean("FreePrinting");
        needsConfirmation=t.getBoolean("ConfirmVolume");resetShell=phase==Phase.PAUSED;
        if(t.hasUUID("Station"))station=t.getUUID("Station");
        if(t.hasUUID("Owner"))owner=t.getUUID("Owner");
        migrateConsole=t.hasUUID("Station")&&!t.getBoolean("EmbeddedConsole");
        checked=false;nextCheck=0;
        if(level!=null&&level.isClientSide&&previousPhase!=phase)visualRefresh=phase==Phase.FORMED?2:0;
    }
    private void sync(){
        setChanged();level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    private void tell(Player p,String msg){
        if(p!=null)p.displayClientMessage(Component.literal("穹轨折向阵 · "+msg),false);
    }
    private void pause(Player p,String why){
        if(phase==Phase.FORMED)resetShell=true;
        standby=null;phase=Phase.PAUSED;sync();tell(p,why+"。处理后在核心面板继续打印。");
    }
    int[] count(Player p){
        int[] have=new int[3];
        for(var m:Material.values()){
            Item it=item(m);
            if(it!=null)for(ItemStack stack:p.getInventory().items)
                if(!stack.isEmpty()&&stack.is(it)&&!stack.hasTag())have[m.ordinal()]+=stack.getCount();
        }
        return have;
    }
    private void status(Player p){
        int[] need=needed(),have=count(p);
        StringJoiner msg=new StringJoiner("  ");
        for(var m:Material.values()){
            int k=m.ordinal();
            msg.add(m.label+" "+have[k]+"/"+need[k]+(have[k]<need[k]?"（缺 "+(need[k]-have[k])+"）":""));
        }
        tell(p,"已打印 "+built.cardinality()+"/"+required()+"　背包/所需　"+msg);
    }
    private boolean loaded(){
        for(int x:new int[]{-14,0,14})for(int z:new int[]{-28,-14,0})
            if(!level.hasChunkAt(offset(worldPosition,turns,x,0,z)))return false;
        return true;
    }
    private boolean ours(int index){
        BlockPos at=target(index);
        return (level.getBlockState(at).is(OrbitPrint.part)||index==CONSOLE&&OrbitPrint.isConsole(level.getBlockState(at)))&&level.getBlockEntity(at) instanceof Member m&&m.belongs(this,index);
    }
    public static Printer attached(ServerLevel world,BlockPos pos,UUID expectedOwner){
        if(!world.hasChunkAt(pos)||!OrbitPrint.isConsole(world.getBlockState(pos))
            ||!(world.getBlockEntity(pos) instanceof Member m))return null;
        Printer p=m.controller();
        return p!=null&&p.phase==Phase.FORMED&&p.owner!=null
            &&p.built.cardinality()==p.required()&&p.loaded()&&p.warpActive(world)?p:null;
    }
    public boolean verifyProduction(java.util.function.Predicate<BlockPos> permitted){
        if(phase!=Phase.FORMED||PrismPlan.looseRepair(prism,manual)>=0||!loaded()||!permitted.test(worldPosition))return false;
        for(int i=0;i<total();i++){
            var at=target(i);
            if(!permitted.test(at))return false;
            if(ours(i))continue;
            if(i>=required()||!manual.get(i)||!(item(ingredient(i,prism)) instanceof BlockItem bi)
                ||!level.getBlockState(at).is(bi.getBlock()))return false;
        }
        return true;
    }
    /** Scan all cells even if a gap is found. Repairs may have holes in arbitrary positions. */
    private String inspect(Player applicant){
        if(!loaded())return "请先加载完整施工区域";
        built.clear();manual.clear();String problem=null;
        for(int i=0;i<required();i++){
            BlockPos at=target(i);
            if(ours(i)){built.set(i);continue;}
            // Track loose materials separately until the placement hooks approve binding.
            Item required=item(ingredient(i,prism));
            if(required instanceof BlockItem bi && level.getBlockState(at).is(bi.getBlock())){
                built.set(i);manual.set(i);continue;
            }
            if(problem==null)problem=blocked(at,applicant);
        }
        // Check occupied deployment cells before charging the first material.
        if(applicant!=null&&problem==null)for(int i=required();i<total();i++){
            if(!ours(i)&&(problem=blocked(target(i),applicant))!=null)break;
        }
        checked=true;return problem;
    }
    private String blocked(BlockPos at,Player p){
        if(level.isOutsideBuildHeight(at)||!level.getWorldBorder().isWithinBounds(at))return "超出建造边界 "+at.toShortString();
        if(!level.getBlockState(at).isAir())return "有方块阻挡 "+at.toShortString();
        if(p!=null&&(!p.mayBuild()||!level.mayInteract(p,at)))return "没有施工权限 "+at.toShortString();
        return null;
    }
    private boolean mayUse(ServerPlayer p,GameType mode){
        return level instanceof ServerLevel w&&w.getServer().isSameThread()&&!isRemoved()&&p.isAlive()&&p.serverLevel()==w
            &&p.gameMode.getGameModeForPlayer()==mode&&controls(p)
            &&w.hasChunkAt(worldPosition)&&w.getBlockEntity(worldPosition)==this
            &&worldPosition.distToCenterSqr(p.position())<=1024;
    }
    void creativeForm(ServerPlayer p){
        if(isWarp())return;
        if(!mayUse(p,GameType.CREATIVE)||migrateConsole||dismantling)return;
        claim(p);
        String problem=inspect(p);
        if(problem!=null){pause(p,problem);return;}
        freePrinting=true;needsConfirmation=false;
        if(built.cardinality()==required()){form(p);return;}
        standby=null;operator=p.getUUID();phase=Phase.PRINTING;sync();tell(p,"创造模式免材料施工已开始。请留在核心 32 格内。");
    }
    void use(Player p,boolean hide){use(p,hide,false);}
    void use(Player p,boolean hide,boolean direct){
        if(isWarp())return;
        if(migrateConsole){tell(p,"旧主控器账本尚未迁移，请检查站点冲突");return;}
        if(!p.mayBuild()||!level.mayInteract(p,worldPosition))return;
        claim(p);
        if(phase==Phase.PRINTING){pause(p,"已暂停");return;}
        needsConfirmation=false;freePrinting=false;
        if(hide){
            phase=Phase.IDLE;sync();tell(p,"已收起投影，已打印部分保留");return;
        }
        String problem=inspect(p);
        if(problem!=null){pause(p,problem);return;}
        if(built.cardinality()==required()){form(p);return;}
        status(p);
        if(phase==Phase.IDLE&&!direct||phase==Phase.FORMED){
            phase=Phase.PREVIEW;sync();tell(p,prism!=null?"向"+heading()+" 28 格。潜行右击投影搭建，青色用框架、紫色用透镜、金色用信标。":"投影已展开，向"+heading()+" 28 格。右键核心打开控制面板。");return;
        }
        for(Material m:Material.values())if(item(m)==null){pause(p,"找不到材料 "+m.path);return;}
        if(!enough(needed(),count(p))){pause(p,"材料不足，未扣料");return;}
        standby=null;operator=p.getUUID();phase=Phase.PRINTING;sync();tell(p,"开始打印，面板可暂停。请留在核心 32 格内。");
    }
    private boolean resetShell,needsConfirmation;
    private void skinFrame(boolean formed){
        for(int i=0;i<required();i++){
            var pos=target(i);
            if(!level.hasChunkAt(pos)||!ours(i))continue;
            if(i==CONSOLE&&level.getBlockState(pos).is(OrbitPrint.part)){
                ((Member)level.getBlockEntity(pos)).upgradeFrame(this,formed);continue;
            }
            var state=OrbitPrint.surface(i,turns,prism,formed);
            if(level.getBlockState(pos)!=state)level.setBlock(pos,state,Block.UPDATE_CLIENTS);
        }
    }
    void volumeBroken(){
        if(phase!=Phase.FORMED)return;
        phase=Phase.PAUSED;resetShell=true;needsConfirmation=true;sync();nearby("结构缺件，请核验并修复");
    }
    private void clearVolume(){
        for(int i=required();i<total();i++){
            var at=target(i);
            if(level.hasChunkAt(at)&&ours(i))((Member)level.getBlockEntity(at)).release();
        }
    }
    private String fillVolume(Player p){
        var missing=new ArrayList<Integer>();
        for(int i=required();i<total();i++){
            if(ours(i))continue;
            if(p==null||!controls(p)||!p.isAlive()||p.isSpectator()||p.level()!=level)return "请在有效范围内核验";
            var at=target(i);
            String problem=blocked(at,p);
            if(problem!=null)return problem;
            if(!level.getEntities((net.minecraft.world.entity.Entity)null,new AABB(at),e->!e.isSpectator()).isEmpty())return "成型空间有实体 "+at.toShortString();
            missing.add(i);
        }
        if(missing.isEmpty())return null;
        var before=new ArrayList<BlockSnapshot>();
        boolean ok=false;
        try{
            for(int i:missing){
                var at=target(i);
                if(!level.getBlockState(at).isAir())return "成型空间已变化";
                before.add(BlockSnapshot.create(level.dimension(),level,at));
                if(!level.setBlock(at,OrbitPrint.surface(i,turns,prism,true),Block.UPDATE_CLIENTS))
                    return "无法成型 "+at.toShortString();
                if(!(level.getBlockEntity(at) instanceof Member m)){
                    before.get(before.size()-1).restore(true,false);
                    return "无法绑定 "+at.toShortString();
                }
                m.bind(this,i);
            }
            boolean cancelled=before.size()==1?ForgeEventFactory.onBlockPlace(p,before.get(0),Direction.UP):
                ForgeEventFactory.onMultiBlockPlace(p,before,Direction.UP);
            if(cancelled||isRemoved())return "保护规则阻止成型";
            for(int i=0;i<total();i++)if(!ours(i)&&!(i<required()&&manual.get(i)
                &&level.getBlockState(target(i)).getBlock().asItem()==item(ingredient(i,prism))))return "成型期间结构发生变化";
            ok=true;return null;
        }finally{
            if(!ok)for(int k=before.size()-1;k>=0;k--){
                int i=missing.get(k);
                if(ours(i))before.get(k).restore(true,false);
            }
        }
    }
    // Reuse the material already in this cell. Never consume another inventory item.
    private boolean bindManualPart(Player p,int slot){
        if(!manual.get(slot))return ours(slot);
        var at=target(slot);
        var material=ingredient(slot,prism);
        if(p==null||!controls(p)||!level.hasChunkAt(at)||!level.mayInteract(p,at)
                ||!level.getWorldBorder().isWithinBounds(at)
                ||!(item(material) instanceof BlockItem bi)||!level.getBlockState(at).is(bi.getBlock()))return false;
        var existing=level.getBlockEntity(at);
        // A fresh beacon has a port entity. Never discard stored data or attached capabilities.
        if(existing!=null&&(material!=Material.BEACON||!existing.saveWithoutMetadata().isEmpty()))return false;
        BlockSnapshot old=BlockSnapshot.create(level.dimension(),level,at);
        var state=OrbitPrint.surface(slot,turns,prism,false);
        if(!level.setBlock(at,state,Block.UPDATE_CLIENTS))return false;
        boolean bound=false;
        try{
            if(ForgeEventFactory.onBlockPlace(p,old,Direction.UP)||isRemoved()
                    ||level.getBlockState(at)!=state||!(level.getBlockEntity(at) instanceof Member m))return false;
            m.bind(this,slot);
            manual.clear(slot);
            bound=true;
            return true;
        }finally{
            if(!bound&&level.getBlockState(at)==state)old.restore(true,false);
        }
    }
    private void form(Player p){
        if(!bindManualPart(p,CONSOLE)){needsConfirmation=true;pause(p,"无法安装横梁主控器，请检查权限");return;}
        if(!bindLooseParts(p))return;
        finishForm(p);
    }
    private boolean bindLooseParts(Player p){
        int failed=PrismPlan.bindRepairs(prism,manual,slot->bindManualPart(p,slot));
        if(failed>=0){
            needsConfirmation=true;
            pause(p,"无法安装构件，请检查权限和方块数据后重新核验 "+target(failed).toShortString());
            return false;
        }
        return true;
    }
    private void finishForm(Player p){
        // A placement callback may have changed another part during the repair.
        if(prism==PrismPlan.TRIO){
            for(int slot:prism.order)if(!ours(slot)){damaged(slot);return;}
        }
        String problem=fillVolume(p);
        if(problem!=null){
            needsConfirmation=true;resetShell=true;pause(p,problem);return;
        }
        needsConfirmation=false;resetShell=false;
        skinFrame(true);
        if(phase!=Phase.FORMED){formedAt=level.getGameTime();tell(p,"结构核验通过，穹轨已成型");}
        standby=null;phase=Phase.FORMED;nextCheck=level.getGameTime()+40;sync();
    }
    void damaged(int i){
        if(phase==Phase.FORMED||phase==Phase.PRINTING)nearby("结构缺件，请检查 "+target(i).toShortString());
        if(phase==Phase.FORMED)resetShell=true;
        standby=null;needsConfirmation=false;
        built.clear(i);manual.clear(i);phase=Phase.PAUSED;nextCheck=0;sync();
    }
    void step(ServerLevel w){
        if(lightField==null&&visualMode!=0&&prism==PrismPlan.TRIO)lightField=new TripodLight.Field();
        if(lightField!=null)lightField.update(w,this);
        if(warpRefreshTicks>0&&--warpRefreshTicks==0&&phase==Phase.FORMED&&built.cardinality()==required())
            refreshWarp(w);
        if(isWarp()){
            // Warp members never become hand repairs or fall back to the ordinary printing/refund path.
            if(phase==Phase.FORMED&&w.getGameTime()>=nextCheck){
                nextCheck=w.getGameTime()+40;
                if(loaded()&&!verifyProduction(at->true))volumeBroken();
            }
            return;
        }
        if(migrateConsole&&owner!=null){
            var old=offset(worldPosition,turns,3,1,0);
            if(!dev.voidaperture.OrbitMachine.moveLegacyCommand(w,owner,old,target(CONSOLE))){
                if(phase!=Phase.PAUSED){phase=Phase.PAUSED;needsConfirmation=true;sync();}
                return;
            }
            migrateConsole=false;setChanged();
            if(ours(CONSOLE)&&w.getBlockEntity(target(CONSOLE)) instanceof Member member)
                member.upgradeFrame(this,phase==Phase.FORMED);
            if(manual.get(CONSOLE)&&phase==Phase.FORMED)volumeBroken();
        }
        if(phase==Phase.FORMED&&PrismPlan.looseRepair(prism,manual)>=0){
            // Migrate already formed arrays with loose repairs from earlier builds.
            phase=Phase.PAUSED;needsConfirmation=false;resetShell=true;nextCheck=0;sync();
        }
        if(resetShell){resetShell=false;clearVolume();skinFrame(false);}

        if(phase==Phase.PAUSED && !needsConfirmation && w.getGameTime()>=nextCheck){
            nextCheck=w.getGameTime()+20;
            if(!loaded())return;
            var old=(BitSet)built.clone();
            var previousManual=(BitSet)manual.clone();
            inspect(null);
            if(!needsConfirmation&&(built.cardinality()==required()||PrismPlan.looseRepair(prism,manual)>=0)){
                var player=w.players().stream().filter(p->p.isAlive()&&p.mayBuild()&&!p.isSpectator()&&w.mayInteract(p,worldPosition))
                    .min(java.util.Comparator.comparingDouble(p->worldPosition.distToCenterSqr(p.position()))).orElse(null);
                if(player!=null&&worldPosition.distToCenterSqr(player.position())<=1024){
                    if(built.cardinality()==required()){form(player);return;}
                    // Restore individual meshes even when other cells are still missing.
                    if(!bindLooseParts(player))return;
                }
                if(!old.equals(built)||!previousManual.equals(manual))sync();
            }
            else if(!old.equals(built)||!previousManual.equals(manual))sync();
            return;
        }
        if(phase==Phase.FORMED){
            if(w.getGameTime()<nextCheck)return;
            nextCheck=w.getGameTime()+40;
            if(!loaded())return;
            var previousManual=(BitSet)manual.clone();
            inspect(null);
            if(PrismPlan.looseRepair(prism,manual)>=0){
                phase=Phase.PAUSED;needsConfirmation=false;resetShell=true;nextCheck=0;sync();
                return;
            }
            if(built.cardinality()!=required()){
                resetShell=true;pause(null,"检测到结构缺件");nearby("检测到结构缺件，请在核心面板继续打印");
            }else{
                for(int i=required();i<total();i++)if(!ours(i)){volumeBroken();return;}
                if(!previousManual.equals(manual))sync();
            }
            return;
        }
        if(phase!=Phase.PRINTING){standby=null;return;}
        Player p=operator==null?null:w.getPlayerByUUID(operator);
        if(standby!=null&&!eligible(standby))standby=null;
        if(!eligible(p)){
            var next=standby;standby=null;
            if(next==null||!freePrinting&&!enough(needed(),count(next))){
                pause(null,"施工者离开");nearby("施工已暂停，可从核心面板接手续打");return;
            }
            String issue=inspect(next);
            if(issue!=null){pause(next,issue);return;}
            p=next;operator=p.getUUID();sync();tell(p,"已自动接班，继续打印");
        }
        if(!loaded()){pause(p,"施工区块未加载");return;}
        if(!checked){
            // 从世界重新读取构件归属，避免仅凭缓存进度认定结构完整。
            String error=inspect(p);if(error!=null){pause(p,error);return;}
            if(!freePrinting&&!enough(needed(),count(p))){pause(p,"剩余材料不足");return;}
        }
        for(int n=0;n<BATCH;n++){
            int i=built.nextClearBit(0);
            if(i>=required())break;
            if(prism!=null)for(int next:prism.order)if(!built.get(next)){i=next;break;}
            String error=place(w,p,i,freePrinting);
            if(error!=null){pause(p,error);return;}
            built.set(i);
        }
        if(built.cardinality()==required()){
            // 从世界重新读取构件归属，避免仅凭缓存进度认定结构完整。
            String error=inspect(p);
            if(error==null&&built.cardinality()==required())form(p);else pause(p,error==null?"结构有缺口":error);
        }else if(w.getGameTime()%3==0)sync();else setChanged();
    }
    void handBuild(ServerPlayer p,int slot){
        if(prism==null||isWarp()||p.level()!=level||!controls(p)||p.isSpectator()||!p.isAlive()
                ||(phase!=Phase.PREVIEW&&phase!=Phase.PAUSED)||built.get(slot)||!loaded())return;
        var material=ingredient(slot,prism);
        if(!acceptable(p.getMainHandItem(),item(material))){
            tell(p,"此格需要"+material.label);return;
        }
        var error=place((ServerLevel)level,p,slot,p.isCreative(),true);
        if(error!=null){tell(p,error);return;}
        built.set(slot);
        if(built.cardinality()==required()){
            var issue=inspect(p);
            if(issue==null&&built.cardinality()==required()){form(p);return;}
        }
        sync();
    }
    private String place(ServerLevel w,Player p,int i,boolean free){
        return place(w,p,i,free,false);
    }
    private String place(ServerLevel w,Player p,int i,boolean free,boolean byHand){
        BlockPos at=target(i);
        String why=blocked(at,p);if(why!=null)return why;
        BlockState state=OrbitPrint.surface(i,turns,prism,false);
        if(!w.isUnobstructed(state,at,CollisionContext.empty()))return "实体占位 "+at.toShortString();
        Item required=item(ingredient(i,prism));
        var slots=p.getInventory().items;
        int k=byHand?p.getInventory().selected:0;
        if(!free){
            while(k<slots.size()&&!acceptable(slots.get(k),required))k++;
            if(k==slots.size())return "背包中的"+ingredient(i,prism).label+"不足";
        }else if(!p.isCreative())return "免材料施工需要创造模式";
        // 先保存现场。只有放置事件通过且背包仍有原材料时才扣料，否则在 finally 中恢复。
        BlockSnapshot before=BlockSnapshot.create(w.dimension(),w,at);
        if(!w.setBlock(at,state,Block.UPDATE_CLIENTS))return "无法放置 "+at.toShortString();
        boolean committed=false;
        try{
            if(ForgeEventFactory.onBlockPlace(p,before,Direction.UP))return "施工被保护规则阻止 "+at.toShortString();
            if(isRemoved()||(byHand?phase!=Phase.PREVIEW&&phase!=Phase.PAUSED:phase!=Phase.PRINTING)||!(w.getBlockEntity(at) instanceof Member member)
                    ||(free?!p.isCreative():!acceptable(slots.get(k),required)))return "施工状态已变化";
            member.bind(this,i,!free);
            if(!free){slots.get(k).shrink(1);p.getInventory().setChanged();}
            committed=true;
            return null;
        }finally{
            if(!committed&&(w.getBlockState(at).is(OrbitPrint.part)||OrbitPrint.isConsole(w.getBlockState(at))))before.restore(true,false);
        }
    }
    private static boolean acceptable(ItemStack s,Item it){return it!=null&&!s.isEmpty()&&s.is(it)&&!s.hasTag();}
    private record TeardownCell(int index,BlockPos pos,BlockState state,BlockEntity entity,boolean paid){
        boolean same(ServerLevel w,Printer printer){
            return w.hasChunkAt(pos)&&w.getBlockState(pos)==state&&w.getBlockEntity(pos)==entity
                &&(index<0?entity==printer:entity instanceof Member part&&part.belongs(printer,index)&&part.wasPaid()==paid);
        }
    }
    // All owner, loaded-chunk, protected-break and inventory checks precede the first removal.
    boolean dismantle(ServerPlayer p){
        if(isWarp())return false;
        if(!mayUse(p,GameType.SURVIVAL)||dismantling||migrateConsole||owner==null)return false;
        var w=(ServerLevel)level;
        if(!loaded()){tell(p,"拆除前需加载完整区域，未改动任何方块");return false;}
        var cells=new ArrayList<TeardownCell>();
        int[] returns=new int[Material.values().length];
        for(int i=0;i<total();i++){
            var at=target(i);
            if(!w.hasChunkAt(at)){tell(p,"拆除前需加载完整区域，未改动任何方块");return false;}
            if(!ours(i))continue; // Hand-placed materials or another station never belong to us.
            var part=(Member)w.getBlockEntity(at);
            boolean paid=i<required()&&part.wasPaid();
            if(paid)returns[ingredient(i,prism).ordinal()]++;
            cells.add(new TeardownCell(i,at,w.getBlockState(at),part,paid));
        }
        cells.add(new TeardownCell(-1,worldPosition,w.getBlockState(worldPosition),this,false));
        // Preflight a nonstackable core too. A commissioned station may return a sealed one.
        if(refundPlan(p,returns,new ItemStack(OrbitPrint.printerItem()))==null){
            tell(p,"背包空间不足，未拆除");return false;
        }
        dismantling=true;
        try{
            for(var cell:cells)if(!w.getWorldBorder().isWithinBounds(cell.pos())||!w.mayInteract(p,cell.pos())
                ||!cell.same(w,this)||ForgeHooks.onBlockBreakEvent(w,p.gameMode.getGameModeForPlayer(),p,cell.pos())<0){
                tell(p,"没有拆除权限或结构状态已变化："+cell.pos().toShortString());return false;
            }
            if(!mayUse(p,GameType.SURVIVAL)||cells.stream().anyMatch(cell->!cell.same(w,this))){
                tell(p,"拆除前状态已变化，未拆除");return false;
            }
            boolean result=dev.voidaperture.OrbitMachine.withPrinterDismantle(w,p,target(CONSOLE),core->{
                var inventory=refundPlan(p,returns,core);
                if(inventory==null){tell(p,"背包空间不足，未拆除");return false;}
                return commitDismantle(w,p,cells,inventory);
            });
            if(result)tell(p,"已拆除；打印核心和实付材料已放回背包，手放补件保持原位");
            else tell(p,"未拆除；已投产的阵请先停机、清空库存和样本、取消工单并撤回出货授权");
            return result;
        }finally{dismantling=false;}
    }
    private boolean commitDismantle(ServerLevel w,ServerPlayer p,List<TeardownCell> cells,List<ItemStack> inventory){
        var saved=new ArrayList<BlockSnapshot>();
        var prior=p.getInventory().items.stream().map(ItemStack::copy).toList();
        boolean done=false;
        try{
            for(var cell:cells){
                if(!cell.same(w,this))return false;
                saved.add(BlockSnapshot.create(w.dimension(),w,cell.pos()));
                if(cell.entity() instanceof Member part)part.suppressRemoval();
                if(!w.setBlock(cell.pos(),Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS))return false;
            }
            if(p.serverLevel()!=w||!p.isAlive()||p.gameMode.getGameModeForPlayer()!=GameType.SURVIVAL
                )return false;
            for(int i=0;i<prior.size();i++)
                if(!prior.get(i).save(new CompoundTag()).equals(p.getInventory().items.get(i).save(new CompoundTag())))return false;
            for(int i=0;i<inventory.size();i++)
                if(!ItemStack.matches(prior.get(i),inventory.get(i)))p.getInventory().items.set(i,inventory.get(i));
            p.getInventory().setChanged();done=true;return true;
        }finally{
            if(!done)for(int i=saved.size()-1;i>=0;i--){
                var cell=cells.get(i);
                if(!cell.same(w,this))saved.get(i).restore(true,false);
                if(w.getBlockEntity(cell.pos()) instanceof Member part)part.resumeRemoval();
            }
        }
    }
    private static List<ItemStack> refundPlan(ServerPlayer p,int[] amounts,ItemStack core){
        var inventory=new ArrayList<ItemStack>();
        for(var stack:p.getInventory().items)inventory.add(stack.copy());
        if(core.isEmpty()||!credit(inventory,core,1))return null;
        for(var material:Material.values()){
            int n=amounts[material.ordinal()];
            if(n==0)continue;
            var type=item(material);
            if(type==null||!credit(inventory,new ItemStack(type),n))return null;
        }
        return inventory;
    }
    private static final RefundPacking.Slots<ItemStack> REFUND_SLOTS=new RefundPacking.Slots<>(){
        public boolean empty(ItemStack value){return value.isEmpty();}
        public boolean merge(ItemStack into,ItemStack sample){
            return ItemStack.isSameItemSameTags(into,sample)&&into.save(new CompoundTag()).getCompound("ForgeCaps").isEmpty();
        }
        public int count(ItemStack value){return value.getCount();}
        public int cap(ItemStack value){return value.getMaxStackSize();}
        public ItemStack withCount(ItemStack value,int count){var copy=value.copy();copy.setCount(count);return copy;}
    };
    static boolean credit(List<ItemStack> slots,ItemStack sample,int remaining){
        return RefundPacking.add(slots,sample,remaining,REFUND_SLOTS);
    }
    boolean protectsCore(){
        return !isWarp()&&!dismantling&&(!built.isEmpty()||phase==Phase.PRINTING||phase==Phase.FORMED);
    }
    void release(){
        if(lightField!=null&&level instanceof ServerLevel w)lightField.clear(w);
        if(dismantling||isWarp())return;
        clearVolume();
        for(int i=0;i<required();i++){
            BlockPos at=target(i);
            if(level.hasChunkAt(at)&&ours(i))((Member)level.getBlockEntity(at)).release();
        }
    }
}

package dev.voidaperture.orbitprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.*;

/** Shared selection and projection. Survival commits are handled by WarpSurvival. */
@Mod.EventBusSubscriber(modid=OrbitPrint.ID,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class WarpPreview {
    static final String[] IDS={"warp_station","link_station","field_crystal","warp_station_prism"};
    static final String[] NAMES={"折跃站","链接站","能量水晶","折跃站 · 虚空棱镜"};
    static final Device[] DEVICES=new Device[4];
    static BlockEntityType<Node> type;
    static final String SELECT="void_aperture:warp_preview";
    @SubscribeEvent public static void register(RegisterEvent event){
        WarpPart.register(event);
        event.register(ForgeRegistries.Keys.MENU_TYPES,OrbitPrint.id("warp_supply"),
            ()->WarpMenu.type=new net.minecraft.world.inventory.MenuType<>(WarpMenu::new,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
        event.register(ForgeRegistries.Keys.MENU_TYPES,OrbitPrint.id("warp_prism_supply"),
            ()->WarpMenu.prismType=new net.minecraft.world.inventory.MenuType<>(WarpMenu::prismClient,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
        for(int i=0;i<IDS.length;i++){
            final int id=i;
            var key=OrbitPrint.id(IDS[i]);
            event.register(ForgeRegistries.Keys.BLOCKS,key,()->DEVICES[id]=id==2?new FieldCrystal():new Device(id==3?0:id));
            event.register(ForgeRegistries.Keys.ITEMS,key,()->new BlockItem(DEVICES[id],new Item.Properties()){
                @Override public void appendHoverText(ItemStack stack,Level world,List<Component> lines,TooltipFlag flag){
                    lines.add(Component.literal(switch(id){
                        case 3->"虚空棱镜 · 5×6×5 · 潜行空手右击升阶";
                        case 0->"背包备料 · 在升级页自动展开";
                        case 1->"右击选择机型和交料 · 潜行空手右击绑定";
                        default->"底座灯带表示链接 · 晶体升起表示激活";}));
                }
            });
        }
        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES,OrbitPrint.id("warp_preview"),
            ()->type=BlockEntityType.Builder.of(Node::new,DEVICES).build(null));
    }
    static BlockPos aim(Player p,float partial){
        var hit=p.pick(64,partial,false);
        if(!(hit instanceof BlockHitResult b)||hit.getType()!=HitResult.Type.BLOCK)
            return BlockPos.containing(p.getEyePosition(partial).add(p.getViewVector(partial).scale(12)));
        return b.getBlockPos().relative(b.getDirection());
    }
    static void say(Player p,String msg){p.displayClientMessage(Component.literal("折跃 · "+msg),false);}
    static class Device extends Block implements EntityBlock {
        final int id;
        Device(int id){super(Properties.of().strength(2,1200).noOcclusion().lightLevel(s->id==2?s.getValue(FieldCrystal.MODE).light:10)
                .pushReaction(PushReaction.BLOCK));this.id=id;}
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Node(pos,state);}
        @Override public void setPlacedBy(Level w,BlockPos at,BlockState s,LivingEntity who,ItemStack item){
            if(!w.isClientSide&&who instanceof Player p&&w.getBlockEntity(at) instanceof Node n){
                n.owner=p.getUUID();
                n.turns=switch(p.getDirection()){case EAST->1;case SOUTH->2;case WEST->3;default->0;};
                n.sync();
                if(id==0&&p instanceof ServerPlayer sp)WarpPart.align(sp.serverLevel(),n,sp);
                if(id==0)say(p,"朝"+n.forward().getName()+"放置。潜行空手右击升级，自动从背包装配。");
            }
        }
        @Override public InteractionResult use(BlockState s,Level w,BlockPos at,Player who,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND||!who.getMainHandItem().isEmpty()&&(who.isShiftKeyDown()||id==2))return InteractionResult.PASS;
            if(who instanceof ServerPlayer p&&w.getBlockEntity(at) instanceof Node n){
                if(!n.allowed(p)||!p.isCreative()&&!WarpSurvival.survival(p)){say(p,"当前无法操作此设备。");return InteractionResult.FAIL;}
                if(id==1&&!p.isShiftKeyDown()){
                    WarpMenu.open(p,n);return InteractionResult.CONSUME;
                }
                if(id==0){
                    var key=new CompoundTag();key.putString("Dim",w.dimension().location().toString());key.putLong("Pos",at.asLong());
                    p.getPersistentData().put(SELECT,key);
                    WarpPart.align(p.serverLevel(),n,p);
                    if(n.stage==Stage.AIM&&p.getUUID().equals(n.operator))n.clearTarget();
                    if(!n.busy()&&n.stage!=Stage.AIM&&n.stage!=Stage.STILL&&n.follow())n.clearTarget();
                    n.sync();WarpMenu.open(p,n);
                }else{
                    var key=p.getPersistentData().getCompound(SELECT);BlockPos pos=BlockPos.of(key.getLong("Pos"));
                    if(!key.getString("Dim").equals(w.dimension().location().toString())||!pos.closerThan(at,257)
                            ||!w.hasChunkAt(pos)||!(w.getBlockEntity(pos) instanceof Node master)
                            ||!master.station()||!master.allowed(p)){
                        if(id==2)FieldCrystal.panel(p,n,null);
                        else say(p,"请先空手右击附近的折跃站。");
                        return InteractionResult.CONSUME;
                    }
                    if(id==1)master.bind(p,at,id);
                    else FieldCrystal.panel(p,n,master);
                }
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
        @Override public void onRemove(BlockState state,Level w,BlockPos at,BlockState next,boolean moving){
            if(!w.isClientSide&&!next.is(this)&&w.getBlockEntity(at) instanceof Node node){
                if(id==0)StationLift.removed(node);
                if(id==0)for(var pos:node.crystals)FieldCrystal.forget(node,pos);
                if(id==2)FieldCrystal.removed(node);
            }
            super.onRemove(state,w,at,next,moving);
        }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){
            if(id==1||l.isClientSide||t!=type)return null;
            if(id==2)return (w,pos,state,be)->{
                if((w.getGameTime()+pos.asLong())%10==0)FieldCrystal.refresh((Node)be);
            };
            return (w,pos,state,be)->((Node)be).step();
        }
    }
    enum Stage { OFF, PLAN, IN, STILL, OUT, AIM, PROJECT }
    static final class Node extends BlockEntity {
        UUID owner,operator;
        boolean rangeVisible;
        StationLift.Job lift;
        int visualTier=-1;
        long lastVisualTick;
        static final java.util.Set<Node> clientStations=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
        @Override public void onLoad(){
            super.onLoad();
            if(level!=null&&level.isClientSide&&station())clientStations.add(this);
        }
        int turns,rank,slot;
        BlockPos target;
        void clearTarget(){operator=null;stage=Stage.OFF;target=null;outside.clear();}
        WarpKind kind=WarpKind.WAREHOUSE;
        boolean follow(){
            if(!valid(link,1)||!(level.getBlockEntity(link) instanceof Node store)
                ||kind==store.kind&&slot==store.slot)return false;
            kind=store.kind;slot=store.slot;return true;
        }
        long started;
        Stage stage=Stage.OFF;
        BlockPos link;
        WarpBook.Entry pending;
        @Override public void onChunkUnloaded(){
            WarpSurvival.cancel(this);
            super.onChunkUnloaded();
        }
        @Override public void setRemoved(){
            WarpSurvival.cancel(this);
            if(level!=null&&level.isClientSide)clientStations.remove(this);
            super.setRemoved();
        }
        final List<BlockPos> crystals=new ArrayList<>();
        final Set<BlockPos> parents=new LinkedHashSet<>();
        private List<BlockPos> lastRanges=List.of();
        final BitSet outside=new BitSet();
        Node(BlockPos p,BlockState s){super(type,p,s);}
        boolean allowed(Player p){return p.isAlive()&&!p.isSpectator()&&p.mayBuild()&&level.mayInteract(p,worldPosition);}
        Direction forward(){return Direction.from2DDataValue((turns+2)&3);}
        BlockPos center(){return target==null?worldPosition:target;}
        boolean busy(){return lift!=null||stage==Stage.IN||stage==Stage.OUT||stage==Stage.PROJECT;}
        boolean prism(){return getBlockState().is(DEVICES[3]);}
        boolean station(){return getBlockState().is(DEVICES[0])||prism();}
        List<WarpUpgrade.Cell> plan(){return prism()?WarpUpgrade.PRISM:WarpUpgrade.PLAN;}
        boolean valid(BlockPos pos,int id){
            return pos!=null&&level.hasChunkAt(pos)&&(level.getBlockState(pos).is(DEVICES[id])||id==0&&level.getBlockState(pos).is(DEVICES[3]))
                &&level.getBlockEntity(pos) instanceof Node;
        }
        void bind(Player p,BlockPos at,int id){
            if(busy()||stage==Stage.AIM){say(p,"正在选址或施工，请稍后再试。");return;}
            if(id==1){
                if(at.distSqr(worldPosition)>256*256){say(p,"链接站超过 256 格。");return;}
                link=at.equals(link)?null:at;
                if(link!=null&&stage==Stage.PLAN&&target!=null&&level.getBlockEntity(link) instanceof Node store){
                    store.kind=kind;store.slot=slot;store.sync();
                }else if(follow())clearTarget();
                say(p,link==null?"已解除链接。":p.isCreative()?"链接站已配对，创造模式可直接建造。":"已配对 · 普通右击链接站交料，折能由相邻蓄能设备提供。");
            }else if(crystals.remove(at)){
                FieldCrystal.forget(this,at);say(p,"已解除水晶链接。");
            }
            else{
                if(!WarpField.socket(at.getX()-worldPosition.getX(),at.getY()-worldPosition.getY(),at.getZ()-worldPosition.getZ())){
                    say(p,"水晶需在水平距离 24 至 32 格、高差 8 格以内。");return;
                }
                crystals.removeIf(pos->level.hasChunkAt(pos)&&!valid(pos,2));
                if(crystals.size()>=4){say(p,"最多四颗，再次右击一颗已绑定水晶可解绑。");return;}
                crystals.add(at);FieldCrystal.remember(this,at);
                say(p,FieldCrystal.online(this)?"水晶已链接并激活，扩展半径 24 格。":"水晶已链接，组装或补齐当前等级后自动激活。");
            }
            if(stage==Stage.PLAN){coverage();report(p);}
            sync();
        }
        void report(Player p){
            say(p,kind.title+" #"+(slot+1)+" · 地基中心 "+center().toShortString()+" · "+
                (outside.isEmpty()?"已锁定投影，回折跃站确认建造。":"越界 "+outside.cardinality()+" 格，请补水晶或重新选址。"));
        }
        void coverage(){
            var live=level.isClientSide?crystals:FieldCrystal.ranges(this);
            outside.clear();BlockPos center=center();
            var cells=WarpPattern.layout(kind);
            for(int i=0;i<cells.length;i++){
                var cell=cells[i];
                int x=center.getX()+Blueprint.rotatedX(turns,cell.x(),cell.z());
                int z=center.getZ()+Blueprint.rotatedZ(turns,cell.x(),cell.z());
                if(WarpField.zone(worldPosition,live,x,z)==0)outside.set(i);
            }
        }
        void step(){
            if(lift!=null){StationLift.tick(this);return;}
            long now=level.getGameTime();
            if((now+worldPosition.asLong())%20==0){
                for(var pos:crystals)FieldCrystal.remember(this,pos);
                if(!lastRanges.equals(FieldCrystal.ranges(this)))sync();
            }
            if(stage==Stage.AIM&&(now<started||now-started>2400||operator==null||level.getPlayerByUUID(operator)==null)){clearTarget();sync();return;}
            if(busy()&&(now<started||now-started>=44)){
                if(pending!=null){WarpSurvival.complete(this);return;}
                if(stage==Stage.OUT)clearTarget();
                else if(stage==Stage.PROJECT)stage=Stage.PLAN;
                else clearTarget();
                sync();
            }else if(stage==Stage.PLAN&&now%20==0){
                if(follow()){clearTarget();sync();return;}
                if(crystals.isEmpty())return;
                var old=(BitSet)outside.clone();coverage();if(!outside.equals(old))sync();
            }
        }
        void sync(){
            lastRanges=FieldCrystal.ranges(this);
            setChanged();
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        @Override public AABB getRenderBoundingBox(){return new AABB(worldPosition).inflate(80,128,80);}
        @Override public boolean onlyOpCanSetNbt(){return true;}
        @Override public CompoundTag getUpdateTag(){
            var t=new CompoundTag();t.putInt("Dir",turns);if(target!=null)t.putLong("Target",target.asLong());
            if(lift!=null)lift.write(t,false);
            t.putBoolean("ShowRange",rangeVisible);
            if(stage==Stage.AIM&&operator!=null)t.putUUID("AimOwner",operator);
            if(!lastRanges.isEmpty())t.putLongArray("Ranges",lastRanges.stream().mapToLong(BlockPos::asLong).toArray());
            t.putString("WarpKind",kind.name());t.putInt("Slot",slot);t.putInt("Rank",rank);
            t.putInt("Stage",stage.ordinal());t.putLong("Start",started);t.putLongArray("Outside",outside.toLongArray());return t;
        }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
        @Override protected void saveAdditional(CompoundTag t){
            super.saveAdditional(t);t.merge(getUpdateTag());if(lift!=null)lift.write(t,true);t.remove("Ranges");
            // Never resume an unpaid animation or turn it into a creative display on reload.
            if(stage==Stage.AIM)t.putInt("Stage",Stage.OFF.ordinal());
            if(pending!=null)t.putInt("Stage",Stage.PLAN.ordinal());
            if(owner!=null)t.putUUID("Owner",owner);
            if(!parents.isEmpty())t.putLongArray("CrystalStations",parents.stream().mapToLong(BlockPos::asLong).toArray());
            if(link!=null)t.putLong("Link",link.asLong());t.putLongArray("Crystals",crystals.stream().mapToLong(BlockPos::asLong).toArray());
        }
        @Override public void load(CompoundTag t){
            super.load(t);
            kind=WarpKind.read(t.getString("WarpKind"));
            slot=Math.max(0,Math.min(WarpBook.MAX_SLOT,t.getInt("Slot")));
            rank=Math.max(0,Math.min(5,t.getInt("Rank")));
            turns=t.getInt("Dir")&3;target=t.contains("Target")?BlockPos.of(t.getLong("Target")):null;
            int phase=t.getInt("Stage");stage=phase>=0&&phase<Stage.values().length?Stage.values()[phase]:Stage.OFF;
            started=t.getLong("Start");outside.clear();outside.or(BitSet.valueOf(t.getLongArray("Outside")));
            if(stage==Stage.STILL)clearTarget();
            if(target==null&&stage!=Stage.AIM)stage=Stage.OFF;
            visualTier=-1;lift=StationLift.read(t,plan());
            rangeVisible=t.getBoolean("ShowRange");
            operator=t.hasUUID("AimOwner")&&stage==Stage.AIM?t.getUUID("AimOwner"):null;
            owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;link=t.contains("Link")?BlockPos.of(t.getLong("Link")):null;
            parents.clear();
            for(long packed:t.getLongArray("CrystalStations")){
                var at=BlockPos.of(packed);
                if(at.distSqr(worldPosition)<=1088)parents.add(at);
            }
            crystals.clear();for(long v:t.getLongArray(t.contains("Crystals")?"Crystals":"Ranges"))if(crystals.size()<4)crystals.add(BlockPos.of(v));
        }
    }
}

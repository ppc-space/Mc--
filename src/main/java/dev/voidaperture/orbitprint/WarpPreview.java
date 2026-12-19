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
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.*;

/** Shared selection and projection. Survival commits are handled by WarpSurvival. */
@Mod.EventBusSubscriber(modid=OrbitPrint.ID,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class WarpPreview {
    static final String[] IDS={"warp_station","link_station","field_crystal"};
    static final String[] NAMES={"折跃站","链接站","能量水晶"};
    static final Device[] DEVICES=new Device[3];
    static BlockEntityType<Node> type;
    private static final String SELECT="void_aperture:warp_preview";
    @SubscribeEvent public static void register(RegisterEvent event){
        event.register(ForgeRegistries.Keys.MENU_TYPES,OrbitPrint.id("warp_supply"),
            ()->WarpMenu.type=new net.minecraft.world.inventory.MenuType<>(WarpMenu::new,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
        for(int i=0;i<3;i++){
            final int id=i;
            var key=OrbitPrint.id(IDS[i]);
            event.register(ForgeRegistries.Keys.BLOCKS,key,()->DEVICES[id]=new Device(id));
            event.register(ForgeRegistries.Keys.ITEMS,key,()->new BlockItem(DEVICES[id],new Item.Properties()){
                @Override public void appendHoverText(ItemStack stack,Level world,List<Component> lines,TooltipFlag flag){
                    lines.add(Component.literal(switch(id){
                        case 0->"空手右击选址与确认 · 潜行切换距离";
                        case 1->"空手右击交料 · 生存潜行右击绑定已选折跃站";
                        default->"在距站 24 至 32 格处放置，空手右击绑定";}));
                }
            });
        }
        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES,OrbitPrint.id("warp_preview"),
            ()->type=BlockEntityType.Builder.of(Node::new,DEVICES).build(null));
    }
    @SubscribeEvent public static void tab(BuildCreativeModeTabContentsEvent event){
        if(event.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)for(var b:DEVICES)event.accept(b);
    }
    static void say(Player p,String msg){p.displayClientMessage(Component.literal("折跃 · "+msg),false);}
    static final class Device extends Block implements EntityBlock {
        final int id;
        Device(int id){super(Properties.of().strength(2,1200).noOcclusion().lightLevel(s->10)
                .pushReaction(PushReaction.BLOCK));this.id=id;}
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Node(pos,state);}
        @Override public void setPlacedBy(Level w,BlockPos at,BlockState s,LivingEntity who,ItemStack item){
            if(!w.isClientSide&&who instanceof Player p&&w.getBlockEntity(at) instanceof Node n){
                n.owner=p.getUUID();
                n.turns=switch(p.getDirection()){case EAST->1;case SOUTH->2;case WEST->3;default->0;};
                n.sync();
                if(id==0)say(p,"朝"+n.forward().getName()+"放置。空手右击展开投影，潜行右击切换距离。");
            }
        }
        @Override public InteractionResult use(BlockState s,Level w,BlockPos at,Player who,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND||!who.getMainHandItem().isEmpty())return InteractionResult.PASS;
            if(who instanceof ServerPlayer p&&w.getBlockEntity(at) instanceof Node n){
                if(!n.allowed(p)||!p.isCreative()&&!WarpSurvival.survival(p)){say(p,"仅设备机主可操作。");return InteractionResult.FAIL;}
                if(id==1&&!p.isCreative()&&!p.isShiftKeyDown()){
                    WarpMenu.open(p,n);return InteractionResult.CONSUME;
                }
                if(id==0){
                    var key=new CompoundTag();key.putString("Dim",w.dimension().location().toString());key.putLong("Pos",at.asLong());
                    p.getPersistentData().put(SELECT,key);
                    if(!p.isCreative()&&!p.isShiftKeyDown()&&n.stage==Stage.PLAN)WarpSurvival.start(n,p);
                    else n.action(p);
                }else{
                    var key=p.getPersistentData().getCompound(SELECT);BlockPos pos=BlockPos.of(key.getLong("Pos"));
                    if(!key.getString("Dim").equals(w.dimension().location().toString())||!pos.closerThan(at,257)
                            ||!w.hasChunkAt(pos)||!(w.getBlockEntity(pos) instanceof Node master)
                            ||!master.getBlockState().is(DEVICES[0])||!master.allowed(p)){
                        say(p,"请先空手右击附近自己的折跃站。");return InteractionResult.CONSUME;
                    }
                    master.bind(p,at,id);
                }
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){
            if(id!=0||l.isClientSide||t!=type)return null;
            return (w,pos,state,be)->((Node)be).step();
        }
    }
    enum Stage { OFF, PLAN, IN, STILL, OUT }
    static final class Node extends BlockEntity {
        UUID owner;
        int turns,distance=17;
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
            super.setRemoved();
        }
        final List<BlockPos> crystals=new ArrayList<>();
        final BitSet outside=new BitSet();
        Node(BlockPos p,BlockState s){super(type,p,s);}
        boolean allowed(Player p){return p.getUUID().equals(owner)&&p.mayBuild()&&level.mayInteract(p,worldPosition);}
        Direction forward(){return Direction.from2DDataValue((turns+2)&3);}
        BlockPos center(){return worldPosition.relative(forward(),distance);}
        boolean busy(){return stage==Stage.IN||stage==Stage.OUT;}
        boolean valid(BlockPos pos,int id){
            return pos!=null&&level.hasChunkAt(pos)&&level.getBlockState(pos).is(DEVICES[id])
                &&level.getBlockEntity(pos) instanceof Node n&&owner!=null&&owner.equals(n.owner);
        }
        void bind(Player p,BlockPos at,int id){
            if(busy()){say(p,"演出进行中。");return;}
            double r=at.distSqr(worldPosition)-Math.pow(at.getY()-worldPosition.getY(),2);
            if(id==1){
                if(at.distSqr(worldPosition)>256*256){say(p,"链接站超过 256 格。");return;}
                link=at.equals(link)?null:at;
                say(p,link==null?"已解除链接。":p.isCreative()?"链接站已配对，模拟整套原料就绪。":"已配对 · 普通右击链接站交料，折能由相邻同主蓄能设备提供。");
            }else if(crystals.remove(at))say(p,"已解除水晶绑定。");
            else{
                if(r<576||r>1024||Math.abs(at.getY()-worldPosition.getY())>8){
                    say(p,"水晶需在水平距离 24 至 32 格、高差 8 格以内。");return;
                }
                crystals.removeIf(pos->level.hasChunkAt(pos)&&!valid(pos,2));
                if(crystals.size()>=4){say(p,"最多四颗，再次右击一颗已绑定水晶可解绑。");return;}
                crystals.add(at);say(p,"水晶已绑定，共 "+crystals.size()+" 颗。");
            }
            if(stage==Stage.PLAN){coverage();report(p);}
            sync();
        }
        void report(Player p){
            say(p,"阵心 "+center().toShortString()+" · 距站 "+distance+" 格 · "+
                (outside.isEmpty()?(p.isCreative()?"全域覆盖，右击确认演出。":link==null?"请潜行右击链接站绑定。":"全域覆盖，右击确认实体建造。"):"越界 "+outside.cardinality()+" 格，请补水晶或移近。")+
                " 潜行右击切换 17 / 32 / 33 格。");
        }
        void coverage(){
            var live=crystals.stream().filter(at->valid(at,2)).toList();
            outside.clear();BlockPos center=center();
            for(int i=0;i<WarpLayout.CELLS.length;i++){
                var cell=WarpLayout.CELLS[i];
                int x=center.getX()+Blueprint.rotatedX(turns,cell.x(),cell.z());
                int z=center.getZ()+Blueprint.rotatedZ(turns,cell.x(),cell.z());
                if(WarpLayout.inRange(x-worldPosition.getX(),z-worldPosition.getZ(),32))continue;
                boolean covered=false;
                for(var crystal:live)if(WarpLayout.inRange(x-crystal.getX(),z-crystal.getZ(),24)){covered=true;break;}
                if(!covered)outside.set(i);
            }
        }
        void action(Player p){
            if(busy()){say(p,"演出进行中。");return;}
            if(p.isShiftKeyDown()){
                if(stage==Stage.STILL){say(p,"请先右击回收投影。");return;}
                distance=distance==17?32:distance==32?33:17;
                stage=Stage.PLAN;coverage();report(p);
            }else if(stage==Stage.OFF){
                stage=Stage.PLAN;coverage();report(p);
            }else if(stage==Stage.PLAN){
                coverage();
                if(!outside.isEmpty())report(p);
                else if(link!=null&&!valid(link,1)){
                    link=null;say(p,"链接站不可用。已解除模拟链接，再次确认可独立演示。");
                }else{
                    stage=Stage.IN;started=level.getGameTime();
                    say(p,(link==null?"独立演示":"链接站模拟供料")+" · 仅投影，无碰撞、扣费或产出。");
                }
            }else{
                stage=Stage.OUT;started=level.getGameTime();say(p,"逆向回收投影。");
            }
            sync();
        }
        void step(){
            long now=level.getGameTime();
            if(busy()&&(now<started||now-started>=44)){
                if(pending!=null){WarpSurvival.complete(this);return;}
                stage=stage==Stage.IN?Stage.STILL:Stage.OFF;sync();
            }else if(stage==Stage.PLAN&&!crystals.isEmpty()&&now%20==0){
                var old=(BitSet)outside.clone();coverage();if(!outside.equals(old))sync();
            }
        }
        void sync(){setChanged();level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);}
        @Override public AABB getRenderBoundingBox(){return new AABB(worldPosition).inflate(52,65,52);}
        @Override public boolean onlyOpCanSetNbt(){return true;}
        @Override public CompoundTag getUpdateTag(){
            var t=new CompoundTag();t.putInt("Dir",turns);t.putInt("Distance",distance);
            t.putInt("Stage",stage.ordinal());t.putLong("Start",started);t.putLongArray("Outside",outside.toLongArray());return t;
        }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
        @Override protected void saveAdditional(CompoundTag t){
            super.saveAdditional(t);t.merge(getUpdateTag());
            // Never resume an unpaid animation or turn it into a creative display on reload.
            if(pending!=null)t.putInt("Stage",Stage.PLAN.ordinal());
            if(owner!=null)t.putUUID("Owner",owner);
            if(link!=null)t.putLong("Link",link.asLong());t.putLongArray("Crystals",crystals.stream().mapToLong(BlockPos::asLong).toArray());
        }
        @Override public void load(CompoundTag t){
            super.load(t);turns=t.getInt("Dir")&3;distance=switch(t.getInt("Distance")){case 32->32;case 33->33;default->17;};
            int phase=t.getInt("Stage");stage=phase>=0&&phase<Stage.values().length?Stage.values()[phase]:Stage.OFF;
            started=t.getLong("Start");outside.clear();outside.or(BitSet.valueOf(t.getLongArray("Outside")));
            owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;link=t.contains("Link")?BlockPos.of(t.getLong("Link")):null;
            crystals.clear();for(long v:t.getLongArray("Crystals"))if(crystals.size()<4)crystals.add(BlockPos.of(v));
        }
    }
}

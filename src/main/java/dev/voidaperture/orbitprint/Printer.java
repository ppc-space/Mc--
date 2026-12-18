package dev.voidaperture.orbitprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.registries.ForgeRegistries;
import static dev.voidaperture.orbitprint.Blueprint.*;

/** The server is the sole authority for inventory, membership and formation. */
public final class Printer extends BlockEntity {
    enum Phase { IDLE, PREVIEW, PRINTING, PAUSED, FORMED }
    Phase phase=Phase.IDLE;
    final BitSet built=new BitSet(SIZE);
    UUID station=UUID.randomUUID();
    private UUID owner;
    long formedAt;
    private long nextCheck;
    private boolean checked;
    Printer(BlockPos pos,BlockState state){super(OrbitPrint.printerType,pos,state);}
    @Override public boolean onlyOpCanSetNbt(){return true;}
    @Override public AABB getRenderBoundingBox(){return new AABB(worldPosition).inflate(19,124,31);}
    // 核心在南侧塔脚。把以中轴为原点的蓝图向北平移 14 格，让成型后的核心仍可交互。
    static BlockPos target(BlockPos origin,int index){
        Cell c=PLAN.get(index);return origin.offset(c.x(),c.y(),c.z()-14);
    }
    BlockPos target(int index){return target(worldPosition,index);}
    static Item item(Material m){
        Item i=ForgeRegistries.ITEMS.getValue(OrbitPrint.id(m.path));return i==Items.AIR?null:i;
    }
    void claim(Player p){if(owner==null){owner=p.getUUID();setChanged();}}
    private CompoundTag display(CompoundTag t){
        t.putString("Phase",phase.name());t.putLongArray("Built",built.toLongArray());t.putLong("FormedAt",formedAt);return t;
    }
    @Override public CompoundTag getUpdateTag(){return display(new CompoundTag());}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override protected void saveAdditional(CompoundTag t){
        super.saveAdditional(t);display(t);t.putUUID("Station",station);if(owner!=null)t.putUUID("Owner",owner);
    }
    @Override public void load(CompoundTag t){
        super.load(t);
        try{phase=Phase.valueOf(t.getString("Phase"));}catch(IllegalArgumentException e){phase=Phase.IDLE;}
        built.clear();built.or(BitSet.valueOf(t.getLongArray("Built")));built.clear(SIZE,Math.max(SIZE,built.length()));
        formedAt=t.getLong("FormedAt");
        if(t.hasUUID("Station"))station=t.getUUID("Station");
        if(t.hasUUID("Owner"))owner=t.getUUID("Owner");
        checked=false;nextCheck=0;
    }
    private void sync(){
        setChanged();level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    private void tell(Player p,String msg){
        if(p!=null)p.displayClientMessage(Component.literal("穹轨折向阵 · "+msg),false);
    }
    private void pause(Player p,String why){
        phase=Phase.PAUSED;sync();tell(p,why+"。处理后右键核心续打。");
    }
    private int[] count(Player p){
        int[] have=new int[3];
        for(var m:Material.values()){
            Item it=item(m);
            if(it!=null)for(ItemStack stack:p.getInventory().items)
                if(!stack.isEmpty()&&stack.is(it)&&!stack.hasTag())have[m.ordinal()]+=stack.getCount();
        }
        return have;
    }
    private void status(Player p){
        int[] need=remaining(built),have=count(p);
        StringJoiner msg=new StringJoiner("  ");
        for(var m:Material.values()){
            int k=m.ordinal();
            msg.add(m.label+" "+have[k]+"/"+need[k]+(have[k]<need[k]?"（缺 "+(need[k]-have[k])+"）":""));
        }
        tell(p,"已打印 "+built.cardinality()+"/"+SIZE+"　背包/所需　"+msg);
    }
    private boolean loaded(){
        for(int x:new int[]{-14,0,14})for(int z:new int[]{-28,-14,0})
            if(!level.hasChunkAt(worldPosition.offset(x,0,z)))return false;
        return true;
    }
    private boolean ours(int index){
        BlockPos at=target(index);
        return level.getBlockState(at).is(OrbitPrint.part)&&level.getBlockEntity(at) instanceof Member m&&m.belongs(this,index);
    }
    /** Scan all cells even if a gap is found. Repairs may have holes in arbitrary positions. */
    private String inspect(Player applicant){
        if(!loaded())return "请先加载完整施工区域";
        built.clear();String problem=null;
        for(int i=0;i<SIZE;i++){
            BlockPos at=target(i);
            if(ours(i)){built.set(i);continue;}
            if(problem==null)problem=blocked(at,applicant);
        }
        checked=true;return problem;
    }
    private String blocked(BlockPos at,Player p){
        if(level.isOutsideBuildHeight(at)||!level.getWorldBorder().isWithinBounds(at))return "超出建造边界 "+at.toShortString();
        if(!level.getBlockState(at).isAir())return "有方块阻挡 "+at.toShortString();
        if(p!=null&&(!p.mayBuild()||!level.mayInteract(p,at)))return "没有施工权限 "+at.toShortString();
        return null;
    }
    void use(Player p){
        if(!p.mayBuild()||!level.mayInteract(p,worldPosition))return;
        claim(p);
        if(!p.getUUID().equals(owner)){tell(p,"仅放置者可以操作");return;}
        if(phase==Phase.PRINTING){pause(p,"已暂停");return;}
        String problem=inspect(p);
        if(problem!=null){pause(p,problem);return;}
        if(built.cardinality()==SIZE){form(p);return;}
        if(p.isShiftKeyDown()){
            phase=Phase.IDLE;sync();tell(p,"已收起投影，已打印部分保留");return;
        }
        status(p);
        if(phase==Phase.IDLE||phase==Phase.FORMED){
            phase=Phase.PREVIEW;sync();tell(p,"投影已展开，向北 28 格。再次右键打印，潜行右键收起。");return;
        }
        for(Material m:Material.values())if(item(m)==null){pause(p,"找不到材料 "+m.path);return;}
        if(!enough(remaining(built),count(p))){pause(p,"材料不足，未扣料");return;}
        phase=Phase.PRINTING;sync();tell(p,"开始打印，右键可暂停。请留在核心 32 格内。");
    }
    private void form(Player p){
        if(phase!=Phase.FORMED){formedAt=level.getGameTime();tell(p,"结构核验通过，已切换为整机模型");}
        phase=Phase.FORMED;nextCheck=level.getGameTime()+40;sync();
    }
    void damaged(int i){
        built.clear(i);phase=Phase.PAUSED;sync();
    }
    void step(ServerLevel w){
        if(phase==Phase.FORMED){
            if(w.getGameTime()<nextCheck)return;
            nextCheck=w.getGameTime()+40;
            if(!loaded())return;
            inspect(null);
            if(built.cardinality()!=SIZE)pause(w.getPlayerByUUID(owner),"检测到结构缺件");
            return;
        }
        if(phase!=Phase.PRINTING)return;
        Player p=owner==null?null:w.getPlayerByUUID(owner);
        if(p==null||p.distanceToSqr(worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5)>1024){
            pause(p,"玩家离开施工范围");return;
        }
        if(!loaded()){pause(p,"施工区块未加载");return;}
        if(!checked){
            // 从世界重新读取构件归属，避免仅凭缓存进度认定结构完整。
            String error=inspect(p);if(error!=null){pause(p,error);return;}
            if(!enough(remaining(built),count(p))){pause(p,"剩余材料不足");return;}
        }
        for(int n=0;n<BATCH;n++){
            int i=built.nextClearBit(0);
            if(i>=SIZE)break;
            String error=place(w,p,i);
            if(error!=null){pause(p,error);return;}
            built.set(i);
        }
        if(built.cardinality()==SIZE){
            // 从世界重新读取构件归属，避免仅凭缓存进度认定结构完整。
            String error=inspect(p);
            if(error==null&&built.cardinality()==SIZE)form(p);else pause(p,error==null?"结构有缺口":error);
        }else if(w.getGameTime()%3==0)sync();else setChanged();
    }
    private String place(ServerLevel w,Player p,int i){
        BlockPos at=target(i);
        String why=blocked(at,p);if(why!=null)return why;
        BlockState state=OrbitPrint.part.defaultBlockState();
        if(!w.isUnobstructed(state,at,CollisionContext.empty()))return "实体占位 "+at.toShortString();
        Item required=item(PLAN.get(i).material());
        var slots=p.getInventory().items;
        int k=0;
        while(k<slots.size()&&!acceptable(slots.get(k),required))k++;
        if(k==slots.size())return "背包中的"+PLAN.get(i).material().label+"不足";
        // 先保存现场。只有放置事件通过且背包仍有原材料时才扣料，否则在 finally 中恢复。
        BlockSnapshot before=BlockSnapshot.create(w.dimension(),w,at);
        if(!w.setBlock(at,state,Block.UPDATE_CLIENTS))return "无法放置 "+at.toShortString();
        boolean committed=false;
        try{
            if(ForgeEventFactory.onBlockPlace(p,before,Direction.UP))return "施工被保护规则阻止 "+at.toShortString();
            if(isRemoved()||phase!=Phase.PRINTING||!(w.getBlockEntity(at) instanceof Member member)
                    ||!acceptable(slots.get(k),required))return "施工状态已变化";
            member.bind(this,i);slots.get(k).shrink(1);p.getInventory().setChanged();committed=true;
            return null;
        }finally{
            if(!committed&&w.getBlockState(at).is(OrbitPrint.part))before.restore(true,false);
        }
    }
    private static boolean acceptable(ItemStack s,Item it){return it!=null&&!s.isEmpty()&&s.is(it)&&!s.hasTag();}
    void dismantle(){
        int[] refund=new int[3];
        for(int i=0;i<SIZE;i++){
            BlockPos at=target(i);
            if(!level.hasChunkAt(at)||!ours(i))continue;
            Member m=(Member)level.getBlockEntity(at);
            boolean paid=m.reclaim();
            if(level.removeBlock(at,false)){if(paid)refund[PLAN.get(i).material().ordinal()]++;}
            else if(paid)m.bind(this,i);
        }
        for(Material mat:Material.values()){
            Item it=item(mat);int left=refund[mat.ordinal()];
            if(it==null)continue;
            while(left>0){
                int n=Math.min(left,it.getMaxStackSize());
                Block.popResource(level,worldPosition,new ItemStack(it,n));left-=n;
            }
        }
    }
}

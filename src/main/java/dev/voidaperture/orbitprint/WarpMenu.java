package dev.voidaperture.orbitprint;

import java.util.*;
import dev.voidaperture.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraftforge.registries.ForgeRegistries;
import static dev.voidaperture.orbitprint.WarpOrder.BILL;

final class WarpMenu extends AbstractContainerMenu {
    static MenuType<WarpMenu> prismType;
    static final int BAG_X=80,BAG_Y=157,EXT=WarpMenu.PART_COUNT+6;
    static int bagY(int row){return BAG_Y+row*18+(row==3?3:0);}
    static final int POWER=16,STATE=17,NOTICE=18,FOUND=19,KIND=35,SLOT=36,UPGRADE=37,RANK=38,LOW=39,HIGH=40,PHASE=41,PREVIEW=42,CORE=43,HEADING=49,PAGE=50,LINK=51,OUTSIDE=52,TX=53,SX=TX+6,PAIR=SX+6,INDUSTRY=PAIR+1,LIFT=INDUSTRY+1,PART_COUNT=LIFT+1;
    private final SimpleContainerData data;
    private final Player viewer;
    private final WarpPreview.Node node;
    private int notice,page;
    private WarpKind viewedKind;
    private int viewedSlot;
    private void rememberSelection(){viewedKind=node.kind;viewedSlot=node.slot;}
    private boolean changedSelection(){return page==1&&(node.kind!=viewedKind||node.slot!=viewedSlot);}
    private boolean station(){return node.station();}
    private WarpPreview.Node store(ServerPlayer p){
        return !station()?node:WarpSurvival.linked(p.serverLevel(),p,node.link)
            &&node.getBlockPos().distSqr(node.link)<=256*256?(WarpPreview.Node)p.serverLevel().getBlockEntity(node.link):null;
    }
    private WarpKind indexedKind;
    private final Map<Item,Integer> ingredients=new IdentityHashMap<>();
    WarpMenu(int id,Inventory inv){this(id,inv,null);}
    private WarpMenu(int id,Inventory inv,WarpPreview.Node n){
        super(prismType,id);
        data=new SimpleContainerData(EXT+3);
        for(int row=0;row<4;row++)for(int col=0;col<9;col++)
            addSlot(new Slot(inv,(row==3?0:(row+1)*9)+col,BAG_X+18*col,bagY(row)));
        viewer=inv.player;node=n;if(n!=null)rememberSelection();
        if(n!=null&&station())page=viewer.isShiftKeyDown()||!viewer.isCreative()&&n.rank==0&&n.getLevel().dimension()!=dev.voidaperture.hollow.HollowGate.KEY?2:n.target!=null?1:0;

        addDataSlots(data);refresh();
    }
    static void open(ServerPlayer p,WarpPreview.Node n){
        p.openMenu(new SimpleMenuProvider((id,inv,v)->new WarpMenu(id,inv,n),
            Component.literal(n.station()?"折跃站 · 虚空棱镜":"链接站")));
    }
    int value(int i){return data.get(i);}
    static Item item(WarpKind kind,int i){return ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(kind.ingredient(i).id()));}
    static boolean plain(ItemStack stack){
        return !stack.isEmpty()&&!stack.hasTag()&&stack.save(new CompoundTag()).getCompound("ForgeCaps").isEmpty()
            &&MachineBoundary.mayHaul(stack);
    }
    private int[] inventory(){
        if(indexedKind!=node.kind){
            indexedKind=node.kind;
            ingredients.clear();
            for(int i=0;i<BILL.size();i++)if(indexedKind.required(i)>0)ingredients.put(item(indexedKind,i),i);
        }
        int[] result=new int[BILL.size()];
        for(var stack:viewer.getInventory().items){
            Integer i=ingredients.get(stack.getItem());
            if(i!=null&&plain(stack))result[i]+=stack.getCount();
        }
        return result;
    }
    private static WarpPreview.Node selectedStation(ServerPlayer p,WarpPreview.Node node){
        var w=p.serverLevel();
        var key=p.getPersistentData().getCompound(WarpPreview.SELECT);
        if(!key.contains("Pos")||!w.dimension().location().toString().equals(key.getString("Dim")))return null;
        var at=net.minecraft.core.BlockPos.of(key.getLong("Pos"));
        return at.distSqr(node.getBlockPos())<=256*256&&w.hasChunkAt(at)
            &&w.getBlockEntity(at) instanceof WarpPreview.Node master
            &&master.station()&&master.allowed(p)?master:null;
    }
    private void refresh(){
        if(node==null||!(viewer instanceof ServerPlayer p)||!stillValid(p))return;
        if(changedSelection()){page=0;notice=0;}
        var w=p.serverLevel();var pos=node.getBlockPos();
        data.set(INDUSTRY,FoldWorldProfile.industry(w)?1:0);
        if(!station()){
            var master=selectedStation(p,node);
            data.set(PAIR,master==null?0:pos.equals(master.link)?2:master.busy()||master.stage==WarpPreview.Stage.AIM?3:1);
        }
        data.set(KIND,node.kind.ordinal());data.set(SLOT,node.slot);data.set(NOTICE,notice);
        data.set(PREVIEW,p.isCreative()?1:0);data.set(PAGE,page);
        if(node.station()){
            data.set(UPGRADE,1);data.set(RANK,node.rank);data.set(PHASE,node.stage.ordinal());data.set(HEADING,node.turns);
            long mask=WarpUpgrade.filled(w,node,p);
            for(int i=0;i<3;i++)data.set(EXT+i,(int)(mask>>>(24+12*i))&4095);
            data.set(LIFT,node.lift==null?0:node.lift.layer());
            if(page==2)for(int i=0;i<6;i++)data.set(PART_COUNT+i,StationLift.count(p,i));
            data.set(LOW,(int)mask&4095);data.set(HIGH,(int)(mask>>>12)&4095);data.set(OUTSIDE,node.outside.cardinality());
            int[] stationCoords={pos.getX(),pos.getY(),pos.getZ()};
            for(int i=0;i<3;i++){data.set(SX+i*2,stationCoords[i]&32767);data.set(SX+i*2+1,stationCoords[i]>>15);}
            var target=node.center();int[] xyz={target.getX(),target.getY(),target.getZ()};
            for(int i=0;i<3;i++){data.set(TX+i*2,xyz[i]&32767);data.set(TX+i*2+1,xyz[i]>>15);}
            var store=store(p);data.set(LINK,store==null?0:1);
            if(store==null){
                int[] bag=inventory();
                for(int i=0;i<BILL.size();i++){data.set(i,0);data.set(FOUND+i,bag[i]);}
                data.set(STATE,0);data.set(POWER,0);return;}
            pos=store.getBlockPos();
        }
        var e=WarpBook.get(w).account(pos,p.getUUID(),node.kind,node.slot);
        if(e!=null&&e.core!=null){
            int[] coords={e.core.getX(),e.core.getY(),e.core.getZ()};
            for(int i=0;i<3;i++){data.set(CORE+2*i,coords[i]&32767);data.set(CORE+2*i+1,coords[i]>>15);}
        }
        int status=e==null||e.interrupted?5:e.pending!=null?4:e.order.stage==WarpOrder.Stage.DEPLOYED?2:
            e.order.stage==WarpOrder.Stage.SEALED?3:e.order.ready()?1:0;
        data.set(STATE,status);data.set(NOTICE,notice);
        data.set(POWER,Math.min(4800,FoldEnergy.availableAt(w,pos,p.getUUID())));
        int[] bag=inventory();
        for(int i=0;i<BILL.size();i++){data.set(i,e==null?0:e.order.count(i));data.set(FOUND+i,bag[i]);}
    }
    @Override public boolean stillValid(Player p){
        if(node==null)return p.level().isClientSide;
        return p==viewer&&p instanceof ServerPlayer sp&&(sp.isCreative()||WarpSurvival.survival(sp))
            &&node.getLevel()==p.level()&&!node.isRemoved()&&node.allowed(p)&&p.isAlive()
            &&node.getBlockPos().distToCenterSqr(p.position())<=36&&p.level().hasChunkAt(node.getBlockPos())
            &&p.level().getBlockEntity(node.getBlockPos())==node&&(node.getBlockState().is(WarpPreview.DEVICES[1])||node.station());
    }
    @Override public void broadcastChanges(){refresh();super.broadcastChanges();}
    @Override public ItemStack quickMoveStack(Player p,int slot){
        if(slot<0||slot>=slots.size())return ItemStack.EMPTY;
        Slot from=slots.get(slot);
        var stack=from.getItem();var copy=stack.copy();
        if(stack.isEmpty()||!moveItemStackTo(stack,slot<27?27:0,slot<27?36:27,false))return ItemStack.EMPTY;
        if(stack.isEmpty())from.set(ItemStack.EMPTY);else from.setChanged();
        from.onTake(p,stack);
        return copy;
    }
    @Override public boolean clickMenuButton(Player player,int action){
        if(!(player instanceof ServerPlayer p)||p.containerMenu!=this||!stillValid(p)||action<0||action>24&&WarpKind.selected(action)==null)return false;
        var world=p.serverLevel();var link=node.getBlockPos();var book=WarpBook.get(world);
        if(changedSelection()){broadcastChanges();return false;}
        if(action==19){
            if(station()||page!=0)return false;
            var master=selectedStation(p,node);
            if(master==null||master.busy()||master.stage==WarpPreview.Stage.AIM||link.equals(master.link))return false;
            master.bind(p,link,1);
            broadcastChanges();
            return link.equals(master.link);
        }
        if(action==10||action==11&&station()){
            page=action==10?0:2;broadcastChanges();return true;
        }
        if(action==7&&station()){node.rangeVisible=!node.rangeVisible;node.sync();broadcastChanges();return true;}
        if(station()&&node.stage==WarpPreview.Stage.AIM)return false;
        var selected=WarpKind.selected(action);
        if(selected!=null||action==4||action==5){
            if(station()&&node.busy()||action>=12&&page!=0||action<12&&page!=1)return false;
            var k=selected!=null?selected:node.kind;
            int slot=k!=node.kind?0:Math.max(0,Math.min(WarpBook.MAX_SLOT,node.slot+(action==4?-1:action==5?1:0)));
            if(node.kind!=k||node.slot!=slot){
                if(station())node.clearTarget();
                node.kind=k;node.slot=slot;node.sync();
                var store=store(p);
                if(store!=null&&store!=node){store.kind=k;store.slot=slot;store.sync();}
            }
            rememberSelection();page=1;notice=0;broadcastChanges();return true;
        }
        if(station()){
            if(node.busy())return false;
            if(action>=20){
                if(page!=2||!getCarried().isEmpty())return false;
                return StationLift.start(node,p,action-19);
            }else if(page!=1&&!(page==0&&action==8))return false;
            else if(action==9){
                if(node.stage==WarpPreview.Stage.STILL){node.stage=WarpPreview.Stage.OUT;node.started=world.getGameTime();}
                else node.clearTarget();
            }else if(action==8){
                node.turns=(node.turns+1)&3;
                if(node.stage==WarpPreview.Stage.PLAN){node.coverage();node.stage=WarpPreview.Stage.PROJECT;node.started=world.getGameTime();}
            }else if(action==17){
                if(node.kind.hollowOnly()&&!HollowAssembly.local(world,node.kind))return false;
                if(!p.isCreative()&&!HollowAssembly.local(world,node.kind)&&(node.rank<1||WarpUpgrade.complete(node.plan(),WarpUpgrade.filled(world,node,p))<1))return false;
                if(node.follow()){node.clearTarget();node.sync();broadcastChanges();return false;}
                node.clearTarget();node.rangeVisible=true;node.operator=p.getUUID();node.stage=WarpPreview.Stage.AIM;node.started=world.getGameTime();
                node.sync();p.closeContainer();
                WarpPreview.say(p,"移动准星选择地基中心 · 右键锁定 · 潜行右键取消");return true;
            }else if(action==18&&node.stage==WarpPreview.Stage.PLAN&&node.target!=null){
                if(node.follow()){node.clearTarget();node.sync();broadcastChanges();return false;}
                p.closeContainer();
                if(p.isCreative()||HollowAssembly.local(world,node.kind)){
                    node.coverage();
                    if(!node.outside.isEmpty()){node.report(p);return false;}
                    WarpSurvival.direct(node,p);
                }else WarpSurvival.start(node,p);
                return true;
            }else return false;
            node.sync();broadcastChanges();return true;
        }
        if(page!=1||p.isCreative()||action>1)return false;
        var entry=book.account(link,p.getUUID(),node.kind,node.slot);
        if(entry==null||entry.locked()||entry.order.stage!=WarpOrder.Stage.MATERIALS)return false;
        var prior=entry.order;
        List<ItemStack> slots=new ArrayList<>();
        for(var stack:p.getInventory().items)slots.add(stack.copy());
        WarpOrder next;
        if(action==0){
            if(node.kind.hollowOnly()||HollowAssembly.local(world,node.kind))return false;
            if(!FoldWorldProfile.industry(world)){notice=4;return false;}
            next=prior.submit(inventory());
            if(Arrays.equals(prior.amounts(),next.amounts())){notice=2;return false;}
            for(int i=0;i<BILL.size();i++){
                int remaining=next.count(i)-prior.count(i);
                if(remaining==0)continue;
                for(var stack:slots)if(stack.is(item(prior.kind,i))&&plain(stack)){
                    int n=Math.min(remaining,stack.getCount());stack.shrink(n);remaining-=n;
                    if(remaining==0)break;
                }
                if(remaining!=0)return false;
            }
        }else{
            if(prior.empty())return false;
            for(int i=0;i<BILL.size();i++)if(prior.count(i)>0){
                var type=item(prior.kind,i);
                if(type==null||type==Items.AIR||!Printer.credit(slots,new ItemStack(type),prior.count(i))){
                    notice=3;return false;
                }
            }
            next=WarpOrder.fresh(p.getUUID(),node.kind);
        }
        book.begin(world,link,entry);
        var real=p.getInventory().items;
        for(int i=0;i<slots.size();i++)if(!ItemStack.matches(real.get(i),slots.get(i)))real.set(i,slots.get(i));
        p.getInventory().setChanged();entry.order=next;book.finish(link,entry);
        notice=action==0?1:5;
        p.inventoryMenu.broadcastChanges();broadcastChanges();return true;
    }
}

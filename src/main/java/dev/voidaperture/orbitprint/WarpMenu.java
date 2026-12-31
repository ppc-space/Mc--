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
import dev.voidaperture.orbitprint.WarpPreview.OrderFeed;

final class WarpMenu extends AbstractContainerMenu {
    static MenuType<WarpMenu> prismType;
    static final int BAG_X=80,BAG_Y=157,EXT=WarpMenu.PART_COUNT+6;
    static final int STORED=EXT+3;
    static int bagY(int row){return BAG_Y+row*18+(row==3?3:0);}
    static final int POWER=16,STATE=17,NOTICE=18,FOUND=19,KIND=35,SLOT=36,FEED=37,RANK=38,LOW=39,HIGH=40,PHASE=41,PREVIEW=42,CORE=43,HEADING=49,PAGE=50,OUTSIDE=51,TX=52,SX=TX+6,INDUSTRY=SX+6,LIFT=INDUSTRY+1,PART_COUNT=LIFT+1;
    private final SimpleContainerData data;
    private final Player viewer;
    private final WarpPreview.Node node;
    private int notice,page;
    private WarpKind viewedKind;
    private int viewedSlot;
    private void rememberSelection(){viewedKind=node.kind;viewedSlot=node.slot;}
    private boolean changedSelection(){return page==1&&(node.kind!=viewedKind||node.slot!=viewedSlot);}
    private WarpKind indexedKind;
    private final Map<Item,Integer> ingredients=new IdentityHashMap<>();
    WarpMenu(int id,Inventory inv){this(id,inv,null);}
    private WarpMenu(int id,Inventory inv,WarpPreview.Node n){
        super(prismType,id);
        data=new SimpleContainerData(STORED+1);
        for(int row=0;row<4;row++)for(int col=0;col<9;col++)
            addSlot(new Slot(inv,(row==3?0:(row+1)*9)+col,BAG_X+18*col,bagY(row)));
        viewer=inv.player;node=n;if(n!=null)rememberSelection();
        if(n!=null)page=viewer.isShiftKeyDown()||!viewer.isCreative()&&n.rank==0&&n.getLevel().dimension()!=dev.voidaperture.hollow.HollowGate.KEY?2:n.target!=null?1:0;

        addDataSlots(data);refresh();
    }
    static void open(ServerPlayer p,WarpPreview.Node n){
        p.openMenu(new SimpleMenuProvider((id,inv,v)->new WarpMenu(id,inv,n),
            Component.literal("折跃站 · 虚空棱镜")));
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
    private void refresh(){
        if(node==null||!(viewer instanceof ServerPlayer p)||!stillValid(p))return;
        if(changedSelection()){page=0;notice=0;}
        var w=p.serverLevel();var pos=node.getBlockPos();
        data.set(INDUSTRY,FoldWorldProfile.industry(w)?1:0);
        data.set(FEED,node.feed==OrderFeed.AUTO?1:0);
        data.set(STORED,node.power.amount());
        data.set(KIND,node.kind.ordinal());data.set(SLOT,node.slot);data.set(NOTICE,notice);
        data.set(PREVIEW,p.isCreative()?1:0);data.set(PAGE,page);
        data.set(RANK,node.rank);data.set(PHASE,node.stage.ordinal());data.set(HEADING,node.turns);
        long mask=WarpUpgrade.filled(w,node,p);
        for(int i=0;i<3;i++)data.set(EXT+i,(int)(mask>>>(24+12*i))&4095);
        data.set(LIFT,node.lift==null?0:node.lift.layer());
        if(page==2)for(int i=0;i<6;i++)data.set(PART_COUNT+i,StationLift.count(p,i));
        data.set(LOW,(int)mask&4095);data.set(HIGH,(int)(mask>>>12)&4095);data.set(OUTSIDE,node.outside.cardinality());
        int[] stationCoords={pos.getX(),pos.getY(),pos.getZ()};
        for(int i=0;i<3;i++){data.set(SX+i*2,stationCoords[i]&32767);data.set(SX+i*2+1,stationCoords[i]>>15);}
        var target=node.center();int[] xyz={target.getX(),target.getY(),target.getZ()};
        for(int i=0;i<3;i++){data.set(TX+i*2,xyz[i]&32767);data.set(TX+i*2+1,xyz[i]>>15);}
        var e=WarpBook.get(w).account(pos,p.getUUID(),node.kind,node.slot);
        if(e!=null&&e.core!=null){
            int[] coords={e.core.getX(),e.core.getY(),e.core.getZ()};
            for(int i=0;i<3;i++){data.set(CORE+2*i,coords[i]&32767);data.set(CORE+2*i+1,coords[i]>>15);}
        }
        int status=e==null||e.interrupted?5:e.pending!=null?4:e.order.stage==WarpOrder.Stage.DEPLOYED?2:
            e.order.stage==WarpOrder.Stage.SEALED?3:e.order.ready()?1:0;
        data.set(STATE,status);data.set(NOTICE,notice);
        data.set(POWER,Math.min(FoldEnergy.StationBuffer.CAPACITY,data.get(STORED)+FoldEnergy.availableAt(w,pos,p.getUUID())));
        int[] bag=inventory();
        for(int i=0;i<BILL.size();i++){data.set(i,e==null?0:e.order.count(i));data.set(FOUND+i,bag[i]);}
    }
    @Override public boolean stillValid(Player p){
        if(node==null)return p.level().isClientSide;
        return p==viewer&&p instanceof ServerPlayer sp&&(sp.isCreative()||WarpSurvival.survival(sp))
            &&node.getLevel()==p.level()&&!node.isRemoved()&&node.allowed(p)&&p.isAlive()
            &&node.getBlockPos().distToCenterSqr(p.position())<=36&&p.level().hasChunkAt(node.getBlockPos())
            &&p.level().getBlockEntity(node.getBlockPos())==node&&node.station();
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
        var world=p.serverLevel();var stationPos=node.getBlockPos();var book=WarpBook.get(world);
        if(changedSelection()){broadcastChanges();return false;}
        if(action==10||action==11){
            page=action==10?0:2;broadcastChanges();return true;
        }
        if(action==7){node.rangeVisible=!node.rangeVisible;node.sync();broadcastChanges();return true;}
        if(node.stage==WarpPreview.Stage.AIM||node.busy())return false;
        var selected=WarpKind.selected(action);
        if(selected!=null||action==4||action==5){
            if(selected!=null?page!=0:page!=1)return false;
            var k=selected!=null?selected:node.kind;
            int slot=k!=node.kind?0:Math.max(0,Math.min(WarpBook.MAX_SLOT,node.slot+(action==4?-1:action==5?1:0)));
            if(node.kind!=k||node.slot!=slot){
                node.clearTarget();node.kind=k;node.slot=slot;node.feed=OrderFeed.NONE;
            }
            if(!p.isCreative()&&node.feed==OrderFeed.NONE&&!k.hollowOnly()&&!HollowAssembly.local(world,k))
                node.feed=OrderFeed.AUTO;
            node.sync();
            rememberSelection();page=1;notice=0;broadcastChanges();return true;
        }
        if(action>=7){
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
                node.clearTarget();node.rangeVisible=true;node.operator=p.getUUID();node.stage=WarpPreview.Stage.AIM;node.started=world.getGameTime();
                node.sync();p.closeContainer();
                WarpPreview.say(p,"移动准星选择地基中心 · 右键锁定 · 潜行右键取消");return true;
            }else if(action==18&&node.stage==WarpPreview.Stage.PLAN&&node.target!=null){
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
        if(page!=1||p.isCreative()||action>2||!getCarried().isEmpty()||node.kind.hollowOnly()||HollowAssembly.local(world,node.kind))return false;
        var entry=book.account(stationPos,p.getUUID(),node.kind,node.slot);
        if(entry==null||entry.locked()||entry.order.stage!=WarpOrder.Stage.MATERIALS)return false;
        if(action==2){
            node.feed=node.feed==OrderFeed.AUTO?OrderFeed.PAUSED:OrderFeed.AUTO;
            node.setChanged();notice=0;broadcastChanges();return true;
        }
        if(action==0){
            if(!FoldWorldProfile.industry(world)){notice=4;return false;}
            var inv=p.getInventory();
            if(WarpSupply.submit(world,entry,inv,inv.items.size(),Integer.MAX_VALUE)==0){notice=2;return false;}
            notice=1;
        }else{
            var prior=entry.order;
            if(prior.empty())return false;
            List<ItemStack> slots=new ArrayList<>();
            for(var stack:p.getInventory().items)slots.add(stack.copy());
            for(int i=0;i<BILL.size();i++)if(prior.count(i)>0){
                var type=item(prior.kind,i);
                if(type==null||type==Items.AIR||!Printer.credit(slots,new ItemStack(type),prior.count(i))){
                    notice=3;return false;
                }
            }
            book.begin(world,stationPos,entry);
            var real=p.getInventory().items;
            for(int i=0;i<slots.size();i++)if(!ItemStack.matches(real.get(i),slots.get(i)))real.set(i,slots.get(i));
            p.getInventory().setChanged();
            entry.order=WarpOrder.fresh(p.getUUID(),node.kind);book.finish(stationPos,entry);
            node.feed=OrderFeed.PAUSED;node.setChanged();notice=5;
        }
        p.inventoryMenu.broadcastChanges();broadcastChanges();return true;
    }
}

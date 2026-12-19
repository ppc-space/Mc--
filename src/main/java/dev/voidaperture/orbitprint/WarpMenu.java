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
import net.minecraft.world.level.GameType;
import net.minecraftforge.registries.ForgeRegistries;
import static dev.voidaperture.orbitprint.WarpOrder.BILL;

final class WarpMenu extends AbstractContainerMenu {
    static MenuType<WarpMenu> type;
    static final int POWER=16,STATE=17,NOTICE=18,FOUND=19;
    private final SimpleContainerData data=new SimpleContainerData(FOUND+BILL.size());
    private final Player viewer;
    private final WarpPreview.Node node;
    private int notice;
    WarpMenu(int id,Inventory inv){this(id,inv,null);}
    private WarpMenu(int id,Inventory inv,WarpPreview.Node n){
        super(type,id);viewer=inv.player;node=n;addDataSlots(data);refresh();
    }
    static void open(ServerPlayer p,WarpPreview.Node n){
        p.openMenu(new SimpleMenuProvider((id,inv,v)->new WarpMenu(id,inv,n),Component.literal("链接站")));
    }
    int value(int i){return data.get(i);}
    static Item item(int i){return ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(BILL.get(i).id()));}
    private static boolean plain(ItemStack stack){
        return !stack.isEmpty()&&!stack.hasTag()&&stack.save(new CompoundTag()).getCompound("ForgeCaps").isEmpty()
            &&MachineBoundary.mayHaul(stack);
    }
    private int[] inventory(){
        int[] result=new int[BILL.size()];
        for(var stack:viewer.getInventory().items)if(plain(stack)){
            for(int i=0;i<result.length;i++)if(stack.is(item(i))){result[i]+=stack.getCount();break;}
        }
        return result;
    }
    private void refresh(){
        if(node==null||!(viewer instanceof ServerPlayer p)||!stillValid(p))return;
        var w=p.serverLevel();var pos=node.getBlockPos();
        var e=WarpBook.get(w).account(pos,p.getUUID());
        int status=e==null||e.interrupted?5:e.pending!=null?4:e.order.stage==WarpOrder.Stage.DEPLOYED?2:
            e.order.stage==WarpOrder.Stage.SEALED?3:e.order.ready()?1:0;
        data.set(STATE,status);data.set(NOTICE,notice);
        data.set(POWER,Math.min(4800,FoldEnergy.availableAt(w,pos,p.getUUID())));
        int[] bag=inventory();
        for(int i=0;i<BILL.size();i++){data.set(i,e==null?0:e.order.count(i));data.set(FOUND+i,bag[i]);}
    }
    @Override public boolean stillValid(Player p){
        if(node==null)return p.level().isClientSide;
        return p==viewer&&p instanceof ServerPlayer sp&&sp.gameMode.getGameModeForPlayer()==GameType.SURVIVAL
            &&node.getLevel()==p.level()&&!node.isRemoved()&&node.allowed(p)&&p.isAlive()
            &&node.getBlockPos().distToCenterSqr(p.position())<=36&&p.level().hasChunkAt(node.getBlockPos())
            &&p.level().getBlockEntity(node.getBlockPos())==node&&node.getBlockState().is(WarpPreview.DEVICES[1]);
    }
    @Override public void broadcastChanges(){refresh();super.broadcastChanges();}
    @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
    @Override public boolean clickMenuButton(Player player,int action){
        if(!(player instanceof ServerPlayer p)||p.containerMenu!=this||!stillValid(p)||(action!=0&&action!=1))return false;
        var world=p.serverLevel();var link=node.getBlockPos();var book=WarpBook.get(world);
        var entry=book.account(link,p.getUUID());
        if(entry==null||entry.locked()||entry.order.stage!=WarpOrder.Stage.MATERIALS)return false;
        var prior=entry.order;
        List<ItemStack> slots=new ArrayList<>();
        for(var stack:p.getInventory().items)slots.add(stack.copy());
        WarpOrder next;
        if(action==0){
            if(!FoldWorldProfile.industry(world)){notice=4;return false;}
            next=prior.submit(inventory());
            if(Arrays.equals(prior.amounts(),next.amounts())){notice=2;return false;}
            for(int i=0;i<BILL.size();i++){
                int remaining=next.count(i)-prior.count(i);
                if(remaining==0)continue;
                for(var stack:slots)if(stack.is(item(i))&&plain(stack)){
                    int n=Math.min(remaining,stack.getCount());stack.shrink(n);remaining-=n;
                    if(remaining==0)break;
                }
                if(remaining!=0)return false;
            }
        }else{
            if(prior.empty())return false;
            for(int i=0;i<BILL.size();i++)if(prior.count(i)>0){
                var type=item(i);
                if(type==null||type==Items.AIR||!Printer.credit(slots,new ItemStack(type),prior.count(i))){
                    notice=3;return false;
                }
            }
            next=WarpOrder.fresh(p.getUUID());
        }
        book.begin(world,link,entry);
        var real=p.getInventory().items;
        for(int i=0;i<slots.size();i++)if(!ItemStack.matches(real.get(i),slots.get(i)))real.set(i,slots.get(i));
        p.getInventory().setChanged();entry.order=next;book.finish(link,entry);
        notice=action==0?1:5;
        p.inventoryMenu.broadcastChanges();broadcastChanges();return true;
    }
}

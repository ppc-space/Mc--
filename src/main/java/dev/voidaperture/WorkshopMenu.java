package dev.voidaperture;

import java.util.List;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

final class WorkshopMenu extends AbstractContainerMenu {
    private final Workshop bench;
    private final Player viewer;
    private final SimpleContainerData data=new SimpleContainerData(12);
    WorkshopMenu(int id,Inventory inv){this(id,inv,null);}
    WorkshopMenu(int id,Inventory inv,Workshop block){
        super(Industry.MENU.get(),id);
        viewer=inv.player;bench=block;
        var contents=bench==null?new ItemStackHandler(Workshop.SIZE):bench.slots;
        for(int i=0;i<Workshop.SIZE;i++){
            final int index=i;
            addSlot(new SlotItemHandler(contents,i,i==6?201:13+i*25,66){
                @Override public boolean mayPlace(ItemStack stack){
                    if(index==Workshop.OUT)return false;
                    if(bench!=null)return bench.accepts(index,stack);
                    var inputs=inputs();return index<inputs.size()&&inputs.get(index).accepts(stack);
                }
                @Override public boolean mayPickup(Player player){
                    // The server commits inputs only at completion. A missing input stalls the queue.
                    return WorkshopMenu.this.stillValid(player);
                }
                @Override public void setChanged(){
                    super.setChanged();
                    if(bench!=null)bench.setChanged();
                }
            });
        }
        for(int r=0;r<3;r++)for(int i=0;i<9;i++)addSlot(new Slot(inv,9+9*r+i,38+18*i,145+18*r));
        for(int i=0;i<9;i++)addSlot(new Slot(inv,i,38+18*i,203));
        addDataSlots(data);sync();
    }
    private void sync(){if(bench!=null)for(int i=0;i<data.getCount();i++)data.set(i,bench.value(i));}
    int value(int i){return data.get(i);}
    String device(){return IndustryCatalog.MACHINES.get(Math.floorMod(value(0),IndustryCatalog.MACHINES.size()));}
    boolean generator(){return Workshop.GEN.equals(device());}
    List<Industry.Job> recipes(){return Industry.jobs().stream().filter(j->j.station().equals(device())).toList();}
    Industry.Job job(){var all=recipes();return all.isEmpty()?null:all.get(Math.floorMod(value(1),all.size()));}
    List<Industry.Part> inputs(){return generator()?List.of(new Industry.Part(FoldFuelGraph.FUEL,1)):job().inputs();}
    @Override public void broadcastChanges(){sync();super.broadcastChanges();}
    @Override public boolean stillValid(Player p){
        return viewer==p&&(bench==null?p.level().isClientSide:bench.canUse(p));
    }
    @Override public boolean clickMenuButton(Player p,int a){
        if(bench==null||p.containerMenu!=this||!stillValid(p)||!getCarried().isEmpty()||!bench.control(a))return false;
        broadcastChanges();return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int i){
        if(i<0||i>=slots.size()||!stillValid(p))return ItemStack.EMPTY;
        Slot source=slots.get(i);
        if(!source.hasItem()||!source.mayPickup(p))return ItemStack.EMPTY;
        var live=source.getItem();var original=live.copy();
        if(i<Workshop.SIZE){
            if(!moveItemStackTo(live,Workshop.SIZE,slots.size(),true))return ItemStack.EMPTY;
        }else{
            for(int n=0;n<Workshop.OUT&&!live.isEmpty();n++)
                if(slots.get(n).mayPlace(live))moveItemStackTo(live,n,n+1,false);
        }
        if(original.getCount()==live.getCount())return ItemStack.EMPTY;
        if(live.isEmpty())source.set(ItemStack.EMPTY);else source.setChanged();
        source.onTake(p,live);return original;
    }
}

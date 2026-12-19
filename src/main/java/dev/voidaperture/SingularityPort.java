package dev.voidaperture;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import static dev.voidaperture.SingularityBlocks.*;

/** Revocable single-face view. Never expose a sample extraction route or live stack. */
final class SingularityPort {
    private final WarehousePort host;
    private LazyOptional<IItemHandler> cap;
    private View binding;
    SingularityPort(WarehousePort host){this.host=host;}
    void invalidate(){
        var old=cap;cap=null;binding=null;
        if(old!=null)old.invalidate();
    }
    <T> LazyOptional<T> capability(Capability<T> key,Direction side){
        if(key!=ForgeCapabilities.ITEM_HANDLER||side==null||!(host.getLevel() instanceof ServerLevel l)
                ||!l.getServer().isSameThread())return LazyOptional.empty();
        var d=Singularity.get(l);var pos=host.getBlockPos();var a=d.claims.get(pos);
        if(a==null||!(a.left.equals(pos)||a.right.equals(pos))||Singularity.DIR[a.cells.get(pos).facing()]!=side)
            return LazyOptional.empty();
        if(binding==null||!binding.live()){
            invalidate();
            var fresh=new View(d,l,a,a.left.equals(pos));
            if(!fresh.valid())return LazyOptional.empty();
            binding=fresh;cap=LazyOptional.of(()->fresh);
        }
        return cap.cast();
    }
    private final class View implements IItemHandler{
        final Singularity registry;
        final ServerLevel world;
        final Singularity.Station station;
        final boolean in;
        final long revision;
        View(Singularity r,ServerLevel l,Singularity.Station a,boolean input){
            registry=r;world=l;station=a;in=input;revision=a.revision;
        }
        boolean valid(){
            var pos=host.getBlockPos();
            return world.getServer().isSameThread()&&!host.isRemoved()&&world==host.getLevel()
                &&station.revision==revision&&station.phase==Phase.WHITE&&PRODUCTION.get()
                &&registry.claims.get(pos)==station&&registry.ready(world,station)&&world.getBlockEntity(pos)==host
                &&(station.specimen==null||Singularity.sample(station.stack(1)));
        }
        boolean live(){return binding==this&&valid();}
        public int getSlots(){return in?1:9;}
        public int getSlotLimit(int slot){return slot<0||slot>=getSlots()?0:in?1:64;}
        public ItemStack getStackInSlot(int slot){
            if(slot<0||slot>=getSlots()||!live())return ItemStack.EMPTY;
            return station.stack(in?1:station.line.extract(slot,64,true));
        }
        public boolean isItemValid(int slot,ItemStack stack){
            return in&&slot==0&&live()&&station.specimen==null&&Singularity.sample(stack);
        }
        public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){
            if(!isItemValid(slot,stack))return stack;
            if(!simulate){station.specimen=stack.getItem();registry.setDirty();}
            return stack.getCount()==1?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-1);
        }
        public ItemStack extractItem(int slot,int count,boolean simulate){
            if(AutoOutput.busy()||in||!live())return ItemStack.EMPTY;
            int n=station.line.extract(slot,count,simulate);
            if(!simulate&&n>0)registry.setDirty();
            return station.stack(n);
        }
    }
}

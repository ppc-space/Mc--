package dev.voidaperture;

import dev.voidaperture.projection.ProjectionBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

final class R2Grid extends AbstractContainerMenu {
    // Only vanilla block items, sorted by registry key, no real inventory or NBT in the grid.
    static final List<Item> PALETTE=ForgeRegistries.ITEMS.getEntries().stream()
        .filter(e->e.getKey().location().getNamespace().equals("minecraft")&&e.getValue() instanceof BlockItem)
        .sorted(Comparator.comparing(e->e.getKey().location().toString())).map(Map.Entry::getValue).toList();
    static final class Record {
        final int[] cells=new int[4096];
        int changes;long lastTick=-1;
    }
    static final class Store extends SavedData {
        final Map<Long,Record> maps=new HashMap<>();
        static Store load(CompoundTag t){
            var store=new Store();
            for(String key:t.getAllKeys()){
                var v=t.getCompound(key);var a=v.getIntArray("Grid");if(a.length!=4096)continue;
                var r=new Record();System.arraycopy(a,0,r.cells,0,4096);r.changes=v.getInt("Work");
                store.maps.put(Long.parseLong(key),r);
            }
            return store;
        }
        @Override public CompoundTag save(CompoundTag t){
            maps.forEach((key,r)->{var v=new CompoundTag();v.putIntArray("Grid",r.cells);v.putInt("Work",r.changes);t.put(key.toString(),v);});return t;
        }
    }
    static Store data(ServerLevel w){return w.getDataStorage().computeIfAbsent(Store::load,Store::new,"va_r2_projection");}
    static void forget(ServerLevel w,BlockPos pos){var d=data(w);if(d.maps.remove(pos.asLong())!=null)d.setDirty();}
    static void open(ServerPlayer p,BlockPos pos){
        var plan=ProjectionBridge.open(p,pos);
        if(plan==null||!p.mayBuild()||!p.serverLevel().mayInteract(p,pos))return;
        Record r=data(p.serverLevel()).maps.computeIfAbsent(pos.asLong(),ignored->new Record());
        if(r.changes>=4096){Gate.note(p,"投影过载 · 设备已失效");return;}
        p.openMenu(new SimpleMenuProvider((i,inv,user)->new R2Grid(i,inv,pos.immutable(),r),Component.literal("基础物质投影仪")));
    }
    final SimpleContainerData view=new SimpleContainerData(260);
    final BlockPos pos;
    final Record record;
    final ServerLevel world;
    R2Grid(int i,Inventory inv){this(i,inv,null,null);}
    R2Grid(int i,Inventory inv,BlockPos pos,Record r){
        super(R2.GRID.get(),i);this.pos=pos;record=r;world=inv.player instanceof ServerPlayer sp?sp.serverLevel():null;
        addDataSlots(view);refresh();
    }
    int layer(){return view.get(256);}
    int page(){return view.get(257);}
    int selected(){return view.get(258);}
    void refresh(){
        if(record==null)return;
        for(int i=0;i<256;i++)view.set(i,record.cells[layer()*256+i]);
        view.set(259,record.changes);
    }

    @Override public void broadcastChanges(){
        if(record!=null&&data(world).maps.get(pos.asLong())==record&&record.changes>0&&record.changes<4096&&world.getGameTime()%20==0&&record.lastTick!=world.getGameTime()){
            record.lastTick=world.getGameTime();advance();
        }
        refresh();super.broadcastChanges();
    }
    private void advance(){
        data(world).setDirty();
        if(++record.changes==4096){
            net.minecraft.world.level.block.Block.popResource(world,pos.above(),new ItemStack(R2.item("anti")));
            world.sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,50,.5,.6,.5,.1);
        }
    }
    @Override public boolean stillValid(Player p){
        return record==null||p instanceof ServerPlayer sp&&p.level()==world&&p.mayBuild()&&pos.closerToCenterThan(p.position(),7)
            &&world.mayInteract(sp,pos)&&data(world).maps.get(pos.asLong())==record&&record.changes<4096&&ProjectionBridge.open(sp,pos)!=null;
    }
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
    @Override public boolean clickMenuButton(Player p,int action){
        if(record==null||!stillValid(p)||action<0||action>99)return false;
        if(action<16)view.set(256,action);
        else if(action==16||action==17)view.set(257,Math.max(0,Math.min((PALETTE.size()-1)/20,page()+(action==16?-1:1))));
        else if(action==18)view.set(258,0);
        else if(action>=20&&action<40&&page()*20+action-20<PALETTE.size())view.set(258,page()*20+action-19);
        else if(action>=40&&action<56)column=action-40;
        else if(action>=56&&action<72&&column>=0){
            int cell=layer()*256+(action-56)*16+column;column=-1;
            if(record.cells[cell]!=selected()){
                record.cells[cell]=selected();advance();
            }
        }else return false;
        refresh();return true;
    }
    private int column=-1;
}

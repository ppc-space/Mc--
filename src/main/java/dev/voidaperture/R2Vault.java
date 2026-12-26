package dev.voidaperture;

import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.ChestBlock;
import java.util.*;

/** Direct slot references. A lost connection closes the view, never copies an inventory. */
final class R2Vault extends AbstractContainerMenu {
    record Node(BaseContainerBlockEntity container, Anchor local, Anchor peer){}
    final List<Node> nodes=new ArrayList<>();
    final R2Device hub;
    final ServerLevel world;
    final boolean remote;
    final ItemStack terminal;
    final SimpleContainerData page=new SimpleContainerData(2);

    static void open(ServerPlayer p,R2Device hub,boolean remote){
        p.openMenu(new SimpleMenuProvider((i,inv,user)->new R2Vault(i,inv,hub,remote),hub.getDisplayName()));
    }
    R2Vault(int i,Inventory inv){this(i,inv,null,false);}
    private R2Vault(int i,Inventory inv,R2Device hub,boolean remote){
        super(R2.VAULT.get(),i);this.hub=hub;this.remote=remote;
        world=hub==null?null:(ServerLevel)hub.getLevel();terminal=inv.player.getMainHandItem().copy();
        if(hub!=null){
            nodes.add(new Node(hub,null,null));
            var data=ApertureManager.get(world);
            for(Direction dir:Direction.values()){
                var a=data.at(new Surface(hub.getBlockPos(),dir));
                if(a==null||a.natural()||a.worm()||a.paused)continue;
                var b=data.peer(a);if(b==null||b.paused||!data.ready(world,b))continue;
                var pos=b.wall.pos();var state=world.getBlockState(pos);
                if(state.getBlock() instanceof ChestBlock&&state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE)continue;
                if(world.getBlockEntity(pos) instanceof BaseContainerBlockEntity c
                    &&(c instanceof ChestBlockEntity||c instanceof BarrelBlockEntity||c instanceof R2Device d&&Set.of("depot","modified_case").contains(d.id()))
                    &&nodes.stream().noneMatch(n->n.container==c)&&world.mayInteract(inv.player,pos)&&c.canOpen(inv.player)){
                    if(c instanceof RandomizableContainerBlockEntity loot)loot.unpackLootTable(inv.player);nodes.add(new Node(c,a,b));
                }
            }
        }
        page.set(1,nodes.size());addDataSlots(page);
        var empty=new SimpleContainer(45);
        for(int n=0;n<45;n++){
            final int k=n;
            addSlot(new Slot(empty,n,8+n%9*18,35+n/9*18){
                @Override public boolean mayPlace(ItemStack v){return available(k)&&MachineBoundary.mayHaul(v);}
                @Override public boolean mayPickup(Player p){return available(k);}
                @Override public ItemStack getItem(){return hub==null?super.getItem():available(k)?current().getItem(k):ItemStack.EMPTY;}
                @Override public void set(ItemStack v){if(hub==null)super.set(v);else if(available(k))current().setItem(k,v);}
                @Override public void setChanged(){if(hub!=null)current().setChanged();else super.setChanged();}
                @Override public ItemStack remove(int count){return hub==null?super.remove(count):available(k)?current().removeItem(k,count):ItemStack.EMPTY;}
            });
        }
        for(int n=0;n<27;n++)addSlot(new Slot(inv,9+n,8+n%9*18,141+n/9*18));
        for(int n=0;n<9;n++)addSlot(new Slot(inv,n,8+n*18,199));
    }
    private BaseContainerBlockEntity current(){return nodes.get(page.get(0)).container;}
    private boolean available(int i){return hub==null||i<current().getContainerSize();}
    @Override public boolean stillValid(Player p){
        if(hub==null)return true;
        if(remote?!ItemStack.matches(p.getMainHandItem(),terminal):!hub.stillValid(p))return false;
        var data=ApertureManager.get(world);
        for(var n:nodes){
            var c=n.container;var pos=c.getBlockPos();
            if(c.isRemoved()||!world.isLoaded(pos)||world.getBlockEntity(pos)!=c||!world.mayInteract(p,pos)||!c.canOpen(p))return false;
            if(n.local!=null&&(data.locked()||n.local.paused||n.peer.paused||data.peer(n.local)!=n.peer||!data.ready(world,n.local)||!data.ready(world,n.peer)))return false;
        }
        return true;
    }
    @Override public boolean clickMenuButton(Player p,int i){
        if(hub==null||!stillValid(p)||i<0||i>=nodes.size()||!getCarried().isEmpty())return false;
        page.set(0,i);broadcastChanges();return true;
    }
    @Override public void clicked(int i,int b,ClickType type,Player p){
        if(stillValid(p)&&(i<0||i>=45||available(i)))super.clicked(i,b,type,p);
    }
    @Override public ItemStack quickMoveStack(Player p,int i){
        if(!stillValid(p)||i<0||i>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(i);var v=slot.getItem();var copy=v.copy();
        if(v.isEmpty()||!MachineBoundary.mayHaul(v)||!(i<45?moveItemStackTo(v,45,81,true):moveItemStackTo(v,0,hub==null?45:Math.min(45,current().getContainerSize()),false)))return ItemStack.EMPTY;
        if(v.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();return copy;
    }
}

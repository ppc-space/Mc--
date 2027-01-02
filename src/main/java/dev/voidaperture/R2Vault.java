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
    final List<String> offline=new ArrayList<>();
    final R2Device hub;
    final ServerLevel world;
    final Player viewer;
    final boolean remote;
    final ItemStack terminal;
    final SimpleContainerData page=new SimpleContainerData(58);

    static void open(ServerPlayer p,R2Device hub,boolean remote){
        p.openMenu(new SimpleMenuProvider((i,inv,user)->new R2Vault(i,inv,hub,remote),hub.getDisplayName()));
    }
    R2Vault(int i,Inventory inv){this(i,inv,null,false);}
    private R2Vault(int i,Inventory inv,R2Device hub,boolean remote){
        super(R2.VAULT.get(),i);viewer=inv.player;this.hub=hub;this.remote=remote;
        world=hub==null?null:(ServerLevel)hub.getLevel();terminal=inv.player.getMainHandItem().copy();
        if(hub!=null){
            nodes.add(new Node(hub,null,null));
            var data=ApertureManager.get(world);
            for(Direction dir:Direction.values()){
                var a=data.at(new Surface(hub.getBlockPos(),dir));
                if(a==null||a.natural()||a.worm()||a.paused)continue;
                if(a.channel!=0&&(a.channel!=3||!a.source))continue;
                var end=FactoryLink.other(world,a);
                if(end==null){
                    var missing=FactoryLink.lookup(world,a);
                    if(missing!=null)offline.add(missing.address());
                    else offline.add("连接失效");
                    page.set(2,offline.size());continue;
                }
                var b=end.anchor();var target=end.world();
                var pos=b.wall.pos();var state=target.getBlockState(pos);
                if(state.getBlock() instanceof ChestBlock&&state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE)continue;
                if(target.getBlockEntity(pos) instanceof BaseContainerBlockEntity c
                    &&(c instanceof ChestBlockEntity||c instanceof BarrelBlockEntity||c instanceof R2Device d&&Set.of("depot","modified_case").contains(d.id()))
                    &&nodes.stream().noneMatch(n->n.container==c)&&target.mayInteract(inv.player,pos)&&c.canOpen(inv.player)){
                    if(c instanceof RandomizableContainerBlockEntity loot)loot.unpackLootTable(inv.player);nodes.add(new Node(c,a,b));
                }
            }
        }
        page.set(1,nodes.size()+offline.size());addDataSlots(page);
        var empty=new SimpleContainer(45);
        for(int n=0;n<45;n++){
            final int k=n;
            addSlot(new Slot(empty,n,8+n%9*18,35+n/9*18){
                @Override public boolean mayPlace(ItemStack v){return available(k)&&allowed(v);}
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
    @Override public void broadcastChanges(){
        if(hub!=null){
            boolean missing=page.get(0)>=nodes.size();
            page.set(57,missing?1:0);
            var c=current();String text=missing?offline.get(page.get(0)-nodes.size()):c.getLevel().dimension().location().toString()+"  "+c.getBlockPos().toShortString();
            for(int i=0;i<54;i++)page.set(i+3,i<text.length()?text.charAt(i):0);
        }
        super.broadcastChanges();
    }
    String location(){StringBuilder b=new StringBuilder();for(int i=3;i<57&&page.get(i)!=0;i++)b.append((char)page.get(i));return b.toString();}
    private BaseContainerBlockEntity current(){return page.get(0)>=nodes.size()?hub:nodes.get(page.get(0)).container;}
    private boolean allowed(ItemStack stack){
        return hub==null||MachineBoundary.mayHaul(stack,viewer.level()==world?world:null,current().getLevel());
    }
    // Hide restricted stacks from remote clicks, swaps, double-clicks and quick moves.
    private boolean available(int i){
        if(hub==null)return true;
        if(page.get(0)>=nodes.size()||i>=current().getContainerSize())return false;
        var stack=current().getItem(i);
        // Physical same-world pickup remains possible even for an old invalid stack.
        return stack.isEmpty()||viewer.level()==world&&current().getLevel()==world||allowed(stack);
    }
    @Override public boolean stillValid(Player p){
        if(hub==null)return true;
        if(!p.isAlive()||p.isSpectator())return false;
        if(remote?!ItemStack.matches(p.getMainHandItem(),terminal):!hub.stillValid(p))return false;
        var data=ApertureManager.get(world);
        for(var n:nodes){
            var c=n.container;var pos=c.getBlockPos();
            if(!(c.getLevel() instanceof ServerLevel target)||c.isRemoved()||!target.isLoaded(pos)||target.getBlockEntity(pos)!=c||!target.mayInteract(p,pos)||!c.canOpen(p))return false;
            if(n.local!=null&&(data.locked()||n.local.paused||n.peer.paused||!data.ready(world,n.local)||FactoryLink.other(world,n.local)==null||FactoryLink.other(world,n.local).anchor()!=n.peer))return false;
        }
        return true;
    }
    @Override public boolean clickMenuButton(Player p,int i){
        if(hub==null||!stillValid(p)||i<0||i>=page.get(1)||!getCarried().isEmpty())return false;
        if(i<nodes.size()&&page.get(0)!=i&&nodes.get(i).container.getLevel()!=world){
            if(hub.energy<1000){if(p instanceof ServerPlayer sp)Gate.note(sp,"跨维节点需要 1 LE");return false;}
            hub.energy-=1000;hub.setChanged();
        }
        page.set(0,i);broadcastChanges();return true;
    }
    @Override public void clicked(int i,int b,ClickType type,Player p){
        if(stillValid(p)&&(i<0||i>=45||available(i)))super.clicked(i,b,type,p);
    }
    @Override public ItemStack quickMoveStack(Player p,int i){
        if(!stillValid(p)||i<0||i>=slots.size()||hub!=null&&page.get(0)>=nodes.size())return ItemStack.EMPTY;
        var slot=slots.get(i);var v=slot.getItem();var copy=v.copy();
        if(v.isEmpty()||!allowed(v)||!(i<45?moveItemStackTo(v,45,81,true):moveItemStackTo(v,0,hub==null?45:Math.min(45,current().getContainerSize()),false)))return ItemStack.EMPTY;
        if(v.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();return copy;
    }
}

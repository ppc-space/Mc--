package dev.voidaperture;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class AnchorMenu extends AbstractContainerMenu {
    private final ServerLevel level;
    private final Anchor anchor;
    private long revision;
    final SimpleContainerData route=new SimpleContainerData(4);
    private final DataSlot detail=DataSlot.standalone();
    private final DataSlot blocked=DataSlot.standalone();
    private final DataSlot state = DataSlot.standalone();
    private final DataSlot actions = DataSlot.standalone();
    private final DataSlot flow = DataSlot.standalone();
    AnchorMenu(int id, Inventory inv) { this(id, inv, null, null); }
    AnchorMenu(int id, Inventory inv, ServerLevel level, Anchor anchor) {
        super(VoidAperture.BUFFER.get(), id);
        this.level = level;
        this.anchor = anchor;
        this.revision = anchor == null ? -1 : anchor.revision;
        SimpleContainer buffer = anchor == null ? new SimpleContainer(9) : anchor.buffer;
        for (int x = 0; x < 9; x++) addSlot(new Slot(buffer, x, 8 + x * 18, 67) {
            @Override public boolean mayPlace(ItemStack stack) { return acceptsItems() && acceptsCargo(stack); }
        });
        for (int y = 0; y < 3; y++) for (int x = 0; x < 9; x++)
            addSlot(new Slot(inv, 9 + y * 9 + x, 8 + x * 18, 99 + 18 * y));
        for (int x = 0; x < 9; x++) addSlot(new Slot(inv, x, 8 + x * 18, 157));
        addDataSlots(route);addDataSlot(state);
        addDataSlot(actions);
        addDataSlot(flow);
        addDataSlot(detail);
        addDataSlot(blocked);
        refresh();
    }

    int state() { return state.get(); }
    boolean synced() { return (actions.get() & 1) != 0; }
    boolean paused() { return (actions.get() & 2) != 0; }
    boolean linked() { return (actions.get() & 4) != 0; }
    boolean source() { return (actions.get() & 8) != 0; }
    SupplyMode mode() { return SupplyMode.values()[(actions.get()>>4)&3]; }
    int recent() { return flow.get(); }
    boolean powerFlow(){return (actions.get()&64)!=0;}
    int stationPower(){return route.get(3)-1;}
    boolean stationSupply(){return route.get(3)==-1;}
    private int stationReading(){
        if(!anchor.mode.freight()||anchor.channel>2||anchor.natural()||anchor.worm())return 0;
        var peer=FactoryLink.lookup(level,anchor);
        if(peer==null||!peer.anchor().wall.loaded(peer.world()))return 0;
        var local=new FactoryLink.End(level,anchor);
        var station=(anchor.source?peer:local).station();
        if(station==null)return 0;
        var from=anchor.source?local:peer;
        var block=from.world().getBlockEntity(from.anchor().wall.pos());
        if(block instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
            ||block instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity
            ||block instanceof R2Device d&&FactoryIO.storage(d))return -1;
        return anchor.mode==SupplyMode.BUFFER&&FactoryLink.stationSource(from,false)?station.amount()+1:0;
    }
    private boolean acceptsCargo(ItemStack stack){
        if(level==null)return true; // client prediction; the server checks the receipt
        if(anchor.channel!=0||anchor.worm()||!anchor.mode.freight())return MachineBoundary.mayHaul(stack);
        return MachineBoundary.mayHaul(stack,level,level);
    }
    boolean acceptsItems(){return linked()&&(mode().freight()||mode()==SupplyMode.FEED&&source());}
    MachineLink.Status detail(){return MachineLink.Status.values()[detail.get()];}
    MachineLink.Status blocked(SupplyMode mode){
        return MachineLink.Status.values()[(blocked.get()>>>(mode.ordinal()*4))&15];
    }
    private void refresh() {
        if (level == null) return;
        var data = ApertureManager.get(level);
        route.set(0,anchor.channel);route.set(1,anchor.source?1:0);
        route.set(2,anchor.paused?1:0);route.set(3,stationReading());
        state.set(Visuals.visualState(level, data, anchor));
        actions.set(1 | (anchor.paused ? 2 : 0) | (data.peer(anchor) != null ? 4 : 0)
                | (anchor.source?8:0) | anchor.mode.ordinal()<<4 | (anchor.powerFlow?64:0));
        flow.set(MachineLink.recent(anchor,level.getGameTime()));
        var other=data.peer(anchor);
        var status=MachineLink.Status.OK;
        int reasons=0;
        if(other!=null&&other.wall.loaded(level)){
            var from=anchor.source?anchor:other;
            var to=anchor.source?other:anchor;
            for(var mode:SupplyMode.values()){
                if(!anchor.mode.compatible(mode))continue;
                var check=MachineLink.status(level,data,from,to,mode);
                if(mode==anchor.mode)status=check;
                if(check.blocksSelection())reasons|=check.ordinal()<<(mode.ordinal()*4);
            }
        }
        blocked.set(reasons);
        detail.set(status.ordinal());
    }
    @Override public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }
    @Override public boolean stillValid(Player p) {
        if (level == null) return true;
        return p.level() == level && p.isAlive() && !p.isSpectator()
                && revision == anchor.revision && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(anchor.wall.pos())) <= 36
                && level.mayInteract(p, anchor.wall.pos()) && ApertureManager.get(level).ready(level, anchor);
    }
    @Override public boolean clickMenuButton(Player p, int id) {
        if(id>=10&&id<=17&&p instanceof ServerPlayer sp&&sp.containerMenu==this&&stillValid(p)&&getCarried().isEmpty()){
            FactoryLink.edit(sp,anchor,id);revision=anchor.revision;broadcastChanges();return true;
        }
        if (id < 0 || id >= 3+SupplyMode.values().length || !(p instanceof ServerPlayer sp)
                || sp.containerMenu!=this || !stillValid(p) || !getCarried().isEmpty()) return false;
        if(id>=3){
            if(!linked()||!anchor.mode.freight()||!anchor.mode.compatible(SupplyMode.values()[id-3]))return false;
            Controls.execute(sp,anchor,"mode",SupplyMode.values()[id-3]);
            revision=anchor.revision;
            broadcastChanges();
            return true;
        }
        String name = id == 0 ? "link" : id == 1 ? (anchor.paused ? "resume" : "pause") : "unlink";
        if(id==0)sp.closeContainer();
        Controls.execute(sp, anchor, name);
        if(sp.containerMenu==this){
            revision=anchor.revision;
            broadcastChanges();
        }
        return true;
    }
    @Override public void clicked(int slot, int button, ClickType type, Player p) {
        if (stillValid(p)) super.clicked(slot, button, type, p);
    }
    @Override public ItemStack quickMoveStack(Player p, int index) {
        if (!stillValid(p) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = getSlot(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index >= 9 && (!acceptsItems() || !acceptsCargo(stack))) return ItemStack.EMPTY;
        boolean moved = index < 9 ? moveItemStackTo(stack, 9, 45, true) : moveItemStackTo(stack, 0, 9, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(p, stack);
        return original;
    }
}

package dev.voidaperture;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import static dev.voidaperture.CriticalRing.*;

/** Data-only reading. There are no slots, rewards or client-supplied coordinates on this menu. */
final class RingMenu extends AbstractContainerMenu {
    private final SimpleContainerData values=new SimpleContainerData(22);
    private Session session;
    private final PrinterPanelData printer=new PrinterPanelData();
    PrinterPanelData printer(){return printer;}
    RingMenu(int id,Inventory inv){this(id,inv,null);}
    RingMenu(int id,Inventory inv,Session session){
        super(CriticalRing.MENU.get(),id);this.session=session;
        addDataSlots(values);
        addDataSlots(printer.values);
        if(session!=null)refresh();
    }
    private void put(int i,int v){values.set(i,(short)v);values.set(i+1,(short)(v>>>16));}
    private int number(int i){return (values.get(i+1)<<16)|(values.get(i)&65535);}
    boolean synced(){return values.get(0)!=0;}
    Fault fault(){return synced()?Fault.values()[values.get(0)-1]:Fault.UNLOADED;}
    Role role(){return Role.values()[values.get(1)];}
    String location(){return number(2)+", "+number(4)+", "+number(6);}
    int size(){return values.get(8);}
    int load(){return number(9);}
    int streak(){return values.get(11);}
    int workers(){return Math.max(0,(load()-size())/4);}
    long epoch(){return (long)number(12)<<32 | Integer.toUnsignedLong(number(14));}
    boolean isolated(){return values.get(16)!=0;}
    boolean settled(){return values.get(17)!=0;}
    int pending(){return number(18);}
    boolean powered(){return values.get(21)!=0;}
    boolean actionable(){return powered() && synced() && fault()==Fault.NONE && values.get(20)!=0;}
    boolean canIsolate(){return actionable() && !isolated() && !settled();}

    private void refresh(){
        printer.refresh(session.printerPlan(),session.viewer);
        values.set(21,session.station.observationPaused?0:1);
        Check c=session.read();var p=c.pos();
        values.set(0,c.fault().ordinal()+1);values.set(1,c.role().ordinal());
        put(2,p.getX());put(4,p.getY());put(6,p.getZ());
        var t=c.reading();
        if(t==null || !session.station.current(t)){
            for(int i=8;i<=20;i++)values.set(i,0);return;
        }
        values.set(8,t.size());put(9,t.load());values.set(11,t.streak());
        put(12,(int)(t.epoch()>>>32));put(14,(int)t.epoch());
        values.set(16,t.isolated()?1:0);values.set(17,t.settling()?1:0);put(18,t.pending());
        values.set(20,t.revision()==session.revision?1:0);
    }
    @Override public boolean stillValid(Player p){
        return session==null?p.level().isClientSide:p instanceof ServerPlayer s && session.valid(s);
    }
    @Override public void broadcastChanges(){
        if(session!=null && session.valid(session.viewer))refresh();
        super.broadcastChanges();
    }
    @Override public boolean clickMenuButton(Player p,int id){
        if(session==null || !(p instanceof ServerPlayer s) || s.containerMenu!=this || !session.valid(s)
               || !getCarried().isEmpty())return false;
        if(id==LayerBlueprintMenu.OPEN)return LayerBlueprintMenu.open(s,()->session.printerPlan());
        if(id<0||id>PrinterPanelData.CANCEL)return false;
        if(id>=PrinterPanelData.PREVIEW)return printer.click(session.printerPlan(),s,id);
        if(id==3){
            var next=CriticalRing.open(s,session.station.pos);
            if(next==null)return false;
            session=next;
            broadcastChanges();
            return true;
        }
        if(id>2)return false;
        boolean ok=id==2?session.power():session.action(id);
        if(s.containerMenu==this&&ok){
            var next=CriticalRing.open(s,session.station.pos);
            if(next==null)s.closeContainer();
            else {session=next;broadcastChanges();}
        }
        return ok;
    }
    @Override public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
    @Override public void clicked(int slot,int key,ClickType type,Player p){}
}

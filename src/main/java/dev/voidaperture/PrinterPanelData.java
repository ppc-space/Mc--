package dev.voidaperture;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.Items;

/** Read-only, per-viewer construction summary. No item slots or client-originating positions. */
final class PrinterPanelData {
    static final int PREVIEW=10, START_PAUSE=11, CANCEL=12;
    final SimpleContainerData values = new SimpleContainerData(17);

    void refresh(BuildPrinter.Blueprint plan, ServerPlayer player) {
        var view=BuildPrinter.view(plan,player);
        values.set(0,view.status().ordinal());
        if(view.status()==BuildPrinter.Status.OFF) {
            for(int i=1;i<values.getCount();i++)values.set(i,0);
            return;
        }
        var bill=BuildPrinter.audit(plan,player);
        values.set(1,view.matched());values.set(2,view.missing());values.set(3,view.placed());
        values.set(4,view.preview()?1:0);
        values.set(5,view.framesHeld());values.set(6,view.missingFrames());
        values.set(7,view.portsHeld());values.set(8,view.missingPorts());
        values.set(9,bill.count(Items.AMETHYST_BLOCK,true));
        values.set(10,bill.count(Items.AMETHYST_BLOCK,false));
        var pos=bill.location();
        put(11,pos.getX());put(13,pos.getY());put(15,pos.getZ());
    }
    private void put(int i,int value){values.set(i,(short)value);values.set(i+1,(short)(value>>>16));}
    int get(int i){return values.get(i);}
    private int number(int i){return (get(i+1)<<16)|(get(i)&65535);}
    String coordinates(){return number(11)+", "+number(13)+", "+number(15);}
    BuildPrinter.Status status(){
        int index=get(0);
        return index>=0 && index<BuildPrinter.Status.values().length
                ? BuildPrinter.Status.values()[index] : BuildPrinter.Status.OFF;
    }
    boolean available(){return status()!=BuildPrinter.Status.OFF;}
    boolean suggests(int action){
        return switch(action){
            case PREVIEW -> available();
            case START_PAUSE -> switch(status()) {
                case READY, RUNNING, PAUSED -> true;
                default -> false;
            };
            case CANCEL -> switch(status()){
                case RUNNING, PAUSED, BLOCKED, NOT_LOADED, NEED_MATERIALS -> true;
                default -> false;
            };
            default -> false;
        };
    }
    boolean click(BuildPrinter.Blueprint plan,ServerPlayer p,int id){
        return switch(id){
            case PREVIEW -> BuildPrinter.preview(plan,p);
            case START_PAUSE -> BuildPrinter.startOrPause(plan,p);
            case CANCEL -> BuildPrinter.cancel(plan,p);
            default -> false;
        };
    }
}

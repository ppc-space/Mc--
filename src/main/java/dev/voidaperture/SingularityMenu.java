package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** No item slots: a projection of the single server-side ledger. */
final class SingularityMenu extends AbstractContainerMenu {
    static final int FORM=0, GATE=1, WHITE=2, PAUSE=3, SAMPLE=4, COLLECT=5, PREVIEW=6, PRINT=7, CANCEL=8, START_SAMPLE=9;
    static final int FORMED=1, READY=2, STABLE=4, ENTRY=8, PRODUCTION=16, EMPTY_HAND=32, SAMPLE_HAND=64, SYNC=128, ENERGY_WAIT=256;
    static final int IDLE=0,CALCULATING=1,OPEN=2,PRODUCING=3;
    private static final int PHASE=0,FLAGS=1,STOCK=2,ELAPSED=3,GOAL=5,PERIOD=7,PROGRESS=9,
            ITEM=11,FAULT=13,CORE=14,PROBLEM=20;
    private final SimpleContainerData fields=new SimpleContainerData(28);
    private final ServerPlayer owner;
    private final ServerLevel level;
    private final Singularity data;
    private final Singularity.Station station;
    private long refreshAt;
    SingularityMenu(int id,Inventory inv){this(id,inv,null,null,null);}
    SingularityMenu(int id,Inventory inv,Singularity data,ServerLevel level,Singularity.Station station){
        super(VoidAperture.SINGULARITY_MENU.get(),id);
        this.owner=inv.player instanceof ServerPlayer sp?sp:null;
        this.data=data;this.level=level;this.station=station;
        addDataSlots(fields);refresh();
    }
    private void put(int i,int n){fields.set(i,(short)n);fields.set(i+1,(short)(n>>>16));}
    private int read(int i){return (fields.get(i+1)<<16)|(fields.get(i)&0xffff);}
    private void putPos(int i,BlockPos p){put(i,p.getX());put(i+2,p.getY());put(i+4,p.getZ());}
    private String pos(int i){return read(i)+", "+read(i+2)+", "+read(i+4);}
    private void refresh(){
        if(owner==null||!stillValid(owner))return;
        var v=data.panelView(owner,level,station);if(v==null)return;
        refreshAt=level.getGameTime()+5;
        fields.set(PHASE,v.phase());fields.set(STOCK,v.count());fields.set(FAULT,v.faultCode());
        put(ELAPSED,v.elapsed());put(GOAL,v.goal());put(PERIOD,v.period());put(PROGRESS,v.progress());
        put(ITEM,v.specimen());putPos(CORE,v.core());putPos(PROBLEM,v.fault());
        fields.set(FLAGS,v.flags()|SYNC);
        var plan=data.printPlan(level,owner,station);
        var printer=plan==null?null:BuildPrinter.view(plan,owner);
        fields.set(26,printer==null?0:printer.status().ordinal());
        fields.set(27,printer==null?0:printer.missing());
    }
    boolean has(int mask){return (fields.get(FLAGS)&mask)==mask;}
    int phase(){return fields.get(PHASE);}
    int stock(){return fields.get(STOCK);}
    int elapsed(){return read(ELAPSED);}
    int goal(){return read(GOAL);}
    int period(){return read(PERIOD);}
    int progress(){return read(PROGRESS);}
    int item(){return read(ITEM);}
    int fault(){return fields.get(FAULT);}
    String core(){return pos(CORE);}
    String problem(){return pos(PROBLEM);}
    int printStatus(){return fields.get(26);}
    BuildPrinter.Status printState(){return BuildPrinter.Status.values()[printStatus()];}
    int missing(){return fields.get(27);}
    boolean suggests(int action){
        if(!has(SYNC|EMPTY_HAND)||!getCarried().isEmpty())return false;
        boolean operate=has(READY|STABLE);
        return switch(action){
            case FORM -> !has(FORMED)&&fault()==0;
            case GATE -> false;
            case WHITE -> operate&&has(PRODUCTION)&&phase()==IDLE;
            case PAUSE -> phase()==OPEN||phase()==PRODUCING;
            case START_SAMPLE -> operate&&has(PRODUCTION|SAMPLE_HAND)&&phase()==IDLE;
            case SAMPLE -> operate&&has(PRODUCTION|SAMPLE_HAND)&&phase()==PRODUCING;
            case COLLECT -> (phase()==IDLE||phase()==PRODUCING)&&(stock()>0||phase()==IDLE&&item()!=0);
            case PREVIEW -> printStatus()!=0;
            case PRINT -> switch(printState()){case READY,RUNNING,PAUSED->true;default->false;};
            case CANCEL -> switch(printState()){case RUNNING,PAUSED,BLOCKED,NOT_LOADED,NEED_MATERIALS->true;default->false;};
            default -> false;
        };
    }
    @Override public boolean stillValid(Player p){
        return level==null?p.level().isClientSide:p==owner&&data!=null&&data.panelValid(owner,level,station);
    }
    @Override public void broadcastChanges(){
        if(level!=null){
            if(owner==null||!stillValid(owner))return;
            if(level.getGameTime()>=refreshAt)refresh();
        }
        super.broadcastChanges();
    }
    @Override public boolean clickMenuButton(Player p,int action){
        if(owner==null||owner.containerMenu!=this||!stillValid(p)||!getCarried().isEmpty())return false;
        if(action==LayerBlueprintMenu.OPEN)return LayerBlueprintMenu.open(owner,()->data.layerPlan(level,owner,station));
        if(action<FORM||action>START_SAMPLE)return false;
        boolean ok;
        if(action<=COLLECT||action==START_SAMPLE) ok=data.panelAction(owner,level,station,action);
        else {
            var plan=data.printPlan(level,owner,station);
            ok=plan!=null&&owner.getMainHandItem().isEmpty()&&switch(action){
                case PREVIEW -> BuildPrinter.preview(plan,owner);
                case PRINT -> BuildPrinter.startOrPause(plan,owner);
                case CANCEL -> BuildPrinter.cancel(plan,owner);
                default -> false;
            };
        }
        if(ok)owner.inventoryMenu.broadcastChanges();
        refresh();super.broadcastChanges();return ok;
    }
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
    @Override public void clicked(int slot,int button,ClickType type,Player p){}
}

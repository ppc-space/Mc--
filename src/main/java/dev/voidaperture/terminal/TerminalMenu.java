package dev.voidaperture.terminal;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import static dev.voidaperture.terminal.TerminalPlan.Material;

/** Vanilla button packet, no raw coordinates or resource IDs accepted from the client. */
final class TerminalMenu extends AbstractContainerMenu {
    static final int X_MINUS=0,X_PLUS=1,Y_MINUS=2,Y_PLUS=3,Z_MINUS=4,Z_PLUS=5,
            STEP=6,WRITE=7,ERASE=8,LOCAL=9,REMOTE=10,DEPLOY=11,RECALL=12,PICK=16;
    private static final int READY=1,ACTIVE=2,CROSS=4,TARGET=8;
    private static final int FLAGS=0,X=1,Y=2,Z=3,STRIDE=4,CHOICE=5,AT=6,SUPPLIES=7,SIZE=8;
    private static final int NOTICE=9,A=10,B=12,C=14;
    private static final String[] MESSAGES={"","blocked","supplies","full","permission","bad_blueprint","limit","no_route","transaction","deployed","recalled"};
    private final SimpleContainerData data=new SimpleContainerData(16);
    private final ServerPlayer viewer;
    private final BlockPos machine;
    private final ServerLevel source;
    private int x,y,z,step=1;
    private Material selection=Material.STONE;
    private long poll;

    TerminalMenu(int id,Inventory inv){this(id,inv,null);}
    TerminalMenu(int id,Inventory inv,BlockPos at){
        super(TerminalModule.MENU.get(),id);
        viewer=inv.player instanceof ServerPlayer s?s:null;
        machine=at==null?null:at.immutable();
        source=viewer==null?null:viewer.serverLevel();
        if(at!=null){
            x=Math.floorMod(at.getX(),16);y=at.getY();z=Math.floorMod(at.getZ(),16);
        }
        addDataSlots(data);
        refresh();
    }
    private void refresh(){
        if(viewer==null||machine==null)return;
        poll=viewer.serverLevel().getGameTime()+5;
        var s=TerminalModule.view(viewer,machine,x,y,z,selection);
        if(s==null){data.set(FLAGS,0);return;}
        data.set(X,x);data.set(Y,y);data.set(Z,z);data.set(STRIDE,step);
        data.set(CHOICE,selection.ordinal());
        data.set(AT,s.cursor()==null?0:s.cursor().material().ordinal()+1);
        data.set(SIZE,s.count());data.set(SUPPLIES,s.supplies());
        data.set(FLAGS,READY|(s.active()?ACTIVE:0)|(s.cross()?CROSS:0)|(s.routeReady()?TARGET:0));
    }
    boolean ready(){return (data.get(FLAGS)&READY)!=0;}
    boolean active(){return (data.get(FLAGS)&ACTIVE)!=0;}
    boolean remote(){return (data.get(FLAGS)&CROSS)!=0;}
    boolean target(){return (data.get(FLAGS)&TARGET)!=0;}
    int x(){return data.get(X);}
    int y(){return data.get(Y);}
    int z(){return data.get(Z);}
    int step(){return data.get(STRIDE);}
    int count(){return data.get(SIZE);}
    int supply(){return data.get(SUPPLIES);}
    Material selection(){int i=data.get(CHOICE);return i>=0&&i<Material.values().length?Material.values()[i]:Material.STONE;}
    Material cell(){int i=data.get(AT)-1;return i>=0&&i<Material.values().length?Material.values()[i]:null;}

    private void putNumber(int at,int n){data.set(at,(short)n);data.set(at+1,(short)(n>>>16));}
    private int number(int at){return data.get(at+1)<<16|(data.get(at)&65535);}
    void report(ServerPlayer p,String name,Object[] args){
        if(p!=viewer||!stillValid(p))return;
        int status=java.util.Arrays.asList(MESSAGES).indexOf(name);
        if(status<=0)return;
        if(args.length>0&&args[0] instanceof BlockPos v){
            putNumber(A,v.getX());putNumber(B,v.getY());putNumber(C,v.getZ());
        }else if(args.length>0&&args[0] instanceof Integer i)putNumber(A,i);
        data.set(NOTICE,status);
    }
    boolean feedbackFailed(){int id=data.get(NOTICE);return id>0&&id<=8;}
    Component feedback(){
        int id=data.get(NOTICE);
        if(id<1||id>=MESSAGES.length)return Component.translatable("terminal.void_aperture.ui.safe");
        String key="terminal.void_aperture."+MESSAGES[id];
        if(id==1)return Component.translatable(key,new BlockPos(number(A),number(B),number(C)).toShortString());
        if(id==9||id==10)return Component.translatable(key,number(A));
        return Component.translatable(key);
    }

    boolean suggests(int action){
        if(!ready()||!getCarried().isEmpty())return false;
        if(action==RECALL)return active();
        if(active())return false;
        if(action>=PICK&&action<PICK+Material.values().length)return true;
        return switch(action){
            case X_MINUS->x()>-32;case X_PLUS->x()<47;case Y_MINUS->y()>-2048;case Y_PLUS->y()<2047;
            case Z_MINUS->z()>-32;case Z_PLUS->z()<47;case ERASE->cell()!=null;
            case DEPLOY->target()&&count()>0;case WRITE->count()<32||cell()!=null;
            case STEP,LOCAL,REMOTE->true;default->false;
        };
    }
    @Override public boolean stillValid(Player p){
        return viewer==null? p.level().isClientSide : viewer==p&&viewer.serverLevel()==source&&machine!=null&&TerminalModule.valid(viewer,machine);
    }
    @Override public void broadcastChanges(){
        if(viewer!=null){
            if(!stillValid(viewer))return;
            if(viewer.serverLevel().getGameTime()>=poll)refresh();
        }
        super.broadcastChanges();
    }
    private static int bounded(int value,int low,int high){return Math.max(low,Math.min(high,value));}
    @Override public boolean clickMenuButton(Player p,int action){
        if(viewer==null||viewer.containerMenu!=this||!stillValid(p))return false;
        refresh();
        if(!suggests(action))return false;
        data.set(NOTICE,0);
        boolean ok=true;
        if(action>=PICK&&action<PICK+Material.values().length)selection=Material.values()[action-PICK];
        else switch(action){
            case X_MINUS->x=bounded(x-step,-32,47);
            case X_PLUS->x=bounded(x+step,-32,47);
            case Y_MINUS->y=bounded(y-step,-2048,2047);
            case Y_PLUS->y=bounded(y+step,-2048,2047);
            case Z_MINUS->z=bounded(z-step,-32,47);
            case Z_PLUS->z=bounded(z+step,-32,47);
            case STEP->step=step==1?16:1;
            case WRITE->ok=TerminalModule.edit(viewer,machine,x,y,z,selection);
            case ERASE->ok=TerminalModule.edit(viewer,machine,x,y,z,null);
            case LOCAL->ok=TerminalModule.transmission(viewer,machine,false);
            case REMOTE->ok=TerminalModule.transmission(viewer,machine,true);
            case DEPLOY->ok=TerminalModule.run(viewer,machine,false);
            case RECALL->ok=TerminalModule.run(viewer,machine,true);
            default->ok=false;
        }
        refresh();super.broadcastChanges();return ok;
    }
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
    @Override public void clicked(int slot,int button,ClickType type,Player p){}
}

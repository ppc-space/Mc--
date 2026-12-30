package dev.voidaperture.orbitprint;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import static dev.voidaperture.orbitprint.Blueprint.*;

final class PrintMenu extends AbstractContainerMenu {
    static final int CREATIVE_FORM=6, SURVIVAL_DISMANTLE=7;
    static final int STANDBY=8, DIRECT=9, PRODUCTION=10, RELIEF=11;
    static final int MODE=10, CREATIVE=1, SURVIVAL=2;
    private final SimpleContainerData fields=new SimpleContainerData(13);
    private final Printer core;
    private final Player viewer;
    PrintMenu(int id,Inventory inv){this(id,inv,null);}
    private PrintMenu(int id,Inventory inv,Printer core){
        super(OrbitPrint.panel,id);this.core=core;viewer=inv.player;addDataSlots(fields);refresh();
    }
    static void open(Player p,Printer core){
        p.openMenu(new SimpleMenuProvider((id,inv,v)->new PrintMenu(id,inv,core),Component.literal("穹轨折向阵")));
    }
    private void refresh(){
        if(core==null)return;
        fields.set(12,core.required());fields.set(0,core.phase.ordinal());fields.set(1,core.built.cardinality());fields.set(2,core.turns);
        fields.set(3,core.controls(viewer)?1:0);
        fields.set(RELIEF,core.standbyState(viewer));
        fields.set(MODE,viewer instanceof ServerPlayer sp?mode(sp):0);
        int[] stock=core.count(viewer),need=core.needed();
        for(int i=0;i<3;i++){fields.set(4+i,stock[i]);fields.set(7+i,need[i]);}
    }
    int required(){return Math.max(1,fields.get(12));}
    int get(int i){return fields.get(i);}
    private static int mode(ServerPlayer p){
        GameType mode=p.gameMode.getGameModeForPlayer();
        return mode==GameType.CREATIVE?CREATIVE:mode==GameType.SURVIVAL?SURVIVAL:0;
    }
    @Override public void broadcastChanges(){refresh();super.broadcastChanges();}
    @Override public boolean stillValid(Player p){
        if(core==null)return p.level().isClientSide;
        return viewer==p&&p.isAlive()&&!core.isRemoved()&&core.getLevel()==p.level()
            &&p.level().hasChunkAt(core.getBlockPos())&&p.level().getBlockEntity(core.getBlockPos())==core
            &&p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(core.getBlockPos()))<=48*48;
    }
    @Override public boolean clickMenuButton(Player p,int action){
        if(core==null||p.containerMenu!=this||!stillValid(p)||!core.controls(p)||p.isSpectator())return false;
        if(action==PRODUCTION){
            if(!(p instanceof ServerPlayer sp)||core.phase!=Printer.Phase.FORMED)return false;
            var pos=core.target(CONSOLE);
            if(pos.distToCenterSqr(p.position())>36){
                p.displayClientMessage(Component.literal("请靠近横梁主控器至 6 格内"),true);
                return false;
            }
            if(Printer.attached(sp.serverLevel(),pos,p.getUUID())!=core)return false;
            dev.voidaperture.OrbitMachine.openCommand(sp.serverLevel(),sp,pos);
            return sp.containerMenu!=this;
        }
        if(action==STANDBY)return p instanceof ServerPlayer sp&&core.volunteer(sp);
        if(action==CREATIVE_FORM||action==SURVIVAL_DISMANTLE){
            if(!(p instanceof ServerPlayer sp)||mode(sp)!=(action==CREATIVE_FORM?CREATIVE:SURVIVAL))return false;
            if(core.getBlockPos().distToCenterSqr(p.position())>32*32){
                p.displayClientMessage(Component.literal("请靠近打印核心至 32 格内"),false);
                return false;
            }
            if(action==CREATIVE_FORM){core.creativeForm(sp);return true;}
            if(!core.dismantle(sp))return false;
            sp.closeContainer();
            return true;
        }
        if(action==DIRECT){
            if(core.phase!=Printer.Phase.IDLE)return false;
        }else if(action==5){
            if(core.phase!=Printer.Phase.PREVIEW&&core.phase!=Printer.Phase.PAUSED)return false;
        }else if(action!=core.phase.ordinal())return false;
        if(core.phase!=Printer.Phase.PRINTING&&core.getBlockPos().distToCenterSqr(p.position())>1024){
            p.displayClientMessage(Component.literal("请靠近打印核心至 32 格内"),false);p.closeContainer();return false;
        }
        core.use(p,action==5,action==DIRECT);
        // The preview is viewed in the world. Keep live controls open during construction.
        if(core.phase==Printer.Phase.PREVIEW||action==5)p.closeContainer();
        else broadcastChanges();
        return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}

package dev.voidaperture;

import dev.voidaperture.orbit.OrbitShape.Arm;
import dev.voidaperture.orbit.OrbitProduction.Medium;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.RegistryObject;

final class OrbitMenu extends AbstractContainerMenu {
    static final RegistryObject<MenuType<OrbitMenu>> TYPE=VoidAperture.MENUS.register("orbit",
        ()->new MenuType<>(OrbitMenu::new,FeatureFlags.DEFAULT_FLAGS));
    static final int CONNECT_ALL=48;
    private final ServerLevel level;
    private final BlockPos origin;
    private final boolean command;
    private final Player viewer;
    private final SimpleContainerData data=new SimpleContainerData(76);
    OrbitMenu(int id,Inventory inv){this(id,inv,null,null);}
    OrbitMenu(int id,Inventory inv,ServerLevel level,BlockPos origin){
        super(TYPE.get(),id);this.level=level;this.origin=origin;command=level!=null&&dev.voidaperture.orbitprint.OrbitPrint.isConsole(level.getBlockState(origin));this.viewer=inv.player;addDataSlots(data);
        if(level!=null&&inv.player instanceof ServerPlayer sp)refresh(sp,true);
    }
    static void register(IEventBus ignored){}
    static void open(ServerLevel l,ServerPlayer p,BlockPos pos){
        p.openMenu(new SimpleMenuProvider((id,inv,viewer)->new OrbitMenu(id,inv,l,pos),dev.voidaperture.orbitprint.OrbitPrint.isConsole(l.getBlockState(pos))?Component.literal("穹轨主控器  /  四臂生产"):Component.translatable("orbit.va.title")));
    }
    private static final int UNFORMED=0, OWNER=1, READ_ONLY=2, UNAVAILABLE=3;
    private final MoveConfirmation move=new MoveConfirmation();
    private Arm selected=Arm.E;
    private int previousAccess=-1;
    private OrbitMachine.Station previousStation;
    private String previousWitness;

    /** Write permitted values to the real server data slots, not merely filter the client labels. */
    private void refresh(ServerPlayer viewer,boolean periodic){
        var d=stillValid(viewer)?OrbitMachine.get(level):null;
        var s=d==null||d.invalid!=null?null:d.stations.get(origin);
        int access=d==null||d.invalid!=null?UNAVAILABLE:s==null?UNFORMED:OWNER;
        if(s!=null&&s.printed!=command){access=UNAVAILABLE;s=null;}
        String witness=!command&&access==UNFORMED&&BuildPrinter.AVAILABLE?d.constructionWitness(origin,viewer):null;
        int pending=move.pending(s,level.getGameTime())?1:0;
        if(!periodic&&previousAccess==access&&previousStation==s&&Objects.equals(previousWitness,witness)){
            data.set(66,pending);return;
        }
        if(access>=READ_ONLY||previousStation!=null&&previousStation!=s)selected=Arm.E;
        previousAccess=access;previousStation=s;previousWitness=witness;

        for(int i=0;i<data.getCount();i++)data.set(i,0);
        data.set(66,pending);
        if(access==OWNER)data.set(57,s.ejectMask);
        var attached=command&&d!=null?OrbitMachine.command(level,origin,viewer.getUUID()):null;
        data.set(24,attached!=null&&attached.isWarp()?2:command?1:0);data.set(0,access);data.set(13,1);
        for(var arm:Arm.values()){
            var a=s==null?null:s.arms.get(arm);if(a==null)continue;
            int i=1+arm.ordinal()*3,bit=1<<arm.ordinal();
            data.set(i,!a.enabled()?2:access==OWNER&&(s.waitPower&bit)!=0?3:access==OWNER&&(s.waitPrice&bit)!=0?4:1);
            if(access==OWNER){
                var sample=a.ledger().sample();
                data.set(i+1,a.ledger().buffer());
                data.set(i+2,sample==null?0:sample.medium()==Medium.ITEM?1:2);
            }
        }
        if(command&&access==OWNER){
            data.set(75,(FoldWorldProfile.active(level,FoldWorldProfile.STRUCTURES)?1:0)
                |(FoldWorldProfile.active(level,FoldWorldProfile.PROCESS)?2:0));
            data.set(48,FoldEnergy.availableAt(level,s.origin,s.owner));
            data.set(25,s.program.enabled()?1:0);data.set(26,s.program.substrates());data.set(27,s.outputMask);
            data.set(47,s.presets.keySet().stream().mapToInt(i->1<<i).reduce(0,(a,b)->a|b));
            for(var arm:Arm.values()){
                var rule=s.program.rule(arm);int i=28+4*arm.ordinal();
                var state=s.arms.get(arm);
                if(state!=null&&state.ledger().sample()!=null){
                    var sample=state.ledger().sample();
                    var item=sample.medium()==Medium.ITEM?OrbitMachine.item(sample,1).getItem():OrbitMachine.fluid(sample,1000).getFluid().getBucket();
                    data.set(49+arm.ordinal(),net.minecraft.world.item.Item.getId(item));
                    data.set(53+arm.ordinal(),s.program.repeatable(arm,sample.key())?1:0);
                }
                data.set(58+arm.ordinal()*2,rule.budget()&32767);
                data.set(59+arm.ordinal()*2,rule.budget()>>>15);
                data.set(67+2*arm.ordinal(),rule.low());
                data.set(68+2*arm.ordinal(),rule.high());
                data.set(i,Math.min(32767,rule.remaining()));
                data.set(i+1,s.program.progress(arm));data.set(i+2,s.program.duration(arm));
                data.set(i+3,(rule.lend()?1:0)|(rule.guarantee()?2:0)|(s.program.split(arm)?4:0));
            }
        }
        if(access>=READ_ONLY||command)return;
        data.set(23,access==OWNER||witness!=null?1:0);
        boolean mayRegister=access==UNFORMED&&BuildPrinter.AVAILABLE&&d.canRegisterConstruction(level,viewer,origin);
        if(BuildPrinter.AVAILABLE&&(access==OWNER||mayRegister||witness!=null)){
            data.set(18,selected.ordinal());
            var plan=d.printPlan(level,viewer,origin,selected);
            var report=plan==null?null:BuildPrinter.view(plan,viewer);
            data.set(19,report==null?0:report.status().ordinal());data.set(20,report==null?0:report.missing());
            data.set(21,1);data.set(22,mayRegister?1:0);
        }
        if(access==OWNER){
            var quality=d.audit(level,s,s.arms.keySet());
            for(var arm:Arm.values()){
                var check=quality.arms().get(arm);
                data.set(14+arm.ordinal(),check!=null?check.status().ordinal():quality.hub().status().ordinal());
            }
        }
    }
    int orderValue(int index){return data.get(index);}
    void edit(ServerPlayer p,OrbitOrdersWire.Edit e){
        if(p!=viewer||p.containerMenu!=this||!command||!stillValid(p)||!getCarried().isEmpty()
            ||e.arm()>3||e.flags()>3||e.quantity()<0||e.quantity()>32767||e.energy()<0||e.energy()>1000000
            ||e.low()<0||e.high()<0||e.high()>4000)return;
        var d=OrbitMachine.get(level);var s=d.stations.get(origin);
        if(d.invalid!=null||s==null||!s.printed||!OrbitMoving.active(level,s))return;
        var arm=Arm.values()[e.arm()];var a=s.arms.get(arm);
        if(a==null||!d.playerGate(level,new OrbitMachine.PortKey(s,arm),p))return;
        if(e.op()!=7)move.clear();
        if(e.op()==7){
            if(!move.confirm(s,level.getGameTime())){
                p.displayClientMessage(Component.literal("5 秒内再次点击确认拆迁"),true);
                broadcastChanges();return;
            }
            var printer=OrbitMachine.command(level,origin,p.getUUID());
            if(printer!=null&&printer.isWarp()){
                p.closeContainer();
                dev.voidaperture.orbitprint.WarpSurvival.recoverFromConsole(printer,p);
                return;
            }
        }
        boolean ok=switch(e.op()){
            case 0,15->{
                boolean enable=e.op()==15;
                if(enable?(s.program.enabled()||!FoldWorldProfile.active(level,FoldWorldProfile.STRUCTURES)):!s.program.enabled())yield false;
                var sample=a.ledger().sample();
                if(sample==null&&(e.quantity()!=0||e.high()!=0)||sample!=null&&e.high()>sample.capacity()||e.high()==0&&e.low()!=0||
                    e.high()!=0&&e.low()>=e.high()||
                    sample!=null&&sample.medium()==Medium.FLUID&&e.quantity()%1000!=0)yield false;
                var rule=new dev.voidaperture.orbit.OrbitOrders.Rule(e.quantity(),e.energy(),e.low(),e.high(),
                    e.high()>0&&a.ledger().buffer()<e.high(),(e.flags()&1)!=0,(e.flags()&2)!=0);
                if(!s.program.configure(arm,rule))yield false;
                if(enable)s.program.setEnabled(true);
                if(sample!=null&&e.quantity()>0)s.program.remember(arm,sample.key(),rule);
                yield true;
            }
            case 1->{
                if(!FoldWorldProfile.active(level,FoldWorldProfile.STRUCTURES))yield false;
                yield s.program.setEnabled(true);
            }
            case 2->{s.outputMask^=1<<arm.ordinal();s.ejectMask&=s.outputMask;s.epoch++;yield true;}
            case 3->FoldWorldProfile.active(level,FoldWorldProfile.PROCESS)&&
                s.program.addSubstrates(p.getMainHandItem(),Math.min(64-s.program.substrates(),p.getMainHandItem().getCount()));
            case 4->OrbitPresets.capture(level,p,s,s.presets,e.quantity());
            case 5,13->OrbitPresets.apply(level,p,s,s.presets,e.quantity(),x->s.program.rule(x).remaining()>0||
                s.program.hasStarted(x),e.op()==13);
            case 6->{
                s.program.cancel(arm);
                yield s.program.configure(arm,new dev.voidaperture.orbit.OrbitOrders.Rule(0,0,0,0,false,false,false));
            }
            case 7->OrbitMoving.seal(level,p,s,()->s.program.substrates()!=0||
                java.util.Arrays.stream(Arm.values()).anyMatch(x->s.program.hasStarted(x)||s.program.rule(x).remaining()!=0||s.program.rule(x).high()!=0));
            case 8->{
                if(!p.getMainHandItem().isEmpty())yield false;
                var wafers=s.program.takeSubstrates();
                if(wafers.isEmpty())yield false;
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,wafers);
                yield true;
            }
            case 9->s.program.prioritize(arm,e.quantity());
            case 10->s.program.prioritize(arm,-1);
            case 11->s.program.prioritize(arm,0);
            case 12->s.program.toggleSplit(arm);
            case 14->a.ledger().sample()!=null&&s.program.repeat(arm,a.ledger().sample().key(),a.ledger().buffer());
            default->false;
        };
        if(ok){d.setDirty();p.getInventory().setChanged();p.inventoryMenu.broadcastChanges();}
        p.displayClientMessage(Component.literal(ok?(e.op()==5?"预检通过，确认后才会换样":"穹轨设置已更新"):"操作未应用：请核对供能配置、样本、库存、订单或拆迁条件"),true);
        refresh(p,true);super.broadcastChanges();
    }
    boolean command(){return data.get(24)!=0;}
    boolean warped(){return data.get(24)==2;}
    int selection(){return data.get(18);}
    int printStatus(){return data.get(19);}
    int missing(){return data.get(20);}
    boolean printing(){return data.get(21)!=0;}
    boolean layers(){return data.get(23)!=0;}
    boolean registration(){return data.get(22)!=0;}
    int status(){return data.get(13)==0?3:data.get(0);}
    int health(int arm){return data.get(14+arm);}
    int value(int arm,int field){return data.get(1+arm*3+field);}
    @Override public void broadcastChanges(){
        if(level!=null&&viewer instanceof ServerPlayer p)refresh(p,level.getGameTime()%20==0);
        super.broadcastChanges();
    }
    @Override public void sendAllDataToRemote(){
        if(level!=null&&viewer instanceof ServerPlayer p)refresh(p,false);
        super.sendAllDataToRemote();
    }
    @Override public boolean stillValid(Player p){
        if(level==null)return true;
        return p instanceof ServerPlayer sp&&OrbitMachine.may(level,sp,origin)&&OrbitMachine.loaded(level,origin)
            &&(command?OrbitMachine.command(level,origin,p.getUUID())!=null:level.getBlockState(origin).is(OrbitMachine.CORE.get()));
    }
    @Override public boolean clickMenuButton(Player p,int action){
        if(!(p instanceof ServerPlayer sp)||p!=viewer||level==null||p.containerMenu!=this||!stillValid(p)||!getCarried().isEmpty())return false;
        var d=OrbitMachine.get(level);var s=d.stations.get(origin);
        if(d.invalid!=null )return false;
        if(s!=null&&(s.printed!=command||!OrbitMoving.active(level,s)))return false;
        if(action>=44&&action<48&&s!=null){
            var arm=Arm.values()[action-44];
            int bit=1<<arm.ordinal();
            if(!s.arms.containsKey(arm)||s.printed&&(s.outputMask&bit)==0||!d.playerGate(level,new OrbitMachine.PortKey(s,arm),sp))return false;
            s.ejectMask^=bit;
            d.setDirty();refresh(sp,true);super.broadcastChanges();return true;
        }
        if(command&&action==CONNECT_ALL){
            if(s==null)return false;
            int connected=0;
            for(var arm:Arm.values()){
                if(!s.arms.containsKey(arm)&&d.configure(level,sp,origin,arm,sp.getMainHandItem()))connected++;
            }
            refresh(sp,true);super.broadcastChanges();
            sp.displayClientMessage(Component.literal("接入 "+connected+" 条新分臂，未接入的请检查结构与权限"),true);
            return connected>0;
        }
        if(command&&action>=8){
            if(s==null||action<32||action>=44)return false;
            boolean ok=d.commandAction(level,sp,s,Arm.values()[(action-32)%4],(action-32)/4);
            if(ok)sp.inventoryMenu.broadcastChanges();
            if(!ok)p.displayClientMessage(Component.literal("请检查样本、主手物品、暂停状态及库存"),true);
            refresh(sp,true);super.broadcastChanges();return ok;
        }
        if(action==LayerBlueprintMenu.OPEN)return LayerBlueprintMenu.open(sp,()->d.layerPlan(level,sp,origin));
        if(action<0||action>15)return false;
        if(action>=8){
            if(!BuildPrinter.AVAILABLE)return false;
            if(action!=15&&s==null&&d.constructionWitness(origin,sp)==null&&!d.canRegisterConstruction(level,sp,origin))return false;
            boolean ok;
            if(action==15) ok=d.registerConstruction(level,sp,origin);
            else if(action<12){selected=Arm.values()[action-8];ok=true;}
            else {
                var plan=d.printPlan(level,sp,origin,selected);
                ok=plan!=null&&switch(action){
                    case 12 -> BuildPrinter.preview(plan,sp);
                    case 13 -> BuildPrinter.startOrPause(plan,sp);
                    case 14 -> BuildPrinter.cancel(plan,sp);
                    default -> false;
                };
            }
            if(ok&&action==13&&s!=null)d.expansionAppearance.put(origin.immutable(),selected);
            if(ok&&action==14)d.expansionAppearance.remove(origin);
            if(!ok)p.displayClientMessage(Component.translatable("orbit.va.reject"),true);
            refresh(sp,true);super.broadcastChanges();return ok;
        }
        var arm=Arm.values()[action%4];
        boolean ok=false;
        if(action<4){
            ok=d.configure(level,sp,origin,arm,p.getMainHandItem());
            if(ok)sp.inventoryMenu.broadcastChanges();
        }
        else if(d.invalid==null&&s!=null&&s.arms.containsKey(arm)){
            var a=s.arms.get(arm);s.arms.put(arm,new OrbitMachine.ArmState(a.ledger(),!a.enabled()));s.epoch++;d.dirty=true;d.setDirty();ok=true;
        }
        if(!ok) p.displayClientMessage(Component.translatable("orbit.va.reject"),true);
        refresh(sp,true);
        return ok;
    }
    @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}

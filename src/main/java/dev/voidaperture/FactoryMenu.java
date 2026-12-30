package dev.voidaperture;

import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import java.util.*;

final class FactoryMenu extends AbstractContainerMenu {
    final SimpleContainerData view=new SimpleContainerData(109);
    final R2Device device;
    long version,confirmUntil;
    int pending=-1;
    FactoryMenu(int id,Inventory inv){this(id,inv,null);}
    FactoryMenu(int id,Inventory inv,R2Device d){
        super(R2.FACTORY.get(),id);device=d;
        Container c=d==null?new SimpleContainer(9):d;
        if(d!=null)version=d.line.revision;
        for(int i=0;i<9;i++){
            final int idx=i;
            addSlot(new Slot(c,i,10+18*i,46){
                @Override public boolean mayPlace(ItemStack v){return d==null||d.line.accept(idx,v);}
                @Override public boolean mayPickup(Player p){return d==null||!d.line.locked(idx);}
            });
        }
        for(int i=0;i<36;i++)addSlot(new Slot(inv,i,10+18*(i%9),i<9?202:144+18*(i/9-1)));
        addDataSlots(view);refresh();
    }
    @Override public boolean stillValid(Player p){return device==null||device.stillValid(p)&&p.isAlive()&&!p.isSpectator()&&p.level().mayInteract(p,device.getBlockPos())&&device.canOpen(p);}
    void text(int offset,int n,String s){for(int i=0;i<n;i++)view.set(offset+i,i<s.length()?s.charAt(i):0);}
    String text(int offset,int n){StringBuilder b=new StringBuilder();for(int i=0;i<n&&view.get(offset+i)!=0;i++)b.append((char)view.get(offset+i));return b.toString();}
    int value(int i){return view.get(i)&65535;}
    int number(int i){return value(i)|(value(i+1)<<16);}
    void number(int i,int n){view.set(i,n&65535);view.set(i+1,n>>>16);}
    void refresh(){
        var d=device;if(d==null)return;
        var l=d.line;var r=l.recipe();var k=d.id();
        number(0,d.energy);number(2,d.capacity());number(4,d.rate);number(6,d.burn);
        view.set(8,d.progress);view.set(9,l.duration());view.set(10,l.count());view.set(11,l.red);
        view.set(12,l.paused?1:0);view.set(13,l.continuous?1:0);view.set(14,l.keep);view.set(15,l.filter);
        for(Direction f:Direction.values())view.set(16+f.ordinal(),l.mode(f)+(l.ports[f.ordinal()]==0?10:0));
        view.set(22,Item.getId(d.getBlockState().getBlock().asItem()));
        for(int i=0;i<3;i++)view.set(23+i,r!=null&&i<r.inputs().size()?Item.getId(R2.item(r.inputs().get(i))):0);
        view.set(26,r!=null?Item.getId(R2.item(r.output())):0);
        view.set(27,l.extra()!=null?Item.getId(R2.item(l.extra())):0);
        if(k.equals("abyss"))view.set(24,Item.getId(Items.NETHER_STAR));
        view.set(28,l.price());
        view.set(29,(l.protect?1:0)|(l.beam?2:0)|(l.donate?4:0)|(l.reserveFuel?8:0)|(l.scan?16:0)|(l.absorbing?32:0)|(l.ignited?64:0));
        text(30,36,d.status);text(66,36,d.getLevel().getGameTime()-l.flowTime<=20?l.flow:"暂无传输");
        view.set(102,l.front.ordinal());view.set(103,l.done?1:0);
        int mask=0;
        for(int i=0;i<4;i++)if(l.locked(i))mask|=1<<i;
        view.set(104,mask);view.set(105,(int)Math.min(32000,l.deliveries));
        view.set(106,Math.min(32000,Math.max(0,l.duration()-d.progress)));view.set(107,l.legacy?1:0);view.set(108,l.rule.isEmpty()?0:Item.getId(l.rule.getItem()));
    }
    @Override public void broadcastChanges(){refresh();super.broadcastChanges();}
    @Override public void clicked(int i,int b,ClickType type,Player p){
        if(!stillValid(p)||device!=null&&i>=0&&i<4&&device.line.locked(i))return;
        super.clicked(i,b,type,p);
    }
    @Override public ItemStack quickMoveStack(Player p,int i){
        if(!stillValid(p)||i<0||i>=slots.size())return ItemStack.EMPTY;
        Slot slot=slots.get(i);ItemStack v=slot.getItem(),copy=v.copy();
        if(v.isEmpty()||!slot.mayPickup(p))return ItemStack.EMPTY;
        if(i<9){if(!moveItemStackTo(v,9,45,true))return ItemStack.EMPTY;}
        else{
            boolean moved=false;
            for(int j=0;j<4&&!v.isEmpty();j++)if(getSlot(j).mayPlace(v))moved|=moveItemStackTo(v,j,j+1,false);
            if(!moved)return ItemStack.EMPTY;
        }
        if(v.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();
        slot.onTake(p,v);return copy;
    }
    static final int PORT_PICK=30;
    static int portChoice(int side,int mode){return PORT_PICK+side*Production.PORT.length+mode;}
    @Override public boolean clickMenuButton(Player p,int op){
        if(!(p instanceof ServerPlayer sp)||p.containerMenu!=this||device==null||!stillValid(p)||!p.mayBuild()||!getCarried().isEmpty())return false;
        var d=device;var l=d.line;var w=sp.serverLevel();
        if(version!=l.revision){Gate.note(sp,"其他玩家已修改 · 请重开面板");return false;}
        if(op==8||op==9){
            var q=l.fault;
            for(Direction f:Direction.Plane.HORIZONTAL)if(l.framed()&&!w.getBlockState(d.getBlockPos().relative(f)).is(R2.IRON.get()))q=d.getBlockPos().relative(f);
            if(op==8&&d.id().equals("spectrum")){if(l.signal(w,false))Gate.note(sp,"基准光可用");else Gate.note(sp,d.status);return true;}
            if(op==8){FactoryIO.probe(w,d,sp);return true;}
            if(q==null)q=d.getBlockPos();
            w.sendParticles(sp,net.minecraft.core.particles.ParticleTypes.END_ROD,true,q.getX()+.5,q.getY()+1.1,q.getZ()+.5,20,.35,.3,.35,.01);
            Gate.note(sp,q.toShortString()+" · "+d.status);return true;
        }
        if((op>=10||op==3||op==4)&&!l.edit(sp)){Gate.note(sp,"仅放置者可修改线路与特殊设置");return false;}
        if(op==4||op==21&&!l.absorbing||op==24){
            if(pending!=op||w.getGameTime()>confirmUntil){
                pending=op;confirmUntil=w.getGameTime()+100;
                Gate.note(sp,op==21?FactoryIO.preview(w,d)+" · 再按确认吸收":op==24?"强行退火会损毁原料 · 再按确认":"清空进度，不退已耗能量 · 再按确认");return true;
            }
        }
        pending=-1;
        if(op>=PORT_PICK&&op<portChoice(6,0)){
            int selection=op-PORT_PICK;
            l.ports[selection/Production.PORT.length]=selection%Production.PORT.length;
        }else switch(op){
            case 0,1->{l.continuous=op==1;l.done=false;l.paused=false;}
            case 2->l.paused=!l.paused;
            case 3->l.red=(l.red+1)%3;
            case 4->{
                if(d.id().equals("parallel")){
                    if(!l.paused||java.util.stream.IntStream.rangeClosed(5,8).anyMatch(i->!d.getItem(i).isEmpty())){Gate.note(sp,"请先暂停并清空四个产物槽");return false;}
                    d.job="";
                }
                l.clear();l.paused=true;
            }
            case 10,11,12,13,14,15->l.ports[op-10]=(l.ports[op-10]+1)%7;
            case 16->l.keep=switch(l.keep){case 0->1;case 1->4;case 4->16;case 16->32;default->0;};
            case 17->l.filter=(l.filter+1)%3;
            case 18->{l.front=l.front.getClockWise();w.setBlock(d.getBlockPos(),d.getBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,l.front),2);}
            case 19->{
                switch(d.id()){
                    case "well"->l.beam=!l.beam;
                    case "abyss"->l.protect=!l.protect;
                    case "spectrum"->{if(d.progress>0)return false;l.scan=!l.scan;
                        if(l.scan)Gate.note(sp,dev.voidaperture.hollow.HollowGate.qualified(w,l.owner)
                            ?"扫描副产间隙物质":"放置者未领取遗失碑奖励 · 扫描副产钻石");}
                    case "polar"->l.reserveFuel=!l.reserveFuel;
                    default->l.donate=!l.donate;
                }
            }
            case 20->{
                var sample=p.getOffhandItem();
                if(!sample.isEmpty()&&!MachineBoundary.mayHaul(sample))return false;
                l.rule=sample.isEmpty()?ItemStack.EMPTY:sample.copyWithCount(1);
                Gate.note(sp,l.rule.isEmpty()?"已清除物品过滤":"只发送 "+sample.getHoverName().getString());
            }
            case 21->{if(!d.id().equals("abyss")||!d.getItem(1).is(Items.NETHER_STAR))return false;l.absorbing=!l.absorbing;}
            case 24->{if(!d.id().equals("anneal")||!w.hasNeighborSignal(d.getBlockPos())||l.red!=1)return false;l.force=true;}
            default->{return false;}
        }
        version=++l.revision;d.setChanged();
        if((op>=10&&op<=15)||op==18||op>=PORT_PICK)d.itemFacesChanged();
        broadcastChanges();return true;
    }
}

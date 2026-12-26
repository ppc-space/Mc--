package dev.voidaperture;

import dev.voidaperture.orbit.OrbitProduction;
import dev.voidaperture.orbitprint.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.*;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.*;

/** Loaded only by Jade. All balances and timers come from the authoritative server tick. */
@WailaPlugin
public final class JadeMachines implements IWailaPlugin {
    private static final ResourceLocation ID=OrbitPrint.id("machine_status");
    private static final String KEY=ID.toString();
    @Override public void register(IWailaCommonRegistration r){
        var provider=new Data();
        r.registerBlockDataProvider(provider,Workshop.class);
        r.registerBlockDataProvider(provider,R2Device.class);
        r.registerBlockDataProvider(provider,WarehousePort.class);
        r.registerBlockDataProvider(provider,FoldEnergy.Bank.class);
        r.registerBlockDataProvider(provider,Printer.class);
        r.registerBlockDataProvider(provider,Member.class);
        r.registerBlockDataProvider(provider,OrbitMachine.Port.class);
        r.registerBlockDataProvider(provider,MachineReadout.stationType());
    }
    @Override public void registerClient(IWailaClientRegistration r){
        r.registerBlockComponent(new Display(),Block.class);
    }
    private static final class Data implements IServerDataProvider<BlockAccessor>{
        public ResourceLocation getUid(){return ID;}
        public void appendServerData(CompoundTag data,BlockAccessor a){
            if(!(a.getLevel() instanceof ServerLevel w))return;
            var be=a.getBlockEntity();
            if(be==null||be.isRemoved())return;
            var t=new CompoundTag();
            if(be instanceof R2Device d){t.putString("LE",d.reading());}
            else if(be instanceof WarehousePort){
                var station=Singularity.get(w).claims.get(a.getPosition());
                if(station==null)return;
                t.putInt("Supply",FoldEnergy.availableAt(w,station.pos,station.owner));
                if(station.phase==SingularityBlocks.Phase.CALCULATING){
                    t.putInt("Done",station.line.elapsed);
                    t.putInt("Total",station.goal);
                }else if(station.phase==SingularityBlocks.Phase.WHITE&&station.specimen!=null){
                    t.putInt("Done",station.line.progress);
                    t.putInt("Total",SingularityBlocks.PERIOD.get());
                }
            }else if(be instanceof Workshop m){
                t.putInt("Stored",m.value(8));
                t.putInt("Cap",m.generator()?FoldGeneratorBudget.cap(1):m.received.capacity());
                t.putInt("Status",m.paused?5:m.status);
                if(m.generator())t.putBoolean("Generating",true);
                if(!m.generator())t.putInt("Supply",FoldEnergy.availableAt(w,m.getBlockPos(),m.owner));
                if(m.generator()?m.value(3)>0:m.working()){
                    t.putInt("Done",m.generator()?FoldGeneratorBudget.CHIP-m.value(3):m.progress);
                    t.putInt("Total",m.generator()?FoldGeneratorBudget.CHIP:m.ticks());
                    if(m.generator())t.putInt("Rate",FoldGeneratorBudget.rate(1));
                }
            }else if(be instanceof FoldEnergy.Bank bank){
                if(bank.frozen)return;
                t.putInt("Stored",bank.balance.amount());
                t.putInt("Cap",bank.balance.capacity());
            }else{
                var origin=MachineReadout.read(w,be,t);
                if(origin!=null||be instanceof OrbitMachine.Port){
                    var d=OrbitMachine.get(w);
                    var s=origin!=null?d.stations.get(origin):d.claims.get(a.getPosition());
                    if(s!=null){
                        t.putInt("Supply",FoldEnergy.availableAt(w,s.origin,s.owner));
                        for(var entry:s.arms.entrySet()){
                            var arm=entry.getKey();var state=entry.getValue();
                            if(!state.enabled()||state.ledger().sample()==null)continue;
                            int duration=s.program.enabled()?s.program.duration(arm):OrbitProduction.PERIOD;
                            if(duration<=0)continue;
                            String key="Arm"+arm.ordinal();
                            t.putInt(key,s.program.enabled()?s.program.progress(arm):state.ledger().progress());
                            t.putInt(key+"Total",duration);
                        }
                    }
                }
            }
            if(!t.isEmpty())data.put(KEY,t);
        }
    }
    private static final class Display implements IBlockComponentProvider{
        private static final String[] STATES={"待机","加工中","等待材料","成品槽已满","等待折能","已暂停","配置受限","燃料配方异常","等待储能空间","请启用送能面"};
        public ResourceLocation getUid(){return ID;}
        private static void bar(ITooltip tip,int value,int total,String label,int color){
            if(total<=0)return;
            var h=IElementHelper.get();
            tip.add(h.progress(Math.min(1f,Math.max(0f,(float)value/total)),Component.literal(label),
                h.progressStyle().color(color).textColor(0xffffffff),BoxStyle.DEFAULT,false));
        }
        private static void time(ITooltip tip,String name,int done,int total,int rate){
            if(total<=0)return;
            double seconds=Math.ceil(Math.max(0,total-done)/(double)rate)/20;
            bar(tip,done,total,String.format(java.util.Locale.ROOT,"%s %d%% · 剩余 %.1f 秒",name,
                (int)(100L*done/total),seconds),0xff19776a);
        }
        public void appendTooltip(ITooltip tip,BlockAccessor a,IPluginConfig config){
            var data=a.getServerData();
            if(!data.contains(KEY))return;
            var t=data.getCompound(KEY);
            if(t.contains("LE"))tip.add(Component.literal(t.getString("LE")));
            int stored=t.getInt("Stored"),cap=t.getInt("Cap");
            bar(tip,stored,cap,"折能 "+stored+" / "+cap,0xff236fa2);
            if(t.contains("Supply"))tip.add(Component.literal("可用供能 "+t.getInt("Supply")+" 折能"));
            int status=t.getInt("Status");
            if(t.contains("Status")&&status>=0&&status<STATES.length)tip.add(Component.literal(status==1&&t.getBoolean("Generating")?"发电中":STATES[status]));
            time(tip,"工作",t.getInt("Done"),t.getInt("Total"),Math.max(1,t.getInt("Rate")));
            for(int i=0;i<4;i++){
                String k="Arm"+i;
                time(tip,"东北西南".substring(i,i+1)+"臂",t.getInt(k),t.getInt(k+"Total"),1);
            }
        }
    }
}

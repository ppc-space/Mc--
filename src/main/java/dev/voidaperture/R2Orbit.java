package dev.voidaperture;

import dev.voidaperture.orbit.OrbitShape.Arm;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Activation belongs to the array UUID, not a player, a station tier, or a copied item. */
final class R2Orbit extends SavedData {
    UUID active, depot;
    BlockPos location;
    int receipts;
    String world="";
    static void export(ServerLevel w,OrbitMachine.Station s){
        var state=get(w);
        if(!free(w,s)||state.depot==null||!w.dimension().location().toString().equals(state.world)||!w.isLoaded(state.location)
           ||!(w.getBlockEntity(state.location) instanceof R2Device target)||!target.id().equals("depot")||!state.depot.equals(target.identity()))return;
        for(Arm arm:Arm.values()){
            var key=new OrbitMachine.PortKey(s,arm);
            if(!OrbitMachine.get(w).gate(w,key))continue;
            int bit=1<<arm.ordinal();boolean sent=false;
            if(arm==Arm.W&&s.arms.get(arm).enabled()){
                for(var f:net.minecraft.core.Direction.values()){
                    var q=state.location.relative(f);
                    if(w.isLoaded(q)&&w.getBlockEntity(q) instanceof R2Device bank&&bank.battery()&&bank.line.allowed(target)&&bank.line.powerFace(f.getOpposite())&&bank.energy<bank.capacity()){
                        bank.energy=Math.min(bank.capacity(),bank.energy+1600000);bank.setChanged();sent=true;break;
                    }
                }
            }else{
                var data=s.arms.get(arm);var sample=data.ledger().sample();
                if(sample==null){if(arm==Arm.S)sent=true;}
                else if(data.enabled()&&(s.outputMask&bit)!=0){
                    if(sample.medium()==dev.voidaperture.orbit.OrbitProduction.Medium.FLUID){
                        var pipe=OrbitMachine.outputFluids(()->key,w);
                        var fluid=pipe.drain(1000,net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE);
                        if(fluid.getAmount()==1000)for(int i=0;i<45;i++)if(target.getItem(i).is(net.minecraft.world.item.Items.BUCKET)&&target.getItem(i).getCount()==1){
                            var actual=pipe.drain(1000,net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                            if(actual.getAmount()==1000){target.setItem(i,new ItemStack(actual.getFluid().getBucket()));sent=true;}
                            break;
                        }
                    }else{
                        var pipe=OrbitMachine.outputItems(()->key,w);
                        var v=pipe.extractItem(0,16,true);
                        if(!v.isEmpty())for(int i=0;i<45;i++){
                            var t=target.getItem(i);
                            if(!t.isEmpty()&&!ItemStack.isSameItemSameTags(v,t))continue;
                            int room=v.getMaxStackSize()-t.getCount();if(room<=0)continue;
                            var actual=pipe.extractItem(0,Math.min(room,v.getCount()),false);
                            if(!actual.isEmpty()){target.setItem(i,actual.copyWithCount(t.getCount()+actual.getCount()));sent=true;}
                            break;
                        }
                    }
                }
            }
            if(sent&&(state.receipts&bit)==0){
                state.receipts|=bit;state.setDirty();
                var p=w.getServer().getPlayerList().getPlayer(s.owner);
                if(p!=null)p.sendSystemMessage(net.minecraft.network.chat.Component.literal("穹轨 "+arm+" 臂回执 · "+Integer.bitCount(state.receipts)+" / 4"));
            }
        }
    }
    private static R2Orbit read(CompoundTag tag){
        R2Orbit state=new R2Orbit();if(tag.hasUUID("Active"))state.active=tag.getUUID("Active");
        if(tag.hasUUID("Depot")){state.depot=tag.getUUID("Depot");state.world=tag.getString("World");state.location=BlockPos.of(tag.getLong("DepotPos"));state.receipts=tag.getInt("Receipts");}
        return state;
    }
    @Override public CompoundTag save(CompoundTag tag){if(active!=null)tag.putUUID("Active",active);
        if(depot!=null){tag.putUUID("Depot",depot);tag.putString("World",world);tag.putLong("DepotPos",location.asLong());tag.putInt("Receipts",receipts);}
        return tag;}
    static R2Orbit get(ServerLevel w){
        return w.getServer().overworld().getDataStorage().computeIfAbsent(R2Orbit::read,R2Orbit::new,"va_firmament");
    }
    static boolean free(ServerLevel w,OrbitMachine.Station s){return s.arms.size()==4&&s.id.equals(get(w).active);}
    static boolean pay(ServerLevel w,OrbitMachine.Station s,int fee,BooleanSupplier commit){
        return free(w,s)?commit.getAsBoolean():FoldEnergy.tryWork(w,s.origin,s.owner,fee,commit);
    }
    static boolean use(ServerPlayer p,BlockPos pos,ItemStack signal){
        var w=p.serverLevel();
        if(!OrbitMachine.may(w,p,pos))return false;
        if(w.getBlockEntity(pos) instanceof R2Device storage&&storage.id().equals("depot")&&storage.line.edit(p)){
            var tag=signal.getOrCreateTag();tag.putUUID("Depot",storage.identity());tag.putLong("DepotPos",pos.asLong());tag.putString("DepotWorld",w.dimension().location().toString());
            Gate.note(p,"已选折距货栈 · 货栈旁放电池，备单个空桶");return true;
        }
        if(w.getBlockEntity(pos) instanceof R2Device d&&d.id().equals("energy31")){
            if(!d.canOpen(p)||!d.line.edit(p)){Gate.note(p,"无权使用电池");return true;}
            var tag=signal.getOrCreateTag();tag.putUUID("Battery",d.identity());tag.putLong("Source",pos.asLong());tag.putString("World",w.dimension().location().toString());
            Gate.note(p,"已绑定高贵电池 · 完整穹轨启动需要 64,000 LE");return true;
        }
        if(!OrbitMachine.controller(w.getBlockState(pos)))return false;
        var machine=OrbitMachine.get(w);var s=machine.stations.get(pos);var state=get(w);
        if(s==null||s.arms.size()!=4){Gate.note(p,"请先补齐穹轨四臂");return true;}
        if(state.active!=null){
            if(state.active.equals(s.id)){Gate.note(p,"穹轨已启动 · 无需持续供能");return true;}
            for(var level:w.getServer().getAllLevels())if(OrbitMachine.get(level).stations.values().stream().anyMatch(old->old.id.equals(state.active))){
                Gate.note(p,"已有另一座穹轨阵列处于启动状态");return true;
            }
        }
        for(Arm arm:Arm.values())if(!machine.gate(w,new OrbitMachine.PortKey(s,arm))){
            Gate.note(p,"请检查四臂结构与区块加载");return true;
        }
        var t=signal.getTag();
        if(t!=null&&t.contains("Source")&&w.dimension().location().toString().equals(t.getString("World"))){
            var q=BlockPos.of(t.getLong("Source"));
            R2Device dest=null;
            if(t.hasUUID("Depot")&&w.dimension().location().toString().equals(t.getString("DepotWorld"))){
                var at=BlockPos.of(t.getLong("DepotPos"));
                if(w.isLoaded(at)&&w.mayInteract(p,at)&&w.getBlockEntity(at) instanceof R2Device box&&box.id().equals("depot")&&box.line.edit(p)&&box.identity().equals(t.getUUID("Depot")))dest=box;
            }
            if(signal.is(R2.item("startup"))&&dest==null){Gate.note(p,"请先右击同维度的折距货栈并保持加载");return true;}
            if(dest!=null&&!s.owner.equals(p.getUUID())&&!p.hasPermissions(2)){Gate.note(p,"由阵列所有者确认货栈");return true;}
            if(w.isLoaded(q)&&w.mayInteract(p,q)&&w.getBlockEntity(q) instanceof R2Device d&&d.canOpen(p)&&d.line.edit(p)&&(!t.hasUUID("Battery")||t.getUUID("Battery").equals(d.identity()))&&d.activate()){
                state.active=s.id;state.depot=dest==null?null:dest.identity();state.receipts=0;
                if(dest!=null){state.location=dest.getBlockPos();state.world=w.dimension().location().toString();}
                state.setDirty();signal.shrink(1);Gate.note(p,"穹轨启动 · 四臂已锁定");return true;
            }
        }
        Gate.note(p,"先用阵列启动凭证绑定同维度、已加载且充满的高贵电池");return true;
    }
}

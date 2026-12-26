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
    UUID active;
    private static R2Orbit read(CompoundTag tag){
        R2Orbit state=new R2Orbit();if(tag.hasUUID("Active"))state.active=tag.getUUID("Active");return state;
    }
    @Override public CompoundTag save(CompoundTag tag){if(active!=null)tag.putUUID("Active",active);return tag;}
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
        if(w.getBlockEntity(pos) instanceof R2Device d&&d.id().equals("energy31")){
            var tag=signal.getOrCreateTag();tag.putLong("Source",pos.asLong());tag.putString("World",w.dimension().location().toString());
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
            if(w.isLoaded(q)&&w.mayInteract(p,q)&&w.getBlockEntity(q) instanceof R2Device d&&d.activate()){
                state.active=s.id;state.setDirty();signal.shrink(1);Gate.note(p,"穹轨启动 · 四臂已锁定");return true;
            }
        }
        Gate.note(p,"先用临时信标绑定同维度、已加载且充满的高贵电池");return true;
    }
}

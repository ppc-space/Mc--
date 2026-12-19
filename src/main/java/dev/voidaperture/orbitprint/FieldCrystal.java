package dev.voidaperture.orbitprint;

import dev.voidaperture.DeviceOptions;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import static dev.voidaperture.orbitprint.WarpPreview.*;

/** Links survive a power loss. Unloaded neighbours are never force-loaded for display. */
final class FieldCrystal extends Device {
    enum Mode implements StringRepresentable {
        UNLINKED(0),STANDBY(4),ACTIVE(13);
        final int light;
        Mode(int light){this.light=light;}
        static Mode of(boolean linked,boolean powered){
            return !linked?UNLINKED:powered?ACTIVE:STANDBY;
        }
        @Override public String getSerializedName(){return name().toLowerCase(Locale.ROOT);}
    }
    static final EnumProperty<Mode> MODE=EnumProperty.create("mode",Mode.class);
    FieldCrystal(){
        super(2);
        registerDefaultState(defaultBlockState().setValue(MODE,Mode.UNLINKED));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(MODE);}
    @Override public void animateTick(BlockState state,Level world,BlockPos at,RandomSource random){
        if(state.getValue(MODE)!=Mode.ACTIVE||random.nextInt(3)!=0)return;
        double theta=random.nextDouble()*Math.PI*2;
        world.addParticle(ParticleTypes.END_ROD,at.getX()+.5+.25*Math.cos(theta),at.getY()+.45,
            at.getZ()+.5+.25*Math.sin(theta),0,.016,0);
    }
    static boolean online(Node station){
        var w=station.getLevel();
        if(w==null||station.isRemoved()||station.rank==0)return false;
        int mask=0;
        for(int i=0;i<WarpUpgrade.PLAN.size();i++){
            var c=WarpUpgrade.PLAN.get(i);
            if(c.tier()>station.rank)break;
            var p=station.getBlockPos().offset(c.x(),c.y(),c.z());
            if(!w.hasChunkAt(p)||!w.getBlockState(p).is(c.block()))break;
            mask|=1<<i;
        }
        return WarpUpgrade.powersCrystals(station.rank,mask);
    }
    static List<BlockPos> ranges(Node station){
        if(station.crystals.isEmpty()||!online(station))return List.of();
        return station.crystals.stream().filter(pos->station.valid(pos,2)).toList();
    }
    // Rebuild the reverse index for legacy saves. A crystal may serve several stations.
    static void remember(Node station,BlockPos at){
        if(station.valid(at,2)){
            var crystal=(Node)station.getLevel().getBlockEntity(at);
            if(crystal.parents.add(station.getBlockPos())){crystal.setChanged();refresh(crystal);}
        }
    }
    static void forget(Node station,BlockPos at){
        if(station.valid(at,2)){
            var crystal=(Node)station.getLevel().getBlockEntity(at);
            if(crystal.parents.remove(station.getBlockPos())){crystal.setChanged();refresh(crystal);}
        }
    }
    static Mode refresh(Node crystal){
        var w=crystal.getLevel();var here=crystal.getBlockPos();
        boolean powered=false;
        for(var it=crystal.parents.iterator();it.hasNext();){
            var pos=it.next();
            if(!w.hasChunkAt(pos))continue;
            if(!crystal.valid(pos,0)||!(w.getBlockEntity(pos) instanceof Node station)||!station.crystals.contains(here)){
                it.remove();crystal.setChanged();continue;
            }
            if(!powered&&online(station))powered=true;
        }
        Mode mode=Mode.of(!crystal.parents.isEmpty(),powered);
        var state=crystal.getBlockState();
        if(state.is(DEVICES[2])&&state.getValue(MODE)!=mode)
            w.setBlock(here,state.setValue(MODE,mode),Block.UPDATE_CLIENTS);
        return mode;
    }
    static void removed(Node crystal){
        var w=crystal.getLevel();
        for(var pos:crystal.parents)if(crystal.valid(pos,0)){
            var station=(Node)w.getBlockEntity(pos);
            if(station.crystals.remove(crystal.getBlockPos())){
                if(station.stage==Stage.PLAN)station.coverage();
                station.sync();
            }
        }
    }
    static void panel(ServerPlayer p,Node crystal,Node station){
        var w=p.serverLevel();var at=crystal.getBlockPos();
        boolean bound=station!=null&&station.crystals.contains(at);
        if(bound)remember(station,at);
        Mode mode=refresh(crystal);
        String status=(mode==Mode.UNLINKED?"未链接":"已链接 "+crystal.parents.size()+" 座")+"    /    "+
            (mode==Mode.ACTIVE?"已激活":"未激活");
        if(station==null){
            DeviceOptions.open(p,at,"能量水晶",Component.literal(status+"\n先空手右击自己的折跃站，再回到此处管理链接。"),id->{},"关闭");
            return;
        }
        var pos=station.getBlockPos();
        String note=!bound?"尚未链接所选站 · 水平距离 24 至 32 格":
            online(station)?"所选站已激活 · 扩展半径 24 格":station.rank==0?"链接保留 · 请先组装一级折跃站":"链接保留 · 检查已升各层构件和区块加载";
        var info=Component.literal(status+"\n所选站  "+pos.toShortString()+"  ·  "+station.crystals.size()+" / 4\n"+note);
        DeviceOptions.open(p,at,"能量水晶",info,id->{
            if(w.hasChunkAt(pos)&&w.getBlockEntity(pos)==station&&w.getBlockEntity(at)==crystal
                &&crystal.allowed(p)&&station.allowed(p)&&station.crystals.contains(at)==bound)
                station.bind(p,at,2);
        },bound?"解除与所选站的链接":"链接所选折跃站");
    }
}

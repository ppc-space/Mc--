package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

final class FactoryBeacon {
    static final Set<String> CORES=Set.of("well","polar","parallel","grow","forge","kettle","abyss","logic","anneal","spectrum");
    private static boolean stop(ServerPlayer p,String s){Gate.note(p,s);return true;}
    static boolean use(ServerPlayer p,Surface surface,ItemStack stack){
        ServerLevel w=p.serverLevel();BlockPos pos=surface.pos();
        if(!OrbitMachine.may(w,p,pos))return false;
        if(w.getBlockEntity(pos) instanceof R2Device d&&d.id().equals("depot")){
            if(!d.line.edit(p)||!d.canOpen(p))return stop(p,"无权使用该货栈");
            String kind=CORES.stream().filter(k->d.getItem(0).is(R2.item(k))).findFirst().orElse("");
            if(kind.isEmpty())return stop(p,"货栈第一格放入十字框架加工核心");
            var tag=stack.getOrCreateTag();tag.putString("Template",kind);tag.putString("DepotLevel",w.dimension().location().toString());
            tag.putUUID("DepotId",d.identity());tag.putLong("DepotPos",pos.asLong());tag.remove("Aim");
            return stop(p,"已绑定 "+kind+" · 目标地面右击预览");
        }
        var tag=stack.getTag();if(tag==null||!tag.hasUUID("DepotId"))return stop(p,"先右击装有加工核心的折距货栈");
        String kind=tag.getString("Template");
        if(!CORES.contains(kind))return stop(p,"请重新绑定");
        if(Set.of("logic","spectrum","anneal").contains(kind)&&w.dimension()!=HollowGate.KEY)return stop(p,"该核心只能放在折光空腔");
        BlockPos target=pos.relative(surface.face());
        var cells=new ArrayList<BlockPos>();cells.add(target);
        for(Direction side:Direction.Plane.HORIZONTAL)cells.add(target.relative(side));
        for(var q:cells){
            if(!w.isLoaded(q)||!w.isInWorldBounds(q)||!w.getWorldBorder().isWithinBounds(q)||!w.isEmptyBlock(q)
               ||!w.mayInteract(p,q)||OrbitMachine.claimed(w,q)||!w.isUnobstructed(Blocks.IRON_BLOCK.defaultBlockState(),q,net.minecraft.world.phys.shapes.CollisionContext.empty()))
                return stop(p,"占用或无权放置 "+q.toShortString());
        }
        if(!w.isEmptyBlock(target.above()))return stop(p,"请保留核心上方净空");
        String dimension=w.dimension().location().toString();
        if(!tag.contains("Aim")||tag.getLong("Aim")!=target.asLong()||!dimension.equals(tag.getString("AimWorld"))||w.getGameTime()>tag.getLong("Until")||!p.isShiftKeyDown()){
            tag.putLong("Aim",target.asLong());tag.putString("AimWorld",dimension);tag.putLong("Until",w.getGameTime()+1200);
            for(var q:cells)w.sendParticles(p,ParticleTypes.END_ROD,true,q.getX()+.5,q.getY()+.5,q.getZ()+.5,30,.26,.28,.26,.01);
            return stop(p,"60 秒内潜行右击同一面确认 · 消耗信标、核心和四块隙铁");
        }
        for(var src:p.server.getAllLevels())if(src.dimension().location().toString().equals(tag.getString("DepotLevel"))){
            BlockPos q=BlockPos.of(tag.getLong("DepotPos"));
            if(!src.isLoaded(q)||!src.mayInteract(p,q)||!(src.getBlockEntity(q) instanceof R2Device depot)||!depot.id().equals("depot")
                ||!depot.identity().equals(tag.getUUID("DepotId"))||!depot.canOpen(p)||!depot.line.edit(p))break;
            var core=depot.getItem(0);
            if(!core.is(R2.item(kind))||core.hasTag())return stop(p,"货栈首格需要无附加数据的对应核心");
            int count=0;
            for(int i=1;i<45;i++)if(frame(depot.getItem(i)))count+=depot.getItem(i).getCount();
            if(count<4)return stop(p,"货栈缺少隙铁块");
            for(int i=0;i<5;i++){
                if(!w.setBlock(cells.get(i),i==0?((BlockItem)core.getItem()).getBlock().defaultBlockState():R2.IRON.get().defaultBlockState(),2)){
                    for(int j=0;j<i;j++)w.setBlock(cells.get(j),Blocks.AIR.defaultBlockState(),2);
                    return stop(p,"放置失败 · 材料未扣除");
                }
            }
            if(w.getBlockEntity(target) instanceof R2Device d){
                d.line.owner=p.getUUID();d.line.front=p.getDirection().getOpposite();w.setBlock(target,d.getBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,d.line.front),2);d.setChanged();
            }
            depot.removeItem(0,1);
            for(int i=1,left=4;i<45&&left>0;i++)if(frame(depot.getItem(i)))left-=depot.removeItem(i,left).getCount();
            stack.shrink(1);return stop(p,"货栈已交付 · 从核心下方供能");
        }
        return stop(p,"货栈离线或绑定失效");
    }
    static boolean frame(ItemStack v){return v.is(R2.IRON.get().asItem())&&!v.hasTag();}
}

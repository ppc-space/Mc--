package dev.voidaperture;

import dev.voidaperture.hollow.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.level.Level;
import java.util.*;

final class R2Player {
    private static final String AGE="VAHollowTicks",GLOW="VAHollowGlow";
    private static final int LIMIT=480*20;
    private static final BlockPos EXIT=new BlockPos(8,65,13);
    private static final String[] STAGES={"§a稳定","§b轻微折射","§e⚠ 空间失稳","§6严重侵蚀","§c§l临界崩解！立即返程"};
    private static int stage(int left){return left>300?0:left>180?1:left>90?2:left>30?3:4;}
    private static void refraction(ServerPlayer p,int stage){
        var w=p.serverLevel();
        w.sendParticles(p,ParticleTypes.END_ROD,false,p.getX(),p.getY()+1,p.getZ(),stage,.65,.45,.65,.01);
        if(stage<3)return;
        var dir=EXIT.getCenter().subtract(p.position()).normalize();
        for(int i=1;i<=4;i++){
            var q=p.position().add(dir.scale(.65*i));
            w.sendParticles(p,ParticleTypes.END_ROD,false,q.x,q.y+.5,q.z,1,0,0,0,0);
        }
    }
    record Destination(BlockPos from,BlockPos to,long deadline){}
    private static final Map<ServerPlayer,Destination> cache=new WeakHashMap<>();
    static void tick(ServerPlayer p){
        if(!p.isAlive())return;
        var w=p.serverLevel();var tag=p.getPersistentData();
        boolean hollow=w.dimension()==HollowGate.KEY;
        boolean timed=hollow&&!p.isSpectator()&&!p.isCreative();
        if(timed){
            var node=RuinNodes.nearest(p,6);
            int radius=node==null?0:RuinNodes.radius(w,node);
            double depth=node==null?Double.NEGATIVE_INFINITY:radius-Math.sqrt(node.distToCenterSqr(p.position()));
            var machine=Production.nearestShield(p,6);
            double machineDepth=machine==null?Double.NEGATIVE_INFINITY:
                Production.SHIELD_RADIUS-Math.sqrt(machine.getBlockPos().distToCenterSqr(p.position()));
            // Prefer the deepest field. Overlap never grants extra time.
            int kind=node==null?0:1,reserve=0;
            if(machineDepth>depth){
                depth=machineDepth;kind=2;radius=Production.SHIELD_RADIUS;
                node=machine.getBlockPos();
                reserve=machine.energy/(20*Production.SHIELD_COST);
                if(depth>=0)Production.sustain(machine);
            }
            boolean safe=depth>=0;
            int personal=tag.getInt(FieldStabilizer.KEY);
            if(!safe&&personal>0){
                safe=true;kind=3;radius=0;node=null;
                reserve=(personal+19)/20;
                tag.putInt(FieldStabilizer.KEY,personal-1);
            }
            int ticks=tag.getInt(AGE);
            if(safe)removeGlow(p);
            else{
                tag.putInt(AGE,++ticks);
                if(!p.hasEffect(MobEffects.GLOWING)){
                    p.addEffect(new MobEffectInstance(MobEffects.GLOWING,-1,0,false,false,false));
                    tag.putBoolean(GLOW,true);
                }
                if(ticks>=LIMIT){
                    ErosionSync.clear(p);clear(p);p.kill();return;
                }
            }
            int left=(LIMIT-ticks+19)/20,stage=stage(left);
            HollowHorizon.update(p,safe?0:stage);
            ErosionSync.send(p,new ErosionSync.State(left,stage,kind,node,radius,reserve,ErosionSync.nearby(p)));
            if(!safe){
                if(stage>0&&ticks%(stage>=3?10:40)==0)refraction(p,stage);
                if(stage>0&&stage(left+1)!=stage&&(ticks-1)%20==0){
                    p.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(),
                        net.minecraft.sounds.SoundSource.PLAYERS,.65f,1.4f-.18f*stage);
                    Gate.note(p,STAGES[stage]+" · 剩余 "+left+" 秒");return;
                }
                if(stage>=3&&ticks%20==0){
                    Gate.note(p,STAGES[stage]+" · "+left+" 秒 · 暗淡碑 "+bearing(p,EXIT));return;
                }
                if(stage>=3)return;
            }
            if(w.getGameTime()%120==0&&!p.isHolding(R2.item("guide"))&&!p.isHolding(R2.item("scope")))
                Gate.note(p,ShardGenerator.region(w,p.blockPosition()));
        }else{
            ErosionSync.clear(p);
            HollowHorizon.update(p,0);
            if(!hollow){
                if(tag.contains(AGE)||tag.contains(FieldStabilizer.KEY)||tag.contains(GLOW))clear(p);
            }else removeGlow(p);
        }
        if(w.getGameTime()%5!=0)return;
        if(hollow&&p.isHolding(R2.item("plan"))){
            if(w.getGameTime()%10!=0)return;
            var sites=ShardGenerator.firstArchives(w);
            int next=-1;
            for(int i=0;i<sites.length;i++)if(!Archive74.knows(p,i)&&
                    (next<0||sites[i].distToCenterSqr(p.position())<sites[next].distToCenterSqr(p.position())))next=i;
            if(next<0){Gate.note(p,"遗迹图鉴 3/3 · 对空右击查看修复材料");return;}
            String name=switch(next){case 0->"舰桥";case 1->"遗城档案室";default->"天环东站";};
            var to=sites[next];
            Gate.note(p,"§b首区档案 · "+name+" "+bearing(p,to)+" · Y "+to.getY()+" · 右击收录");
        }else if(p.isHolding(R2.item("scope"))){
            if(p.pick(6,0,false) instanceof net.minecraft.world.phys.BlockHitResult hit&&hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK){
                var machine=FactoryIO.core(w,hit.getBlockPos());
                if(machine!=null){Gate.note(p,machine.reading()+" · "+(w.getGameTime()-machine.line.flowTime<=20?machine.line.flow:"无流量"));return;}
            }
            double d=w.dimension()==Level.OVERWORLD?ApertureManager.get(w).nearestRift(p.position()):Double.POSITIVE_INFINITY;
            if(!Double.isFinite(d)){Gate.note(p,"示波器  ──────────  未找到裂隙");return;}
            StringBuilder sb=new StringBuilder("§b");
            for(int i=0;i<28;i++)sb.append("▁▂▃▄▅▆▇█".charAt((int)(3.5+3.49*Math.sin(i*.63+w.getGameTime()*.15)/(1+d/48))));
            Gate.note(p,(d<6?"§c裂隙临界 · 检查护甲 ":"")+sb+String.format(Locale.ROOT,"  §f%.1f 格",d));
        }else if(p.isHolding(R2.item("guide"))&&w.dimension()==HollowGate.KEY){
            var dest=cache.get(p);
            if(dest==null||dest.to!=null&&!ShardGenerator.available(w,p.getUUID(),dest.to)||dest.deadline<w.getGameTime()||!dest.from.closerThan(p.blockPosition(),96)){
                dest=new Destination(p.blockPosition(),ShardGenerator.nearest(w,p.blockPosition(),p.getUUID()),w.getGameTime()+1200);
                cache.put(p,dest);
            }
            var q=dest.to;
            if(q==null){Gate.note(p,"当前范围未探测到遗失碑");return;}
            double angle=Math.toDegrees(Math.atan2(p.getX()-q.getX(),q.getZ()-p.getZ()))-p.getYRot();
            Gate.note(p,"遗失碑  "+"↑↗→↘↓↙←↖".charAt(Math.floorMod((int)Math.round(angle/45),8))+"  "+(int)Math.sqrt(q.distToCenterSqr(p.position()))+" 格");
        }
    }
    static String bearing(ServerPlayer p,BlockPos q){
        double angle=Math.toDegrees(Math.atan2(p.getX()-q.getX(),q.getZ()-p.getZ()))-p.getYRot();
        return "↑↗→↘↓↙←↖".charAt(Math.floorMod((int)Math.round(angle/45),8))+" "+(int)Math.sqrt(q.distToCenterSqr(p.position()))+" 格";
    }
    static void clear(ServerPlayer p){p.getPersistentData().remove(AGE);p.getPersistentData().remove(FieldStabilizer.KEY);removeGlow(p);}
    static void removeGlow(ServerPlayer p){
        var tag=p.getPersistentData();
        if(tag.getBoolean(GLOW)&&p.hasEffect(MobEffects.GLOWING)&&p.getEffect(MobEffects.GLOWING).isInfiniteDuration())p.removeEffect(MobEffects.GLOWING);
        tag.remove(GLOW);
    }
}

package dev.voidaperture;

import dev.voidaperture.hollow.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.level.Level;
import java.util.*;

final class R2Player {
    private static final String AGE="VAHollowTicks",GLOW="VAHollowGlow";
    record Destination(BlockPos from,BlockPos to,long deadline){}
    private static final Map<ServerPlayer,Destination> cache=new WeakHashMap<>();
    static void tick(ServerPlayer p){
        if(!p.isAlive())return;
        var w=p.serverLevel();var tag=p.getPersistentData();
        if(w.dimension()==HollowGate.KEY&&!p.isSpectator()&&!p.isCreative()&&!R2.blackHoleRunning(w)){
            int ticks=tag.getInt(AGE)+1;
            tag.putInt(AGE,ticks);
            if(!p.hasEffect(MobEffects.GLOWING)){
                p.addEffect(new MobEffectInstance(MobEffects.GLOWING,-1,0,false,false,false));
                tag.putBoolean(GLOW,true);
            }
            if(ticks>=9600){
                clear(p);p.kill();return;
            }
            if(ticks%100==0||ticks>=9000&&ticks%20==0)Gate.note(p,"折光空腔 · 剩余 "+((9600-ticks)/20)+" 秒");
        }else if(tag.contains(AGE))clear(p);
        if(w.getGameTime()%5!=0)return;
        if(p.isHolding(R2.item("scope"))){
            double d=w.dimension()==Level.OVERWORLD?ApertureManager.get(w).nearestRift(p.position()):Double.POSITIVE_INFINITY;
            if(!Double.isFinite(d)){Gate.note(p,"示波器  ──────────  未找到裂隙");return;}
            StringBuilder sb=new StringBuilder("§b");
            for(int i=0;i<28;i++)sb.append("▁▂▃▄▅▆▇█".charAt((int)(3.5+3.49*Math.sin(i*.63+w.getGameTime()*.15)/(1+d/48))));
            Gate.note(p,sb+String.format(Locale.ROOT,"  §f%.1f 格",d));
        }else if(p.isHolding(R2.item("guide"))&&w.dimension()==HollowGate.KEY){
            var dest=cache.get(p);
            if(dest==null||dest.deadline<w.getGameTime()||!dest.from.closerThan(p.blockPosition(),96)){
                dest=new Destination(p.blockPosition(),ShardGenerator.nearest(w,p.blockPosition()),w.getGameTime()+1200);
                cache.put(p,dest);
            }
            var q=dest.to;
            if(q==null){Gate.note(p,"当前范围未探测到遗失碑");return;}
            double angle=Math.toDegrees(Math.atan2(p.getX()-q.getX(),q.getZ()-p.getZ()))-p.getYRot();
            Gate.note(p,"遗失碑  "+"↑↗→↘↓↙←↖".charAt(Math.floorMod((int)Math.round(angle/45),8))+"  "+(int)Math.sqrt(q.distToCenterSqr(p.position()))+" 格");
        }
    }
    static void clear(ServerPlayer p){
        var tag=p.getPersistentData();tag.remove(AGE);
        if(tag.getBoolean(GLOW)&&p.hasEffect(MobEffects.GLOWING)&&p.getEffect(MobEffects.GLOWING).isInfiniteDuration())p.removeEffect(MobEffects.GLOWING);
        tag.remove(GLOW);
    }
}

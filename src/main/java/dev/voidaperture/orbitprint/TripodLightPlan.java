package dev.voidaperture.orbitprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import static java.lang.Math.*;

/** Shared client/server particle paths, in block units relative to the dial. */
final class TripodLightPlan {
    static final int EXPIRY=20;
    static final class Claims {
        private Map<BlockPos,Integer> points=Map.of();
        private long refreshed;
        int at(BlockPos pos,long now){
            return now-refreshed>=EXPIRY?0:points.getOrDefault(pos,0);
        }
        long age(long now){return now-refreshed;}
        void replace(Map<BlockPos,Integer> next,long now,java.util.function.BiConsumer<BlockPos,Boolean> reconcile){
            var old=points;
            points=next;
            refreshed=now;
            for(var pos:old.keySet())if(!next.containsKey(pos))reconcile.accept(pos,true);
            next.forEach((pos,value)->reconcile.accept(pos,!value.equals(old.get(pos))));
        }
    }
    record Point(double x,double y,double z,double phase){}
    // A subset of the first 54 motes, so reduced particles retain the emitters.
    private static final int[] SOURCES={0,4,8,3,10,11,17,18,25,30,31,37,38,45,5,6,14};
    static Point particle(int i,double time,float spin){
        double seed=i*2.399963, phase=time*(.65+.14*cos(seed))+seed;
        if(i%4==0){
            double a=spin-2.29+(i%3)*2*PI/3;
            return new Point(11.46*sin(a)+.82*sin(a+phase),7.6+1.95*sin(phase),
                11.46*cos(a)+.82*cos(a+phase),phase);
        }
        double a=seed+.041*time,r=13.25+2.4*cos(seed*7)+.46*sin(phase);
        return new Point(r*sin(a),9.2+5.65*cos(3*seed)+.93*sin(phase),r*cos(a),phase);
    }
    static Map<BlockPos,Integer> sample(BlockPos center,int turns,int mode,double time,float spin){
        if(mode==0)return Map.of();
        var result=new HashMap<BlockPos,Integer>();
        for(int y=6;y<=14;y+=2)result.put(center.above(y),mode==2?15:13);
        for(int i:SOURCES){
            var p=particle(i,time,spin);
            int x=(int)round(p.x),y=(int)floor(p.y),z=(int)round(p.z);
            if(PrismPlan.TRIO.slot(x,y,z)>=0)continue;
            var at=center.offset(Blueprint.rotatedX(turns,x,z),y,Blueprint.rotatedZ(turns,x,z));
            result.merge(at,mode==2?13:10,Math::max);
        }
        return result;
    }
}

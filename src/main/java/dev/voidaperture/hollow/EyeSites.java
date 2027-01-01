package dev.voidaperture.hollow;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import dev.voidaperture.EyeCore;
import java.util.*;

/** The first descent starts behind the city. Other eyes lie under a minority of
 * settlements. No change to the old settlement RNG sequence or the guide sites. */
public final class EyeSites {
    public static final BlockPos FIRST=new BlockPos(8,23,-409);
    private static final WeakHashMap<ServerLevel,Set<Long>> missing=new WeakHashMap<>();
    private static boolean has(Hinterland.Town t){
        return (t.key()>>>56)<52&&t.rings().length==0;
    }
    private static Hinterland map(ServerLevel w){
        return Hinterland.get(w.getChunkSource().randomState().getOrCreateRandomFactory(HollowGate.KEY.location()).at(0,19,0).nextLong());
    }
    public static BlockPos near(ServerLevel w,BlockPos p){
        if(p.getY()>112||w.dimension()!=HollowGate.KEY)return null;
        BlockPos center=null;
        if(p.distSqr(FIRST)<88*88)center=FIRST;
        else for(var t:map(w).nearby(p.getX(),p.getZ())){
            if(!has(t)||Math.abs(t.x()-p.getX())>88||Math.abs(t.z()-p.getZ())>88)continue;
            var q=new BlockPos(t.x(),23,t.z());
            if(q.distSqr(p)<88*88){center=q;break;}
        }
        if(center==null||!w.isLoaded(center))return null;
        if(!w.getBlockState(center).is(EyeCore.block())){
            missing.computeIfAbsent(w,k->new HashSet<>()).add(center.asLong());
            return null;
        }
        return center;
    }
    private static boolean available(ServerLevel w,Set<Long> absent,BlockPos at){
        if(absent.contains(at.asLong()))return false;
        if(w.isLoaded(at)&&!w.getBlockState(at).is(EyeCore.block())){
            absent.add(at.asLong());
            return false;
        }
        return !EyeCore.restored(w,at);
    }
    public static BlockPos locate(ServerLevel w,BlockPos p){
        var absent=missing.computeIfAbsent(w,k->new HashSet<>());
        BlockPos best=available(w,absent,FIRST)?FIRST:null;
        double range=best==null?Double.MAX_VALUE:p.distSqr(best);
        var h=map(w);
        int s=Hinterland.TILE,cx=Math.floorDiv(p.getX(),s),cz=Math.floorDiv(p.getZ(),s);
        for(int n=0;n<=14;n++){
            if(range<Math.pow(Math.max(0,n-1)*s,2))break;
            for(int a=-n;a<=n;a++)for(int b=-n;b<=n;b++){
                if(Math.max(Math.abs(a),Math.abs(b))!=n)continue;
                for(var t:h.towns(cx+a,cz+b))if(has(t)){
                    var q=new BlockPos(t.x(),23,t.z());
                    if(q.distSqr(p)<range&&available(w,absent,q)){best=q;range=q.distSqr(p);}
                }
            }
        }
        return best;
    }
    static void draw(ShardGenerator.Strata c,int x,int z,long seed,Hinterland.Town[] towns){
        int dx=x-8,dz=z+409;
        if(Math.abs(dx)<=65&&Math.abs(dz)<=65)AbyssEye.draw(c,dx,dz,seed);
        if(Math.abs(dx)<=3&&dz>=57&&dz<=190){
            int y=22+Math.min(78,(dz-56)*78/133);
            ramp(c,dx,dz,y);
        }
        for(var t:towns){
            if(!has(t))continue;
            int u=x-t.x(),v=z-t.z();
            if(Math.abs(u)<=65&&Math.abs(v)<=65)AbyssEye.draw(c,u,v,t.key());
            if(Math.abs(u)<=3&&v>=57&&v<=102)ramp(c,u,v,22+Math.min(42,v-56));
        }
    }
    private static void ramp(ShardGenerator.Strata c,int u,int v,int y){
        int a=Math.abs(u);
        c.clear(y+1,y+6);
        c.put(y-2,Blocks.POLISHED_BASALT);
        c.put(y-1,Blocks.DEEPSLATE_TILES);
        c.put(y,a==2?v%7==0?Blocks.SEA_LANTERN:Blocks.AMETHYST_BLOCK:Blocks.POLISHED_DEEPSLATE);
        if(a==3){
            c.put(y+1,Blocks.POLISHED_BLACKSTONE_BRICKS);
            if(v%14==0)for(int i=2;i<=4;i++)c.put(y+i,i==4?Blocks.SEA_LANTERN:Blocks.PURPUR_PILLAR);
        }
    }
}

package dev.voidaperture.hollow;

import java.util.*;
import net.minecraft.core.BlockPos;
import static dev.voidaperture.hollow.ShardGenerator.field;

/** Tiles only index a spatial point process. Any tile may have zero or several candidates.
 * A lower random rank wins within 472 blocks, including across tile edges. The decision
 * reads raw neighbours, never previously generated chunks or traversal order. */
final class Hinterland {
    static final int TILE=512, GAP=472;
    static final int SHIP=3;
    private record Point(int x,int z,long rank,double density){}
    record Port(BlockPos pos,int type,Turn turn,boolean relic){}
    record Town(int x,int z,long key,Turn turn,Port[] ports,HollowHorizon.Arc[] rings){}
    // Three integral shears give a reversible rotation. No duplicated cache, anchor or staircase.
    record Turn(int quarters,double k,double s){
        static Turn of(double angle){
            int q=(int)Math.round(angle/(Math.PI/2));
            double residual=angle-q*Math.PI/2;
            return new Turn(q&3,Math.tan(residual*.5),Math.sin(residual));
        }
        long local(int x,int z){
            for(int n=0;n<quarters;n++){int t=x;x=-z;z=t;}
            int u=x-(int)Math.round(k*z);
            int v=z+(int)Math.round(s*u);
            u-=(int)Math.round(k*v);
            return ((long)u<<32)|(v&0xffffffffL);
        }
    }
    private static final class Bounded<T> extends LinkedHashMap<Long,T>{
        @Override protected boolean removeEldestEntry(Map.Entry<Long,T> e){return size()>256;}
    }
    private static final ThreadLocal<Hinterland> LOCAL=new ThreadLocal<>();
    final long seed;
    private final Bounded<Point[]> raw=new Bounded<>();
    private final Bounded<Town[]> filtered=new Bounded<>(),nearby=new Bounded<>();
    private long lastKey;
    private Town[] last;
    private Hinterland(long seed){this.seed=seed;}
    static Hinterland get(long seed){
        var h=LOCAL.get();
        if(h==null||h.seed!=seed){h=new Hinterland(seed);LOCAL.set(h);}
        return h;
    }
    private static long key(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    static double wilderness(long seed,int x,int z){
        int u=x+(int)(field(seed+601,x,z,394)*203);
        int v=z+(int)(field(seed+602,x,z,471)*197);
        return field(seed+603,u,v,907)+.32*field(seed+604,u,v,319);
    }
    private Point[] candidates(int i,int j){
        long id=key(i,j);
        var old=raw.get(id);if(old!=null)return old;
        var rng=new SplittableRandom(seed^(i*73428767123L+j*91283189611L));
        var found=new ArrayList<Point>();
        // Poisson arrivals within a bucket, then spatially varying thinning.
        for(double t=rng.nextDouble();t>0&&t>Math.exp(-3.25);t*=rng.nextDouble()){
            int x=i*TILE+rng.nextInt(TILE),z=j*TILE+rng.nextInt(TILE);
            long rank=rng.nextLong();
            double lottery=rng.nextDouble();
            if(Math.hypot(x-8,z+16)<720)continue;
            double land=wilderness(seed,x,z);
            if(land<-.34)continue;
            double d=field(seed+675,x+(int)(land*413),z,1691)+.41*field(seed+676,x,z,580)+.15*land;
            if(d>-.19&&lottery<.09+1.35*(d+.19))found.add(new Point(x,z,rank,d));
        }
        var result=found.toArray(Point[]::new);raw.put(id,result);return result;
    }
    private boolean accepted(Point p,int i,int j){
        for(int a=i-1;a<=i+1;a++)for(int b=j-1;b<=j+1;b++)
            for(var q:candidates(a,b)){
                if(q.rank>p.rank||q.rank==p.rank&&(q.x>p.x||q.x==p.x&&q.z>=p.z))continue;
                int dx=q.x-p.x,dz=q.z-p.z;
                if(dx*dx+dz*dz<GAP*GAP)return false;
            }
        return true;
    }
    Town[] towns(int i,int j){
        long id=key(i,j);var old=filtered.get(id);if(old!=null)return old;
        var list=new ArrayList<Town>();
        for(var p:candidates(i,j))if(accepted(p,i,j))list.add(settle(p));
        var result=list.toArray(Town[]::new);filtered.put(id,result);return result;
    }
    Town[] nearby(int x,int z){
        int i=Math.floorDiv(x,TILE),j=Math.floorDiv(z,TILE);
        long id=key(i,j);
        if(last!=null&&id==lastKey)return last;
        var result=nearby.get(id);
        if(result==null){
            var list=new ArrayList<Town>();
            for(int a=i-1;a<=i+1;a++)for(int b=j-1;b<=j+1;b++)
                for(var t:towns(a,b))if(t.x>=i*TILE-400&&t.x<(i+1)*TILE+400&&
                    t.z>=j*TILE-400&&t.z<(j+1)*TILE+400)list.add(t);
            result=list.toArray(Town[]::new);nearby.put(id,result);
        }
        lastKey=id;return last=result;
    }
    static Turn heading(SplittableRandom rng){
        // Reduce half angle near pi by using exact quarter turns.
        return Turn.of(rng.nextDouble(-Math.PI,Math.PI));
    }
    private Town settle(Point p){
        var rng=new SplittableRandom(p.rank);
        int count=1+rng.nextInt(p.density>.32?5:3);
        var ports=new ArrayList<Port>();
        // No evenly spaced satellite slots: docks may all gather on one shore.
        double coast=rng.nextDouble()*Math.PI*2;
        int offset=rng.nextInt(4);
        for(int tries=0;ports.size()<count&&tries<64;tries++){
            double angle=coast+rng.nextDouble(-1,1)*(tries<6?1.53:Math.PI);
            double reach=115+rng.nextDouble()*59;
            int x=p.x+(int)Math.round(reach*Math.cos(angle)),z=p.z+(int)Math.round(reach*Math.sin(angle));
            boolean free=true;
            for(var port:ports)if(Math.hypot(x-port.pos.getX(),z-port.pos.getZ())<86){free=false;break;}
            if(!free)continue;
            int type=(offset+ports.size())%4;
            ports.add(new Port(new BlockPos(x,60+rng.nextInt(12),z),type,heading(rng),ports.isEmpty()||rng.nextInt(6)==0));
        }
        var rings=new ArrayList<HollowHorizon.Arc>();
        if(rng.nextDouble()<.26){
            int form=rng.nextInt(5);
            int x=p.x+rng.nextInt(-33,34),z=p.z+rng.nextInt(-33,34);
            float phase=(float)rng.nextDouble(-Math.PI,Math.PI);
            rings.add(BrokenOrbit.variant(x,z,form,phase,rng));
            if(form==1)rings.add(BrokenOrbit.variant(x+rng.nextInt(56,92),z+rng.nextInt(-50,51),0,phase+2.2f,rng));
        }
        return new Town(p.x,p.z,p.rank,heading(rng),ports.toArray(Port[]::new),rings.toArray(HollowHorizon.Arc[]::new));
    }
    HollowHorizon.Arc[] horizon(int i,int j){
        var list=new ArrayList<HollowHorizon.Arc>();
        int x=i*128+64,z=j*128+64;
        if(Math.hypot(x-8,z+158)<705)list.add(BrokenOrbit.first(seed));
        for(int u=Math.floorDiv(x-960,TILE);u<=Math.floorDiv(x+960,TILE);u++)
            for(int v=Math.floorDiv(z-960,TILE);v<=Math.floorDiv(z+960,TILE);v++)
                for(var t:towns(u,v))for(var a:t.rings)
                    if(Math.hypot(x-a.x(),z-a.z())<a.radius()+580)list.add(a);
        return list.toArray(HollowHorizon.Arc[]::new);
    }
}

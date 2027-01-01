package dev.voidaperture.hollow;

import dev.voidaperture.FrontierVault;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Independent expedition sites. A tile indexes a random number of candidates.
 * Neighbour priority is based on raw positions, independent of chunk visit order. */
public final class Frontier77 {
    private static final int N=512, SPACING=362, EXTENT=142;
    private static final String[] NAMES={"断舰坞","镜晶圣殿","深层熔井"};
    private static final String[] AREAS={"碎片漂流带","光谱结晶区","深层裂谷区"};
    private record Site(int x,int z,long key,int kind,Hinterland.Turn turn){
        BlockPos vault(){return new BlockPos(x,FrontierRuin.height(kind),z);}
        BlockPos entry(){
            // Undo the three integral shears in reverse order.
            int v=FrontierRuin.entryZ(kind);
            int u=(int)Math.round(turn.k()*v);
            v-=(int)Math.round(turn.s()*u);
            u+=(int)Math.round(turn.k()*v);
            for(int i=0;i<turn.quarters();i++){int t=u;u=v;v=-t;}
            return new BlockPos(x+u,switch(kind){case 0->77;case 1->105;default->65;},z+v);
        }
    }
    private static final class Tiles extends LinkedHashMap<Long,Site[]>{
        @Override protected boolean removeEldestEntry(Map.Entry<Long,Site[]> e){return size()>256;}
    }
    private static final ThreadLocal<Frontier77> LOCAL=new ThreadLocal<>();
    private final Tiles raw=new Tiles(),filtered=new Tiles(),near=new Tiles();
    private final long seed;
    private long lastKey;
    private Site[] last;
    private Frontier77(long seed){this.seed=seed;}
    private static Frontier77 get(long seed){
        var map=LOCAL.get();
        if(map==null||map.seed!=seed){map=new Frontier77(seed);LOCAL.set(map);}
        return map;
    }
    private static Frontier77 get(ServerLevel w){
        return get(w.getChunkSource().randomState().getOrCreateRandomFactory(HollowGate.KEY.location()).at(0,19,0).nextLong());
    }
    private static long key(int i,int j){return ((long)i<<32)^(j&0xffffffffL);}
    private boolean clear(int x,int z){
        if(Math.hypot(x-8,z+16)<680||Hinterland.wilderness(seed,x,z)<-.25)return false;
        var cities=Hinterland.get(seed);
        int cx=Math.floorDiv(x,N),cz=Math.floorDiv(z,N);
        for(int i=cx-1;i<=cx+1;i++)for(int j=cz-1;j<=cz+1;j++)
            for(var t:cities.towns(i,j)){
                if(Math.hypot(x-t.x(),z-t.z())<365)return false;
                for(var a:t.rings())if(Math.hypot(x-a.x(),z-a.z())<a.radius()+158)return false;
            }
        return true;
    }
    private Site[] raw(int i,int j){
        long id=key(i,j);
        var known=raw.get(id);
        if(known!=null)return known;
        var list=new ArrayList<Site>();
        var r=new SplittableRandom(seed^0x3bd5134a967L^i*7920718171L^j*473174467L);
        for(double a=r.nextDouble();a>Math.exp(-2.6);a*=r.nextDouble()){
            int x=i*N+r.nextInt(N),z=j*N+r.nextInt(N);
            long priority=r.nextLong();
            double field=ShardGenerator.field(seed+77009,x,z,1280);
            if(r.nextDouble()>.58+.65*field||!clear(x,z))continue;
            list.add(new Site(x,z,priority,Province77.kind(seed,x,z),Hinterland.heading(new SplittableRandom(priority))));
        }
        var result=list.toArray(Site[]::new);raw.put(id,result);return result;
    }
    private Site[] sites(int i,int j){
        long id=key(i,j);
        var known=filtered.get(id);
        if(known!=null)return known;
        var list=new ArrayList<Site>();
        next:for(var p:raw(i,j)){
            for(int a=i-1;a<=i+1;a++)for(int b=j-1;b<=j+1;b++)for(var q:raw(a,b)){
                if(q.key>p.key||q.key==p.key&&(q.x>p.x||q.x==p.x&&q.z>=p.z))continue;
                int dx=q.x-p.x,dz=q.z-p.z;
                if(dx*dx+dz*dz<SPACING*SPACING)continue next;
            }
            list.add(p);
        }
        var result=list.toArray(Site[]::new);filtered.put(id,result);return result;
    }
    private Site[] nearby(int x,int z){
        int i=Math.floorDiv(x,N),j=Math.floorDiv(z,N);
        long id=key(i,j);
        if(last!=null&&lastKey==id)return last;
        var known=near.get(id);
        if(known==null){
            var list=new ArrayList<Site>();
            for(int a=i-1;a<=i+1;a++)for(int b=j-1;b<=j+1;b++)for(var t:sites(a,b))
                if(t.x>=i*N-EXTENT&&t.x<(i+1)*N+EXTENT&&t.z>=j*N-EXTENT&&t.z<(j+1)*N+EXTENT)list.add(t);
            known=list.toArray(Site[]::new);near.put(id,known);
        }
        lastKey=id;return last=known;
    }
    static void draw(ShardGenerator.Strata c,long seed,int x,int z){
        for(var t:get(seed).nearby(x,z)){
            int dx=x-t.x,dz=z-t.z;
            if(Math.abs(dx)>EXTENT||Math.abs(dz)>EXTENT)continue;
            long uv=t.turn.local(dx,dz);
            int u=(int)(uv>>32),v=(int)uv;
            if(Math.abs(u)<=96&&Math.abs(v)<=96)FrontierRuin.draw(c,u,v,t.key,t.kind);
        }
    }
    public static boolean valid(ServerLevel w,BlockPos pos,int kind){
        if(w.dimension()!=HollowGate.KEY)return false;
        for(var s:get(w).sites(Math.floorDiv(pos.getX(),N),Math.floorDiv(pos.getZ(),N)))
            if(kind==s.kind&&pos.equals(s.vault()))return true;
        return false;
    }
    static String region(long seed,int x,int z){
        for(var s:get(seed).nearby(x,z))if(Math.hypot(x-s.x,z-s.z)<=90)return NAMES[s.kind];
        return AREAS[Province77.kind(seed,x,z)];
    }
    private static final WeakHashMap<ServerLevel,Set<Long>> absent=new WeakHashMap<>();
    private static boolean available(ServerPlayer p,Site site){
        var w=p.serverLevel();
        var at=site.vault();
        var misses=absent.computeIfAbsent(w,k->new HashSet<>());
        if(misses.contains(at.asLong())||FrontierVault.claimed(p,at))return false;
        if(w.isLoaded(at)&&!w.getBlockState(at).is(FrontierVault.block(site.kind))){
            misses.add(at.asLong());return false;
        }
        return true;
    }
    private Site find(ServerPlayer p,int wanted){
        var at=p.blockPosition();
        int i=Math.floorDiv(at.getX(),N),j=Math.floorDiv(at.getZ(),N);
        double limit=4096*4096;
        Site best=null;
        for(int n=0;n<=8&&Math.max(0,n-1)*N<=Math.sqrt(limit);n++)
            for(int a=-n;a<=n;a++)for(int b=-n;b<=n;b++){
                if(Math.max(Math.abs(a),Math.abs(b))!=n)continue;
                for(var t:sites(i+a,j+b)){
                    if((wanted&(1<<t.kind))==0)continue;
                    double d=at.distSqr(t.vault());
                    if(d<limit&&available(p,t)){best=t;limit=d;}
                }
            }
        return best;
    }
    private static final class Route{
        int mode,mask;
        Site target;
        BlockPos start;
        boolean entered;
        long until;
    }
    private static final WeakHashMap<ServerPlayer,Route> routes=new WeakHashMap<>();
    public static String cycle(ServerPlayer p){
        var r=routes.computeIfAbsent(p,k->new Route());
        r.mode=(r.mode+1)%4;r.start=null;
        return "遗迹追踪 · "+(r.mode==0?"自动补齐缺少的遗珍":NAMES[r.mode-1]);
    }
    public record Hint(BlockPos pos,String label){}
    public static Hint hint(ServerPlayer p){
        var r=routes.computeIfAbsent(p,k->new Route());
        int mask=FrontierVault.mask(p);
        long now=p.serverLevel().getGameTime();
        if(r.start==null||r.mask!=mask||now>=r.until||!r.start.closerThan(p.blockPosition(),256)
                ||r.target!=null&&!available(p,r.target)){
            int wanted=r.mode==0?(7&~mask):1<<(r.mode-1);
            var site=get(p.serverLevel()).find(p,wanted);
            if(!Objects.equals(site,r.target))r.entered=false;
            r.target=site;r.start=p.blockPosition();r.mask=mask;r.until=now+600;
        }
        var t=r.target;
        String mode=r.mode==0?"自动":NAMES[r.mode-1];
        if(t==null)return new Hint(null,mode+" · 4096 格内无新目标 · 对空右击切换");
        var entry=t.entry();
        if(entry.closerToCenterThan(p.position(),15)||t.vault().closerToCenterThan(p.position(),45))r.entered=true;
        var dest=r.entered?t.vault():entry;
        return new Hint(dest,NAMES[t.kind]+(r.entered?" · 宝库":" · 入口")+" Y"+dest.getY()+" · "+Integer.bitCount(mask&7)+"/3");
    }
}

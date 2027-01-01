package dev.voidaperture.hollow;

import dev.voidaperture.FrontierVault;
import dev.voidaperture.Survey78;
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
    private static final String[] GRAND={"逐风空港","棱镜天文台","地脉铸城"};
    private static final String[] POSTS={"漂流缆车站","分光晶室","裂谷泵房"};
    private static final String[] CHANNEL={"主遗迹","新式主遗迹","区域分站","六景补全"};
    private record Site(int x,int z,long key,int kind,Hinterland.Turn turn,boolean post){
        // Use a low bit independent of the signed priority used in thinning.
        boolean grand(){return !post&&(key&0x4000L)!=0;}
        boolean present(ServerLevel w){
            var state=w.getBlockState(vault());
            return post?state.is(Survey78.block(kind)):state.is(FrontierVault.block(kind))||state.is(FrontierVault.grand(kind));
        }
        String name(ServerLevel w){
            if(post)return POSTS[kind];
            return w.isLoaded(vault())?title(w,vault(),kind):(grand()?GRAND:NAMES)[kind];
        }
        BlockPos vault(){return new BlockPos(x,post?Outpost78.height(kind):FrontierRuin.height(kind),z);}
        BlockPos entry(){
            // Undo the three integral shears in reverse order.
            int v=post?34:FrontierRuin.entryZ(kind);
            int u=(int)Math.round(turn.k()*v);
            v-=(int)Math.round(turn.s()*u);
            u+=(int)Math.round(turn.k()*v);
            for(int i=0;i<turn.quarters();i++){int t=u;u=v;v=-t;}
            int y=post?switch(kind){case 0->91;case 1->117;default->52;}:
                    switch(kind){case 0->77;case 1->105;default->65;};
            return new BlockPos(x+u,y,z+v);
        }
    }
    private static final class Tiles extends LinkedHashMap<Long,Site[]>{
        @Override protected boolean removeEldestEntry(Map.Entry<Long,Site[]> e){return size()>256;}
    }
    private static final ThreadLocal<Frontier77> LOCAL=new ThreadLocal<>();
    private final Tiles raw=new Tiles(),filtered=new Tiles(),near=new Tiles();
    private final Tiles postRaw=new Tiles(),postSites=new Tiles();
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
            list.add(new Site(x,z,priority,Province77.kind(seed,x,z),Hinterland.heading(new SplittableRandom(priority)),false));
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
    // A separate random stream keeps every R7.7 primary centre and turn stable.
    // Small buildings can occupy outskirts, but never the empty void provinces.
    private boolean postClear(int x,int z){
        if(Math.hypot(x-8,z+16)<610||Hinterland.wilderness(seed,x,z)<-.32)return false;
        int cx=Math.floorDiv(x,N),cz=Math.floorDiv(z,N);
        var map=Hinterland.get(seed);
        for(int i=cx-1;i<=cx+1;i++)for(int j=cz-1;j<=cz+1;j++){
            for(var t:sites(i,j))if(Math.hypot(x-t.x,z-t.z)<213)return false;
            for(var city:map.towns(i,j)){
                if(Math.hypot(x-city.x(),z-city.z())<275)return false;
                for(var a:city.rings())if(Math.hypot(x-a.x(),z-a.z())<a.radius()+83)return false;
            }
        }
        return true;
    }
    private Site[] postCandidates(int i,int j){
        long id=key(i,j);
        var cached=postRaw.get(id);
        if(cached!=null)return cached;
        var list=new ArrayList<Site>();
        var r=new SplittableRandom(seed^0x895cabe2a1L^i*86567875183L^j*5211848927L);
        for(double a=r.nextDouble();a>Math.exp(-3.8);a*=r.nextDouble()){
            int x=i*N+r.nextInt(N),z=j*N+r.nextInt(N);
            long priority=r.nextLong();
            double chance=.59+.53*ShardGenerator.field(seed+7821,x,z,720);
            if(r.nextDouble()>chance||!postClear(x,z))continue;
            list.add(new Site(x,z,priority,Province77.kind(seed,x,z),Hinterland.heading(new SplittableRandom(priority)),true));
        }
        var result=list.toArray(Site[]::new);postRaw.put(id,result);return result;
    }
    private Site[] posts(int i,int j){
        long id=key(i,j);
        var known=postSites.get(id);
        if(known!=null)return known;
        var list=new ArrayList<Site>();
        next:for(var p:postCandidates(i,j)){
            for(int a=i-1;a<=i+1;a++)for(int b=j-1;b<=j+1;b++)for(var q:postCandidates(a,b)){
                if(q.key>p.key||q.key==p.key&&(q.x>p.x||q.x==p.x&&q.z>=p.z))continue;
                int dx=q.x-p.x,dz=q.z-p.z;
                if(dx*dx+dz*dz<208*208)continue next;
            }
            list.add(p);
        }
        var result=list.toArray(Site[]::new);postSites.put(id,result);return result;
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
            for(int a=i-1;a<=i+1;a++)for(int b=j-1;b<=j+1;b++)for(var t:posts(a,b))
                if(t.x>=i*N-62&&t.x<(i+1)*N+62&&t.z>=j*N-62&&t.z<(j+1)*N+62)list.add(t);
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
            int extent=t.post?40:96;
            if(Math.abs(u)>extent||Math.abs(v)>extent)continue;
            if(t.post)Outpost78.draw(c,u,v,t.key,t.kind);
            else if(t.grand())GrandSites78.draw(c,u,v,t.key,t.kind);
            else FrontierRuin.draw(c,u,v,t.key,t.kind);
        }
    }
    public static boolean valid(ServerLevel w,BlockPos pos,int kind){
        if(w.dimension()!=HollowGate.KEY)return false;
        for(var s:get(w).sites(Math.floorDiv(pos.getX(),N),Math.floorDiv(pos.getZ(),N)))
            if(kind==s.kind&&pos.equals(s.vault()))return true;
        return false;
    }
    public static boolean validSurvey(ServerLevel w,BlockPos pos,int kind){
        if(w.dimension()!=HollowGate.KEY)return false;
        for(var s:get(w).posts(Math.floorDiv(pos.getX(),N),Math.floorDiv(pos.getZ(),N)))
            if(kind==s.kind&&pos.equals(s.vault()))return true;
        return false;
    }
    public static String title(ServerLevel w,BlockPos pos,int kind){
        return (w.isLoaded(pos)&&w.getBlockState(pos).is(FrontierVault.grand(kind))?GRAND:NAMES)[kind];
    }
    public static int theme(ServerLevel w,BlockPos anchor){
        int x=anchor.getX(),z=anchor.getZ();
        if(anchor.getY()>=140)return 3;
        if(anchor.getY()<40||anchor.getY()==101)return 4;
        var map=get(w);
        for(var t:map.nearby(x,z))if(!t.post&&t.entry().distSqr(anchor)<12*12)return t.kind;
        return Province77.kind(map.seed,x,z);
    }
    static String region(ServerLevel w,long seed,int x,int z){
        for(var s:get(seed).nearby(x,z)){
            if(Math.hypot(x-s.x,z-s.z)>(s.post?42:90))continue;
            if(w.isLoaded(s.vault())&&s.present(w))return s.name(w);
        }
        return AREAS[Province77.kind(seed,x,z)];
    }
    private static final WeakHashMap<ServerLevel,Set<Long>> absent=new WeakHashMap<>();
    private static boolean available(ServerPlayer p,Site site,int channel){
        var w=p.serverLevel();
        var at=site.vault();
        var misses=absent.computeIfAbsent(w,k->new HashSet<>());
        if(misses.contains(at.asLong())||(site.post?Survey78.claimed(p,at):FrontierVault.claimed(p,at)))return false;
        if(w.isLoaded(at)&&!site.present(w)){
            misses.add(at.asLong());return false;
        }
        if(channel==1&&w.isLoaded(at)&&!w.getBlockState(at).is(FrontierVault.grand(site.kind))){
            legacy.computeIfAbsent(w,k->new HashSet<>()).add(at.asLong());return false;
        }
        return channel!=1||!legacy.getOrDefault(w,Collections.emptySet()).contains(at.asLong());
    }
    private static final WeakHashMap<ServerLevel,Set<Long>> legacy=new WeakHashMap<>();
    private static boolean modern(ServerLevel w,Site t){
        if(!t.grand())return false;
        if(legacy.getOrDefault(w,Collections.emptySet()).contains(t.vault().asLong()))return false;
        if(w.isLoaded(t.vault())&&w.getBlockState(t.vault()).is(FrontierVault.block(t.kind))){
            legacy.computeIfAbsent(w,k->new HashSet<>()).add(t.vault().asLong());return false;
        }
        return true;
    }
    private Site find(ServerPlayer p,int wanted,int channel){
        var at=p.blockPosition();
        int i=Math.floorDiv(at.getX(),N),j=Math.floorDiv(at.getZ(),N);
        double limit=4096*4096;
        Site best=null;
        for(int n=0;n<=8&&Math.max(0,n-1)*N<=Math.sqrt(limit);n++)
            for(int a=-n;a<=n;a++)for(int b=-n;b<=n;b++){
                if(Math.max(Math.abs(a),Math.abs(b))!=n)continue;
                for(var t:channel==2?posts(i+a,j+b):sites(i+a,j+b)){
                    if(channel==1&&!t.grand())continue;
                    int bit=t.kind+(channel==3&&modern(p.serverLevel(),t)?3:0);
                    if((wanted&(1<<bit))==0)continue;
                    double d=at.distSqr(t.vault());
                    if(d<limit&&available(p,t,channel)){best=t;limit=d;}
                }
            }
        return best;
    }
    private static final class Route{
        int mode,mask,channel;
        Site target;
        BlockPos start;
        boolean entered;
        long until;
    }
    private static final WeakHashMap<ServerPlayer,Route> routes=new WeakHashMap<>();
    public static String cycle(ServerPlayer p){
        var r=routes.computeIfAbsent(p,k->new Route());
        if(p.isShiftKeyDown()){r.channel=(r.channel+1)%CHANNEL.length;r.mode=0;}
        else r.mode=(r.mode+1)%4;
        r.start=null;r.target=null;r.entered=false;
        if(r.channel==3){
            int mask=FrontierVault.styles(p);
            var missing=new StringJoiner("、");
            for(int i=0;i<6;i++)if((mask&(1<<i))==0)missing.add((i<3?NAMES:GRAND)[i%3]);
            return "六景补全 · "+(r.mode==0?"自动":AREAS[r.mode-1])+" · 本册还缺 "+missing;
        }
        return CHANNEL[r.channel]+" · "+(r.mode==0?"自动补齐缺少的地区":AREAS[r.mode-1]);
    }
    public record Hint(BlockPos pos,String label){}
    public static Hint hint(ServerPlayer p){
        var r=routes.computeIfAbsent(p,k->new Route());
        boolean six=r.channel==3;
        int mask=six?FrontierVault.styles(p):r.channel==2?Survey78.mask(p):FrontierVault.mask(p);
        int wanted=r.mode==0?(7&~mask):1<<(r.mode-1);
        if(six)wanted=(r.mode==0?63:9<<(r.mode-1))&~mask;
        long now=p.serverLevel().getGameTime();
        if(r.start==null||r.mask!=mask||now>=r.until||!r.start.closerThan(p.blockPosition(),256)
                ||r.target!=null&&(!available(p,r.target,r.channel)
                ||six&&(wanted&(1<<(r.target.kind+(modern(p.serverLevel(),r.target)?3:0))))==0)){
            var site=wanted==0?null:get(p.serverLevel()).find(p,wanted,r.channel);
            if(!Objects.equals(site,r.target))r.entered=false;
            r.target=site;r.start=p.blockPosition();r.mask=mask;r.until=now+600;
        }
        var t=r.target;
        String mode=CHANNEL[r.channel]+(r.mode==0?"自动":AREAS[r.mode-1]);
        if(wanted==0)return new Hint(null,mode+" · 本区已集齐 · 对空右击切换");
        if(t==null)return new Hint(null,mode+" · 4096 格内无新目标 · 对空右击切换");
        var entry=t.entry();
        if(entry.closerToCenterThan(p.position(),15)||t.vault().closerToCenterThan(p.position(),t.post?19:45))r.entered=true;
        var dest=r.entered?t.vault():entry;
        return new Hint(dest,t.name(p.serverLevel())+(r.entered?t.post?" · 终端":" · 宝库":" · 入口")+" Y"+dest.getY()+" · "+Integer.bitCount(mask)+(six?"/6":"/3"));
    }
}

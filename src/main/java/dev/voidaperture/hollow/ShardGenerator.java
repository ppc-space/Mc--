package dev.voidaperture.hollow;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Broken ring basin. All geometry uses absolute coordinates and world seed. */
public final class ShardGenerator extends ChunkGenerator {
    public static final Codec<ShardGenerator> CODEC = Biome.CODEC.fieldOf("biome")
            .xmap(ShardGenerator::new, g -> g.biome).codec();
    private final Holder<Biome> biome;
    static final BlockPos EXIT = new BlockPos(8, 65, 13);
    static final BlockPos LAND = new BlockPos(8, 65, 9);
    static final int FLOOR = 64;
    private static final int CELL = 96;
    private ShardGenerator(Holder<Biome> biome) {
        super(new FixedBiomeSource(biome));
        this.biome = biome;
    }
    @Override protected Codec<ShardGenerator> codec() { return CODEC; }
    @Override public int getGenDepth() {return 192;}
    @Override public int getSeaLevel() {return 0;}
    @Override public int getMinY() {return 0;}
    @Override public int getSpawnHeight(LevelHeightAccessor a) { return FLOOR + 1; }
    @Override public void buildSurface(WorldGenRegion l, StructureManager m, RandomState r, ChunkAccess c){}
    @Override public void spawnOriginalMobs(WorldGenRegion r){}
    @Override public void applyBiomeDecoration(WorldGenLevel l,ChunkAccess c,StructureManager m){}
    @Override public void addDebugScreenInfo(List<String> l,RandomState r,BlockPos p){}
    @Override public void applyCarvers(WorldGenRegion l, long s, RandomState r, BiomeManager b,
        StructureManager m, ChunkAccess c, GenerationStep.Carving step){}

    // Each cell's central point is uniquely addressable. The origin cell has
    // two fixed targets and a return portal, not a farmable per-trip chest.
    static BlockPos siteAt(int x, int z, RandomState random) {
        int cx = Math.floorDiv(x - 8 + CELL/2, CELL), cz = Math.floorDiv(z - 8 + CELL/2, CELL);
        if (cx == 0 && cz == 0) return new BlockPos(x < 8 ? -16 : 32,65,-24);
        var rng = random.getOrCreateRandomFactory(HollowGate.KEY.location()).at(cx, 0, cz);
        return new BlockPos(cx*CELL + 8 + rng.nextInt(39)-19, 59 + rng.nextInt(13),
                            cz*CELL + 8 + rng.nextInt(39)-19);
    }

    private static boolean neighbour(BlockPos p){
        return Math.abs(Math.floorDiv(p.getX()+40,CELL))+Math.abs(Math.floorDiv(p.getZ()+40,CELL))==1;
    }
    private static boolean present(BlockPos p,RandomState r){
        if(neighbour(p))return true;
        return r.getOrCreateRandomFactory(HollowGate.KEY.location()).at(p.getX(),-4,p.getZ()).nextInt(10)<3;
    }
    static final BlockPos FIRST=new BlockPos(32,65,-24);
    static final BlockPos WEST=new BlockPos(-16,65,-24);
    private static boolean relic(BlockPos p,RandomState r){
        if(p.equals(FIRST))return true;
        if(p.equals(WEST))return false;
        return r.getOrCreateRandomFactory(HollowGate.KEY.location()).at(p.getX(),-5,p.getZ()).nextInt(1000)<65;
    }
    public static boolean available(net.minecraft.server.level.ServerLevel w,java.util.UUID player,BlockPos site){
        var ledger=HollowLedger.get(w);
        if(!ledger.available(player,site))return false;
        if(w.isLoaded(site)&&!w.getBlockState(site).is(HollowContent.RELIC.get())){
            // Generated in an older world, or removed by an administrator.
            ledger.markMissing(site);
            return false;
        }
        return true;
    }
    public static BlockPos nearest(net.minecraft.server.level.ServerLevel w,BlockPos pos,java.util.UUID player){
        var r=w.getChunkSource().randomState();BlockPos best=null;double dist=Double.MAX_VALUE;
        for(var site:List.of(FIRST,WEST)){
            if(relic(site,r)&&available(w,player,site)&&site.distSqr(pos)<dist){
                best=site;dist=site.distSqr(pos);
            }
        }
        for(int n=0;n<=88;n++){
            if(dist<Math.pow(Math.max(0,n-2)*CELL,2))break;
            for(int i=-n;i<=n;i++)for(int j=-n;j<=n;j++){
                if(Math.max(Math.abs(i),Math.abs(j))!=n)continue;
                var site=siteAt(pos.getX()+i*CELL,pos.getZ()+j*CELL,r);
                if(site.equals(FIRST)||site.equals(WEST)||site.distSqr(pos)>=dist)continue;
                if(!present(site,r)||!relic(site,r)||!available(w,player,site))continue;
                best=site;dist=site.distSqr(pos);
            }
        }
        return best;
    }
    // A single sampler feeds actual chunks, height queries and structure probes.
    static final class Strata {
        final Block[] cells=new Block[192];
        int low=192, high=-1;
        void put(int y, Block b){
            if(y<0||y>=192)return;
            cells[y]=b;
            low=Math.min(low,y); high=Math.max(high,y);
        }
        void clear(int lo,int hi){
            if(lo<=hi&&hi>=0&&lo<cells.length)Arrays.fill(cells,Math.max(0,lo),Math.min(hi,191)+1,null);
        }
        BlockState at(int y){
            return (cells[y]==null?Blocks.AIR:cells[y]).defaultBlockState();
        }
    }
    private static double smooth(double t){
        t=Math.max(0,Math.min(1,t));return t*t*(3-2*t);
    }
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    private static double sample(long seed,int x,int z){
        long h=seed+x*341873128712L+z*132897987541L;
        h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;
        h=(h^(h>>>27))*0x94d049bb133111ebL;
        return ((h^(h>>>31))>>>11)*0x1.0p-52-1;
    }
    private static double field(long seed,int x,int z,int scale){
        int a=Math.floorDiv(x,scale),b=Math.floorDiv(z,scale);
        double u=smooth(Math.floorMod(x,scale)/(double)scale);
        double v=smooth(Math.floorMod(z,scale)/(double)scale);
        return mix(mix(sample(seed,a,b),sample(seed,a+1,b),u),
                   mix(sample(seed,a,b+1),sample(seed,a+1,b+1),u),v);
    }

    private static boolean eastDock(BlockPos site){
        return Math.floorDiv(site.getX()+40,CELL)==1&&Math.floorDiv(site.getZ()+40,CELL)==0;
    }
    private static boolean vessel(BlockPos site,RandomState r){
        return eastDock(site)||(!neighbour(site)&&present(site,r)&&
            r.getOrCreateRandomFactory(HollowGate.KEY.location()).at(site.getX(),-6,site.getZ()).nextInt(25)<3);
    }
    private static Strata column(int x,int z,RandomState r){
        var c=new Strata();
        var factory=r.getOrCreateRandomFactory(HollowGate.KEY.location());
        long seed=factory.at(0,19,0).nextLong();
        int u=x-8,v=z+16,a=Math.abs(u);
        double radius=Math.hypot(u,v), edge=Math.abs(radius-24);
        double folds=field(seed,x,z,34), rough=field(seed+1,x,z,9);
        double shelf=field(seed+2,x,z,68)+.46*folds+.13*rough;
        // Folded shelves and open faults. Blend to a deliberately level inner promenade.
        double blend=smooth((radius-30)/22);
        double shore=mix((radius-14)/15+.14*rough,shelf+.19,blend);
        int rise=(int)Math.round(5*Math.sin(Math.PI*Math.min(1,Math.max(0,(Math.atan2(a,v)-.23)/1.31))));
        int road=64+(u<0?-rise:rise);
        double top=mix(road,55+15*folds+7*rough+12*shore,smooth((edge-4)/10));
        double depth=6+Math.min(17,Math.max(0,shore*21))+rough*4;
        BlockPos site=siteAt(x,z,r);
        int dx=x-site.getX(),dz=z-site.getZ();
        double dist=Math.hypot(dx,dz);
        boolean far=!site.equals(FIRST)&&!site.equals(WEST);
        boolean ruin=far&&dist<22&&present(site,r);
        boolean ship=far&&Math.abs(dx)<=18&&Math.abs(dz)<=26&&vessel(site,r);
        int type=-1;
        if(far&&dist<25&&present(site,r)&&!ship){
            type=neighbour(site)?(site.getX()<-40?0:site.getX()>55?1:2):
                 factory.at(site.getX(),-7,site.getZ()).nextInt(3);
        }
        if(type>=0&&Expedition.reserveLower(site.getX(),site.getZ()))type=0;
        if(ruin){
            double weight=smooth((22-dist)/12);
            top=mix(top,site.getY()-1,weight);
            shore=Math.max(shore,(15-dist)/14+.09*rough);
        }
        boolean dock=Math.hypot(u,z-9)<=9;
        double zone=field(seed+513,x,z,176);
        if(radius>54&&zone<-.33&&!ruin)shore-=.28;
        if(!ruin&&radius>42){
            continents(c,seed,x,z,radius,rough,zone);
            optics(c,seed,x,z,zone);
        }
        boolean plaza=!far&&dist<=6;
        int y=dock||plaza?64:(int)Math.round(top);
        boolean lane=edge<2&&v>=-9;
        if(shore>0||dock||plaza||lane){
            int base=Math.max(4,y-(int)depth-(int)(3*sample(seed,x,z)));
            Block surface=folds>.25?Blocks.TUFF:folds<-.33?Blocks.BLACKSTONE:Blocks.SMOOTH_BASALT;
            if(edge<3.5||dock||plaza||ruin&&dist<7)surface=Blocks.POLISHED_DEEPSLATE;
            if(lane&&edge<.84&&a>=3)
                surface=u>0?Blocks.YELLOW_TERRACOTTA:Blocks.AMETHYST_BLOCK;
            if(lane&&edge<.68&&a>=3&&Math.round(Math.atan2(a,v)*24)%7==0)surface=Blocks.SEA_LANTERN;
            if(dock&&(!lane||a<3))surface=Math.hypot(u,z-9)>8?Blocks.SMOOTH_QUARTZ:Blocks.CALCITE;
            if(dock&&a==2&&z>=10)surface=z%3==1?Blocks.SEA_LANTERN:Blocks.CYAN_TERRACOTTA;
            if((plaza||ruin)&&Math.abs(dist-3)<.55)
                surface=dx==0||dz==0?Blocks.SEA_LANTERN:site.equals(WEST)?Blocks.AMETHYST_BLOCK:Blocks.YELLOW_TERRACOTTA;
            c.put(y,surface);
            for(int k=base;k<y;k++){
                int band=Math.floorMod(k+(int)(3*rough+6*folds),14);
                Block rock=k==base?Blocks.BASALT:band==0?Blocks.CALCITE:band<4?Blocks.TUFF:band<9?Blocks.DEEPSLATE:Blocks.BLACKSTONE;
                // Veins are confined to the dark bed, keeping the much larger land mass economical.
                if(k>base&&k<y-1&&band>=9&&folds>.12){
                    int ore=factory.at(x,k,z).nextInt(1000);
                    if(ore<24)rock=ore==0?Blocks.ANCIENT_DEBRIS:Block.byItem(dev.voidaperture.R2.item(ore<8?"refraction_ore":"rift_iron_ore"));
                }
                c.put(k,rock);
            }
            if(dock&&a==4&&z==14){
                for(int k=65;k<=71;k++)c.put(k,k==70?Blocks.SEA_LANTERN:Blocks.DEEPSLATE_TILES);
            }
            if(x==8&&z==13)c.put(65,HollowContent.EXIT.get());
            if(x==8&&z==9){c.put(63,Blocks.CYAN_TERRACOTTA);c.put(64,Blocks.POLISHED_DEEPSLATE);}
            if(!far&&dist==0)c.put(65,site.equals(WEST)?dev.voidaperture.R2.CACHE.get():HollowContent.RELIC.get());


            if(plaza)landmark(c,dx,dz,y,site.equals(WEST),site.equals(FIRST));
        }
        layers(c,seed,x,z,radius,rough,dx,dz,dist,site.getY()-1,type);

        if(type>=0&&dx==-2&&dz==1)c.put(site.getY(),dev.voidaperture.RuinNodes.dormant());
        // A mine has no upper deck, so the eastern ring can pass over its roof.
        if(type<0||dist>13||type==0&&x>=90&&x<=156&&z>=-216&&z<=-103)
            BrokenOrbit.draw(c,seed,x,z);
        // The crown is independent of the ground. Its centre hangs above the chasm.
        if(a<=29&&z>=-47&&z<=-30)crown(c,u,z);
        if(ship)ResearchShip.draw(c,dx,dz,site.getY()-1,seed^site.asLong());
        Expedition.draw(c,x,z,seed);
        if(x>=38&&x<=124&&z>=-26&&z<=29)
            Expedition.dock(c,x,z,siteAt(104,8,r));
        if(x==114&&z==-157)c.put(160,dev.voidaperture.ArchiveTerminal.ring());
        if(x==114&&z==-159)c.put(160,dev.voidaperture.RuinNodes.dormant());
        if(ruin&&dist==0&&relic(site,r))c.put(site.getY(),HollowContent.RELIC.get());
        return c;
    }

    // Continuous fields cross cell boundaries. Cells only anchor individual buildings.
    private static void layers(Strata c,long seed,int x,int z,double radius,double rough,
                               int dx,int dz,double dist,int mid,int type){
        if(radius<35)return;
        double fade=smooth((radius-35)/31);
        double fault=field(seed+17,x,z,51);
        double drift=field(seed+11,x,z,85);
        double low=.45-Math.abs(fault)+rough*.19-(1-fade);
        double high=drift+.26*field(seed+22,x,z,23)-.32-(1-fade);
        boolean mine=type==0||type==2, sky=type==1||type==2;
        double w=type<0?0:smooth((24-dist)/12);
        if(mine)low=Math.max(low,(17-dist)/18);
        if(sky)high=Math.max(high,(16-dist)/20);
        if(low>0){
            int floor=(int)Math.round(mix(20+fault*12+rough*4,mid-40,mine?w:0));
            int root=Math.max(2,floor-4-(int)(low*16+rough*2));
            for(int k=root;k<=floor;k++){
                Block b=k==floor?Blocks.BLACKSTONE:k<root+2?Blocks.BASALT:Blocks.DEEPSLATE;
                double ore=sample(seed+37*k,x,z);
                if(k>root&&ore>.945&&rough>.10)
                    b=Block.byItem(dev.voidaperture.R2.item(ore>.985?"refraction_ore":"rift_iron_ore"));
                c.put(k,b);
            }
            if(rough<-.46&&sample(seed+83,x,z)>.94&&dist>12){
                int n=2+(int)(low*7);
                for(int k=1;k<=n;k++)c.put(floor+k,k==n?Blocks.SEA_LANTERN:Blocks.AMETHYST_BLOCK);
            }
        }
        if(high>0){
            int roof=(int)Math.round(mix(125+drift*11+rough*6,mid+80,sky?w:0));
            int keel=roof-3-(int)(high*15);
            for(int k=keel;k<=roof;k++)c.put(k,k==roof?Blocks.CALCITE:
                    k==keel+1?Blocks.AMETHYST_BLOCK:k<roof-2?Blocks.PURPUR_BLOCK:Blocks.TUFF);
        }
        if(type>=0&&dist<=12)station(c,dx,dz,mid,mine,sky);
    }

    // Square helix, forty treads per turn. Landings always open to the south.
    private static int tread(int x,int z){
        if(z==5)return Math.floorMod(x,40);
        if(x==5)return 10-z;
        if(z==-5)return 20-x;
        return 30+z;
    }
    private static void station(Strata c,int x,int z,int mid,boolean mine,boolean sky){
        int a=Math.abs(x),b=Math.abs(z),r=Math.max(a,b);
        int bottom=mine?mid-40:mid, top=sky?mid+80:mid;
        Block frame=Blocks.POLISHED_BLACKSTONE_BRICKS;
        Block light=Blocks.SEA_LANTERN;
        // Hollow out the shaft even where a natural cliff passes through it.
        if(r<=6)for(int y=bottom+1;y<=top+5;y++)c.cells[y]=null;
        if(r==5){
            int step=tread(x,z);
            for(int y=bottom+step;y<=top;y+=40){
                c.put(y-1,frame);
                c.put(y,step%5==0?light:Blocks.POLISHED_DEEPSLATE);
            }
        }
        if(a==4&&b==4)
            for(int y=bottom;y<=top+4;y++)c.put(y,(y-bottom)%10==3?light:frame);
        // Each floor has an open centre and a lit passage across the south edge.
        for(int y=bottom;y<=top;y+=40){
            if(r<5||r>=6&&r<=9||r==5&&x==0&&z==5)
                c.put(y,r==8&&(a==0||b==0)?light:r==9?frame:Blocks.DEEPSLATE_TILES);
            if(r==5&&!(x==0&&z==5)&&y==bottom)c.put(y,frame);
            if(a==0&&z>=6&&z<=9)c.put(y,z==8?light:Blocks.CYAN_TERRACOTTA);
            if(a==8&&b==8)for(int k=1;k<=5;k++)c.put(y+k,k==5?light:frame);
        }
        if(mine){
            // Loading bay with a gantry and two suspended ore samples.
            if(z==-7&&a<=8){
                if(a==8)for(int k=1;k<=10;k++)c.put(bottom+k,frame);
                c.put(bottom+10,a%4==0?light:Blocks.POLISHED_BASALT);
                if(a==3){
                    for(int k=5;k<10;k++)c.put(bottom+k,Blocks.IRON_BARS);
                    c.put(bottom+4,Block.byItem(dev.voidaperture.R2.item("refraction_ore")));
                }
            }
            if(x==0&&z==-3)c.put(bottom+1,Block.byItem(dev.voidaperture.R2.item("rift_iron_ore")));
            if(a==8&&b<=7)c.put(bottom+1,z%4==0?light:Blocks.POLISHED_BASALT);
        }
        if(sky){
            // Ribbed open observatory dome, with a clear oculus above the lens.
            double d=Math.hypot(x,z);
            if(d>=2&&d<=9){
                int h=5+(int)Math.round(Math.sqrt(81-d*d));
                boolean rib=a==b||a==0||b==0;
                c.put(top+h,rib?Blocks.SMOOTH_QUARTZ:Blocks.TINTED_GLASS);
                if(d<3)c.put(top+h-1,light);
                if(d>=8&&rib)for(int k=1;k<h;k++)c.put(top+k,Blocks.SMOOTH_QUARTZ);
            }
            if(d<=2)c.put(top+8-(int)d,d<1?light:Blocks.AMETHYST_BLOCK);
            if(x==2&&z==-3)c.put(top+1,dev.voidaperture.ArchiveTerminal.ring());
            if(x==0&&z==-3)c.put(top+1,dev.voidaperture.R2.CACHE.get());
            if(mine&&a==8&&b==8)
                for(int k=6;k<=22;k++)c.put(top+k,k%7==0?light:Blocks.PURPUR_PILLAR);
        }else{
            // Heavy asymmetric headframe at the mine mouth.
            if(a==7&&b==3)for(int k=1;k<=18;k++)c.put(mid+k,k==16?light:frame);
            if(a<=7&&b==3)c.put(mid+18,a%4==0?light:Blocks.POLISHED_BASALT);
            if(a==7&&b<=3)c.put(mid+19,Blocks.YELLOW_TERRACOTTA);
        }
    }

    // R7.1–7.3 caches may already have been harvested. Read surviving deck markers
    // at the three starter landmarks without generating chunks or replacing blocks.
    public static BlockPos[] firstArchives(net.minecraft.server.level.ServerLevel w){
        BlockPos ship=siteAt(104,8,w.getChunkSource().randomState()).offset(0,5,-20);
        return new BlockPos[]{ship,new BlockPos(8,149,-211),new BlockPos(114,160,-159)};
    }
    public static void recoverArchive(net.minecraft.server.level.ServerPlayer p){
        var w=p.serverLevel();
        if(w.dimension()!=HollowGate.KEY||p.isSpectator()||!p.isAlive()||p instanceof net.minecraftforge.common.util.FakePlayer
                ||!(w.getChunkSource().getGenerator() instanceof ShardGenerator))return;
        BlockPos[] targets=firstArchives(w);
        Block[] floor={Blocks.POLISHED_DEEPSLATE,Blocks.DEEPSLATE_TILES,Blocks.POLISHED_DEEPSLATE};
        for(int i=0;i<targets.length;i++){
            var at=targets[i];
            if(at.closerToCenterThan(p.position(),5)&&w.isLoaded(at)&&w.getBlockState(at.below()).is(floor[i])
                    &&!dev.voidaperture.Archive74.knows(p,i))dev.voidaperture.Archive74.learn(p,i);
        }
    }
    public static String region(net.minecraft.server.level.ServerLevel level,BlockPos p){
        int x=p.getX(),z=p.getZ();
        if(Expedition.inside(x,p.getY(),z))return "天衡遗城";
        if(p.getY()>=154&&x>=109&&x<=139&&Math.abs(z+158)<=8)return "天环东接驳站";
        var random=level.getChunkSource().randomState();
        var site=siteAt(x,z,random);
        if(!site.equals(FIRST)&&!site.equals(WEST)&&Math.abs(x-site.getX())<=18&&
           Math.abs(z-site.getZ())<=26&&Math.abs(p.getY()-site.getY())<=18&&vessel(site,random))return "漂浮研究船";
        if(Math.hypot(x-8,z+16)<45&&p.getY()>40&&p.getY()<110)return "初始折光区";
        long seed=level.getChunkSource().randomState().getOrCreateRandomFactory(HollowGate.KEY.location()).at(0,19,0).nextLong();
        double zone=field(seed+513,x,z,176);
        if(p.getY()<39||zone<-.33&&p.getY()<92)return "空腔深层";
        if(zone>.28)return "光谱结晶区";
        if(p.getY()>112)return "失落轨道区";
        return "碎片漂流带";
    }

    // Each seed point is evaluated from both sides of any chunk boundary.
    // The most distant omitted centre is at least 3*56-20=148 blocks away.
    private static void continents(Strata c,long seed,int x,int z,double range,double grit,double zone){
        if(range<48)return;
        int gx=Math.floorDiv(x+56,112), gz=Math.floorDiv(z+56,112);
        for(int i=gx-1;i<=gx+1;i++)for(int j=gz-1;j<=gz+1;j++){
            int dx=x-112*i-(int)(20*sample(seed+74,i,j));
            int dz=z-112*j-(int)(20*sample(seed+75,i,j));
            double roll=.5+.5*sample(seed+76,i,j),t=.5+.5*sample(seed+77,i,j);
            double size=roll<.30?1+3*t:roll<.65?6+6*t:roll<.87?16+16*t:roll<.97?40+40*t:102+23*t;
            if(Math.abs(dx)>size*1.15||Math.abs(dz)>size*1.15)continue;
            double d=Math.hypot(dx,dz)/size;
            double margin=1-d+grit*.12-Math.max(0,(76-range)/27);
            if(margin<=0)continue;
            double ridge=field(seed+89,x,z,24);
            int surface=(int)Math.round(101+sample(seed+79,i,j)*10+ridge*4+grit*2);
            int depth=Math.max(1,(int)(Math.min(35,size*.45)*Math.sqrt(margin)));
            boolean inverted=zone<-.33;
            for(int k=0;k<depth;k++){
                int y=surface-k;
                if(c.cells[y]!=null)continue;
                if(size>=40&&k>=6&&k<depth-3&&Math.abs(y-89-4*ridge)<4&&grit+.55*ridge>.16)continue;
                Block rock=k==0?zone>.28?Blocks.CALCITE:Blocks.TUFF:
                    k==depth-1?Blocks.BLACKSTONE:k%9==2?Blocks.SMOOTH_BASALT:Blocks.DEEPSLATE;
                if(k>3&&ridge>.4&&grit>.13&&k%9==3)
                    rock=Block.byItem(dev.voidaperture.R2.item(zone>.28?"refraction_ore":"rift_iron_ore"));
                c.put(y,rock);
            }
            if(inverted&&size>=16&&margin>.18){
                int a=Math.abs(dx%18),b=Math.abs(dz%18);
                if(a==4&&b==4||a<=4&&b<=4&&(a==4||b==4)){
                    int height=a==4&&b==4?16:5;
                    for(int k=0;k<height;k++){
                        int y=surface-depth-k;
                        if(c.cells[y]==null)c.put(y,k==height-1?Blocks.SEA_LANTERN:Blocks.POLISHED_BLACKSTONE_BRICKS);
                    }
                }
            }
        }
    }

    private static void optics(Strata c,long seed,int x,int z,double zone){
        if(zone<.28)return;
        int i=Math.floorDiv(x+16,32),j=Math.floorDiv(z+16,32);
        int u=x-i*32-(int)(sample(seed+202,i,j)*6),v=z-j*32-(int)(sample(seed+203,i,j)*6);
        if(Math.abs(u)>10||Math.abs(v)>8)return;
        boolean beam=sample(seed+204,i,j)>.67;
        int root=20+(int)(5*sample(seed+205,i,j));
        int length=beam?148:35+(int)(16*sample(seed+206,i,j));
        for(int k=0;k<=length;k++){
            int d=Math.abs(u-(beam?0:k/8))+Math.abs(v);
            if(d>(beam?2:6*(length-k)/length))continue;
            int y=root+k;
            if(c.cells[y]!=null)continue;
            c.put(y,d==0&&k%7==0?Blocks.SEA_LANTERN:beam?Blocks.CYAN_STAINED_GLASS:
                    d<=1?Blocks.AMETHYST_BLOCK:Blocks.PURPLE_STAINED_GLASS);
        }
    }

    private static void landmark(Strata c,int dx,int dz,int y,boolean wreck,boolean gold){
        int a=Math.abs(dx);
        if(wreck){
            // Open bow faces the approach. A split keel and swept fins frame the cache.
            if(a==5&&dz<=3||dz==-5&&a>=2){
                int h=dz==-5?6:Math.max(1,4-dz);
                for(int i=1;i<=h;i++)c.put(y+i,i==h?Blocks.AMETHYST_BLOCK:i==2?Blocks.SEA_LANTERN:Blocks.DEEPSLATE_TILES);
            }
            if(a<=4&&dz<=-2)c.put(y+6,a==3?Blocks.SEA_LANTERN:Blocks.SMOOTH_QUARTZ);

        }else if(dz==-4&&a>=2&&a<=4){
            int height=(gold?14:7)+(dx<0?3:0)-3*(a-2);
            for(int k=1;k<=height;k++)c.put(y+k,k==height-1?Blocks.SEA_LANTERN:
                k==height&&gold?Blocks.YELLOW_TERRACOTTA:Blocks.POLISHED_BLACKSTONE_BRICKS);
        }
    }

    private static void crown(Strata c,int u,int z){
        for(int y=50;y<=108;y++){
            int t=y-79;
            double plane=z+39-.18*u+.12*t;
            double radial=Math.hypot(u,t);
            if(Math.abs(plane)<=2.2&&radial>=21&&radial<=26){
                if(u>8&&t>=12&&t<=18||u<-15&&t>=-4&&t<=1)continue;
                boolean seam=Math.floorMod((int)Math.floor(Math.atan2(t,u)*16/Math.PI),4)==0;
                c.put(y,radial<22?seam?Blocks.SEA_LANTERN:Blocks.AMETHYST_BLOCK:
                    radial>25?Blocks.SMOOTH_BASALT:seam?Blocks.POLISHED_DEEPSLATE:Blocks.DEEPSLATE_TILES);
            }
            int facet=Math.abs(u)+Math.abs(z+36);
            if(facet*2+Math.abs(t)<=12)
                c.put(y,facet*2+Math.abs(t)>=11&&u>=0?Blocks.PURPUR_BLOCK:
                    u==0||z==-36?Blocks.SEA_LANTERN:Blocks.AMETHYST_BLOCK);
        }
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Executor ex, Blender b, RandomState r,
            StructureManager sm,ChunkAccess c) {
        var ocean=c.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        var world=c.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var p = new BlockPos.MutableBlockPos();
        for(int i=0;i<16;i++)for(int j=0;j<16;j++){
            int x=c.getPos().getBlockX(i),z=c.getPos().getBlockZ(j);
            var col=column(x,z,r);
            for(int y=col.low;y<=col.high;y++) {
                var block=col.at(y);
                if(block.isAir())continue;
                c.setBlockState(p.set(x,y,z),block,false);
                ocean.update(i,y,j,block);
                world.update(i,y,j,block);
            }
        }
        return CompletableFuture.completedFuture(c);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types h,LevelHeightAccessor a,RandomState r){
        var col=column(x,z,r);
        for(int y=Math.min(col.high,a.getMaxBuildHeight()-1);y>=Math.max(a.getMinBuildHeight(),col.low);y--)
            if(h.isOpaque().test(col.at(y)))return y+1;
        return a.getMinBuildHeight();
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor a,RandomState r){
        BlockState[] rows=new BlockState[a.getHeight()];
        Arrays.fill(rows,Blocks.AIR.defaultBlockState());
        var col=column(x,z,r);
        for(int y=Math.max(a.getMinBuildHeight(),col.low);y<=Math.min(a.getMaxBuildHeight()-1,col.high);y++)
            rows[y-a.getMinBuildHeight()]=col.at(y);
        return new NoiseColumn(a.getMinBuildHeight(),rows);
    }
}

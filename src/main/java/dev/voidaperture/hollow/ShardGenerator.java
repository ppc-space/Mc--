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

/**
 * Split causeways fan from a white landing disc toward two broken arches.
 * Farther out, seeded, staggered islands offer new ruins after a loss.
 * A column is a pure function of world RNG and absolute position. Never reads,
 * rewrites or tickets adjacent chunks; editing an existing island is permanent.
 */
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

    /** Compact vertical interval; null marks a gap all the way down. */
    private record Column(int base, Block top, int floor, int post, Block cap, boolean archGap) {
        Column(int base, Block top, int floor, int post, Block cap){this(base,top,floor,post,cap,false);}
        int end() { return floor + post; }
        BlockState at(int y) {
            if(archGap && y>floor && y<end()-1)return Blocks.AIR.defaultBlockState();
            Block b = y < floor ? (y == base ? Blocks.BASALT : Blocks.BLACKSTONE)
                    : y == floor ? top : y == end() ? cap : Blocks.POLISHED_BLACKSTONE_BRICKS;
            return b.defaultBlockState();
        }
    }
    private static boolean present(BlockPos p,RandomState r){
        return r.getOrCreateRandomFactory(HollowGate.KEY.location()).at(p.getX(),-4,p.getZ()).nextInt(10)<3;
    }
    static final BlockPos FIRST=new BlockPos(32,65,-24);
    static final BlockPos WEST=new BlockPos(-16,65,-24);
    private static boolean relic(BlockPos p,RandomState r){
        if(p.equals(FIRST))return true;
        return r.getOrCreateRandomFactory(HollowGate.KEY.location()).at(p.getX(),-5,p.getZ()).nextInt(1000)==0;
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
    private static Column column(int x, int z, RandomState r) {
        int u = x-8, v = z-8, a = Math.abs(u), b = Math.abs(v);
        if (a <= 10 && b <= 10 && a+b <= 15) {
            boolean exit = x==EXIT.getX() && z==EXIT.getZ();
            boolean rim = a==10 || b==10 || a+b==15;
            boolean inlay = Math.max(a,b)==5 && a+b<=8;
            boolean beacon = v==5 && a==3 || v==7 && a==0;
            Block top = rim ? Blocks.SMOOTH_BASALT : inlay ? Blocks.SEA_LANTERN : Blocks.CALCITE;
            int root = ((u*19+v*11) ^ (u*v)) & 3;
            return new Column(45+Math.max(a,b)+root,top,FLOOR,exit?1:beacon?5:0,
                    exit?HollowContent.EXIT.get():Blocks.SEA_LANTERN);
        }
        int d = Math.abs(4*a + 3*v);
        if(v < -8 && v > -29 && d <= 9) {
            boolean left = u<0;
            // Two continuous ramps. Each row moves at most one block vertically.
            // Level at both joins so the public entry and relic coordinates stay stable.
            int row = -v;
            int step = Math.max(0,Math.min(left?3:4,Math.min(row-12,24-row)));
            int height=FLOOR+(left?-step:step);
            boolean edge=d>=7, lamp=row%5==0 && (left?d<=2:edge);
            Block facing=lamp ? Blocks.SEA_LANTERN : edge ? Blocks.POLISHED_BLACKSTONE :
                         left ? Blocks.TUFF : Blocks.POLISHED_DEEPSLATE;
            int depth=edge ? 2 : left ? 3+(row%3) : 2+(row%3==0?4:0);
            // Side knees below the bridge silhouette; never occupy travel headroom.
            return new Column(height-depth,facing,height,0,null);
        }
        BlockPos site = siteAt(x,z,r);
        int i = x-site.getX(), j = z-site.getZ();
        int dx = Math.abs(i), dz = Math.abs(j);
        boolean near = site.getY()==65 && site.getZ()==-24 &&
                       (site.getX()==-16||site.getX()==32);
        if(!near&&!present(site,r))return null;
        boolean twins=near ? site.getX()<8 : ((site.getX()*31+site.getZ())&1)==0;
        int roughness=((i*31+j*17) ^ (i*j*7+site.getX()*11+site.getZ()*23))&3;
        int radius = near? 14 : 14-(roughness==0?2:0);
        if (dx > 9 || dz > 9 || dx+dz>radius) return null;
        boolean signal = dx==0 && dz==0 && relic(site,r);
        // West has two isolated vertical prongs. East has a single transverse arch.
        // Put both behind their relics to leave the approach and interaction LOS empty.
        boolean pillar=twins ? dx==4 && j==-3 : dx==5 && j==-4;
        boolean crown=twins ? (dx==3||dx==5) && j==-3 : dx==4 && j==-4;
        boolean span=!twins && dx<4 && j==-4;
        int floor = site.getY()-1;
        int post=signal?1:pillar?(twins?11:8):crown?(twins?7:8):span?8:dx==7&&dz==2?3:0;
        Block cap=signal?HollowContent.RELIC.get():twins?Blocks.SEA_LANTERN:Blocks.AMETHYST_BLOCK;
        Block top=dx+dz==2?Blocks.AMETHYST_BLOCK:dx==0&&dz>=3&&dz%3==0?Blocks.SEA_LANTERN:
            dx+dz>=12?Blocks.SMOOTH_BASALT:twins?Blocks.DEEPSLATE_TILES:Blocks.POLISHED_BLACKSTONE_BRICKS;
        int base=floor-17+Math.max(dx,dz)+roughness;
        if(span)return new Column(base,top,floor,post,cap,true);
        return new Column(base,top,floor,post,cap);
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Executor ex, Blender b, RandomState r,
            StructureManager sm,ChunkAccess c) {
        var ocean=c.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        var world=c.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var p = new BlockPos.MutableBlockPos();
        for(int i=0;i<16;i++)for(int j=0;j<16;j++){
            int x=c.getPos().getBlockX(i),z=c.getPos().getBlockZ(j);
            var col=column(x,z,r);
            var site=siteAt(x,z,r);
            int dx=x-site.getX(),dz=z-site.getZ(),sq=dx*dx+dz*dz;
            boolean ship=site.getZ()!=-24&&sq<=100&&present(site,r)&&r.getOrCreateRandomFactory(HollowGate.KEY.location()).at(site.getX(),-6,site.getZ()).nextInt(25)==0;
            if(ship){
                for(int zoff=0;zoff<=5;zoff++){
                    if(zoff>0&&zoff<5&&sq<78&&!(sq==0&&zoff==1)||zoff==5&&sq>49||dz>7&&Math.abs(dx)<2&&zoff>0)continue;
                    var state=(sq==0&&zoff==1?dev.voidaperture.R2.CACHE.get():zoff==2?Blocks.SEA_LANTERN:Blocks.QUARTZ_BLOCK).defaultBlockState();
                    int y=site.getY()+14+zoff;c.setBlockState(p.set(x,y,z),state,false);ocean.update(i,y,j,state);world.update(i,y,j,state);
                }
            }
            if(col==null)continue;
            for(int y=col.base;y<=col.end();y++) {
                var block=col.at(y);
                if(block.isAir())continue;
                if(y>col.base&&y<col.floor-1){
                    int ore=r.getOrCreateRandomFactory(HollowGate.KEY.location()).at(x,y,z).nextInt(1000);
                    if(ore<34)block=(ore==0?Blocks.ANCIENT_DEBRIS:Block.byItem(dev.voidaperture.R2.item(ore<10?"refraction_ore":"rift_iron_ore"))).defaultBlockState();
                }
                c.setBlockState(p.set(x,y,z),block,false);
                ocean.update(i,y,j,block);
                world.update(i,y,j,block);
            }
        }
        return CompletableFuture.completedFuture(c);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types h,LevelHeightAccessor a,RandomState r){
        var col=column(x,z,r);
        if(col!=null)for(int y=Math.min(col.end(),a.getMaxBuildHeight()-1);y>=Math.max(a.getMinBuildHeight(),col.base);y--)
            if(h.isOpaque().test(col.at(y)))return y+1;
        return a.getMinBuildHeight();
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor a,RandomState r){
        BlockState[] rows=new BlockState[a.getHeight()];
        Arrays.fill(rows,Blocks.AIR.defaultBlockState());
        var col=column(x,z,r);
        if(col!=null)for(int y=Math.max(a.getMinBuildHeight(),col.base);y<=Math.min(a.getMaxBuildHeight()-1,col.end());y++)
            rows[y-a.getMinBuildHeight()]=col.at(y);
        return new NoiseColumn(a.getMinBuildHeight(),rows);
    }
}

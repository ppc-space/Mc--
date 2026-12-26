package dev.voidaperture;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Server thread only. ChunkEvent.Load can precede FULL: record facts there, never query terrain there.
 * A fixed window (not arrival order) determines which surfaces compete for this region's one pair.
 */
final class NaturalPairs {
    static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.IntValue ATTEMPT_PERCENT;
    static {
        var builder = new ForgeConfigSpec.Builder();
        ATTEMPT_PERCENT = builder.comment("Percent chance per newly generated overworld chunk.")
                .defineInRange("riftChunkPercent", 1, 0, 100);
        SPEC = builder.build();
    }
    RegionLedger ledger = new RegionLedger();
    private final Set<Long> pending=new LinkedHashSet<>();
    void chunk(ServerLevel level,ApertureManager data,long key,boolean load,boolean fresh){
        if(!load){pending.remove(key);return;}
        if(fresh&&!data.locked()&&new SplittableRandom(level.getSeed()^key).nextInt(100)<ATTEMPT_PERCENT.get())pending.add(key);
    }
    void tick(ServerLevel w,ApertureManager data){
        if(data.locked()||pending.isEmpty())return;
        var it=pending.iterator();long key=it.next();it.remove();
        var chunk=w.getChunkSource().getChunkNow(ChunkPos.getX(key),ChunkPos.getZ(key));
        if(chunk==null){pending.add(key);return;}
        var cp=chunk.getPos();
        var center=cp.getMiddleBlockPosition(0);
        boolean[] occupied={false};
        data.near(center,2,a->{if(a.natural())occupied[0]=true;});
        if(occupied[0])return;
        for(int i=0;i<16;i++){
            int x=cp.getBlockX(4+(i%4)*2),z=cp.getBlockZ(4+(i/4)*2);
            int y=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            var top=new BlockPos(x,y,z);
            if(!w.getBlockState(top.below()).isFaceSturdy(w,top.below(),Direction.UP)||!w.isEmptyBlock(top)||!w.isEmptyBlock(top.above()))continue;
            Surface surface=new Surface(top,Direction.SOUTH);
            if(!Gate.safe(w,surface)||!w.getWorldBorder().isWithinBounds(top))continue;
            for(int h=y-30;h>w.getMinBuildHeight();h--){
                var pos=new BlockPos(x,h,z);
                if(!chunk.getBlockState(pos).is(BlockTags.BASE_STONE_OVERWORLD)||!chunk.getBlockState(pos.above()).is(BlockTags.BASE_STONE_OVERWORLD))continue;
                Surface below=new Surface(pos,Direction.SOUTH);
                if(!Gate.usable(w,data,below))continue;
                boolean open=true;
                for(BlockPos p:BlockPos.betweenClosed(pos.offset(-1,0,1),pos.offset(1,2,3)))if(!w.isEmptyBlock(p)){open=false;break;}
                if(!open)continue;
                for(int k=-1;k<=1;k++)for(int dz=-1;dz<=0;dz++){
                    var rock=top.offset(k,0,dz);
                    if(w.isEmptyBlock(rock))w.setBlock(rock,Blocks.DIORITE.defaultBlockState(),2);
                }
                w.setBlock(top.above(),Blocks.DIORITE.defaultBlockState(),2);
                for(int k:new int[]{-1,1}){
                    var ore=pos.offset(k,0,0);
                    if(w.getBlockState(ore).is(BlockTags.BASE_STONE_OVERWORLD))
                        w.setBlock(ore,net.minecraft.world.level.block.Block.byItem(R2.item(h<0?"deepslate_rift_iron_ore":"rift_iron_ore")).defaultBlockState(),2);
                }
                var a=Anchor.create(w,surface,null,Rules.Roll.RANDOM);
                var b=Anchor.create(w,below,null,Rules.Roll.RANDOM);
                data.add(a);data.add(b);data.connect(a,b);data.setDirty();return;
            }
        }
    }
}

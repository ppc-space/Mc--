package dev.voidaperture.orbitprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.*;

/** Real vanilla block light. Only replace ordinary air and only remove our own lights. */
final class TripodLight extends Block {
    private static final int INTERVAL=5, EXPIRY=TripodLightPlan.EXPIRY;
    TripodLight(){
        super(Properties.of().noCollission().noOcclusion().noLootTable().replaceable()
            .pushReaction(PushReaction.DESTROY).lightLevel(s->s.getValue(BlockStateProperties.LEVEL)));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){
        b.add(BlockStateProperties.LEVEL);
    }
    @Override public RenderShape getRenderShape(BlockState s){return RenderShape.INVISIBLE;}
    @Override public VoxelShape getShape(BlockState s,BlockGetter w,BlockPos pos,CollisionContext c){
        return Shapes.empty();
    }
    @Override public float getShadeBrightness(BlockState s,BlockGetter w,BlockPos pos){return 1;}
    @Override public boolean propagatesSkylightDown(BlockState s,BlockGetter w,BlockPos pos){return true;}
    @Override public void onPlace(BlockState s,Level level,BlockPos at,BlockState old,boolean moving){
        if(level instanceof ServerLevel w)w.scheduleTick(at,this,EXPIRY);
    }
    // Scheduled ticks survive chunk saves. After a restart, a lost owner cannot leave a permanent light.
    @Override public void tick(BlockState s,ServerLevel w,BlockPos at,RandomSource random){
        int level=strongest(w,at);
        apply(w,at,level);
        if(level>0)w.scheduleTick(at,this,EXPIRY);
    }

    static final class Field {
        private final TripodLightPlan.Claims claims=new TripodLightPlan.Claims();
        private int mode;
        void update(ServerLevel w,Printer p){
            long now=w.getGameTime();
            if(p.visualMode==mode&&(mode==0||claims.age(now)<INTERVAL))return;
            if(p.visualMode==0||!RotorPhysics.active(p)){
                if(mode!=0)clear(w);
                return;
            }
            mode=p.visualMode;
            var next=TripodLightPlan.sample(p.center(),p.turns,mode,now/20.0,RotorPhysics.angle(p,0));
            claims.replace(next,now,(at,changed)->{
                if(changed||w.hasChunkAt(at)&&w.getBlockState(at).is(Blocks.AIR))
                    apply(w,at,strongest(w,at));
            });
        }
        void clear(ServerLevel w){
            mode=0;
            claims.replace(Map.of(),w.getGameTime(),(at,changed)->apply(w,at,strongest(w,at)));
        }
    }
    private static int strongest(ServerLevel w,BlockPos at){
        int result=0;
        for(var p:HandBuild.loaded){
            var field=p.lightField;
            if(field==null||p.getLevel()!=w||p.isRemoved())continue;
            result=Math.max(result,field.claims.at(at,w.getGameTime()));
        }
        return result;
    }
    private static void apply(ServerLevel w,BlockPos at,int brightness){
        if(w.isOutsideBuildHeight(at)||!w.hasChunkAt(at))return;
        var state=w.getBlockState(at);
        if(brightness==0){
            if(state.is(OrbitPrint.light))w.setBlock(at,Blocks.AIR.defaultBlockState(),UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE);
        }else if(state.is(OrbitPrint.light)||state.is(Blocks.AIR)&&w.isPositionEntityTicking(at)){
            var next=OrbitPrint.light.defaultBlockState().setValue(BlockStateProperties.LEVEL,brightness);
            if(state!=next)w.setBlock(at,next,UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE);
        }
    }
}

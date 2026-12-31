package dev.voidaperture;

import java.util.SplittableRandom;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Vector3f;

/** Camera-local weather. No world references, chunk requests or gameplay RNG. */
final class HollowMotes {
    private HollowMotes(){}
    private static final SplittableRandom RANDOM=new SplittableRandom(0x71A7C0DEL);
    private static final DustParticleOptions ICE=dust(.63f,.92f,1f,.53f),
            PURPLE=dust(.69f,.49f,1f,.61f), GOLD=dust(1f,.79f,.42f,.51f),
            WHITE=dust(.90f,.98f,1f,.41f), TEAL=dust(.23f,.91f,.90f,.48f);

    private static DustParticleOptions dust(float r,float g,float b,float size){
        return new DustParticleOptions(new Vector3f(r,g,b),size);
    }

    static void tick(Minecraft mc,Camera camera,boolean reduced){
        ClientLevel world=mc.level;
        if(world==null || !camera.isInitialized())return;
        long time=world.getGameTime();
        if(time%(reduced?12:4)!=0)return;
        var eye=camera.getPosition();
        double angle=RANDOM.nextDouble()*Math.PI*2;
        double range=2.5+RANDOM.nextDouble()*7.0;
        double x=eye.x+Math.cos(angle)*range,z=eye.z+Math.sin(angle)*range;
        double y=eye.y+RANDOM.nextDouble()*6-3;
        var air=BlockPos.containing(x,y,z);
        if(world.hasChunkAt(air)&&!world.isOutsideBuildHeight(air)&&world.isEmptyBlock(air)){
            double wind=Math.sin(time*.016+x*.05+z*.03);
            ParticleOptions mote=y<39?PURPLE:y>114?WHITE:wind>.32?TEAL:ICE;
            if(y<39&&RANDOM.nextInt(5)==0)mote=ParticleTypes.REVERSE_PORTAL;
            emit(mc,mote,x,y,z,.011*wind,y<39?.020:-.005,.009);
        }
        if(reduced||time%8!=0)return;
        // One short downward probe in a single loaded column, at most two accents.
        var probe=BlockPos.containing(x,eye.y+1,z);
        if(!world.hasChunkAt(probe))return;
        boolean free=false;
        for(int i=0;i<7;i++,probe=probe.below()){
            if(world.isOutsideBuildHeight(probe))continue;
            BlockState state=world.getBlockState(probe);
            if(state.isAir()){free=true;continue;}
            if(free)surface(mc,state,x,probe.getY()+1.08,z,time);
            break;
        }
    }

    private static void surface(Minecraft mc,BlockState s,double x,double y,double z,long time){
        double phase=time*.055+x*.25-z*.33;
        double dx=.016*Math.cos(phase), dz=.016*Math.sin(phase);
        if(s.is(RuinNodes.dormant())){
            emit(mc,s.getValue(BlockStateProperties.LIT)?ParticleTypes.END_ROD:PURPLE,
                    x,y,z,dx,.047,dz);
        }else if(s.is(Blocks.AMETHYST_BLOCK)||s.is(Blocks.PURPLE_STAINED_GLASS)){
            emit(mc,PURPLE,x,y,z,dx,.022,dz);
            emit(mc,ParticleTypes.END_ROD,x,y+.16,z,-dx,.031,-dz);
        }else if(s.is(Blocks.SEA_LANTERN)||s.is(Blocks.CYAN_STAINED_GLASS)){
            emit(mc,ParticleTypes.END_ROD,x,y,z,dx,.045,dz);
            emit(mc,ICE,x,y+.24,z,dx,.026,dz);
        }else if(s.is(Blocks.YELLOW_TERRACOTTA)||s.is(Blocks.CYAN_TERRACOTTA)){
            emit(mc,s.is(Blocks.YELLOW_TERRACOTTA)?GOLD:TEAL,x,y,z,dx,.013,dz);
        }else if(y>110&&(s.is(Blocks.POLISHED_BLACKSTONE)||s.is(Blocks.POLISHED_DEEPSLATE))
                &&RANDOM.nextInt(4)==0){
            emit(mc,ParticleTypes.ELECTRIC_SPARK,x,y,z,dx*4,.063,dz*4);
            emit(mc,GOLD,x,y+.09,z,-dx,.023,-dz);
        }
    }

    private static void emit(Minecraft mc,ParticleOptions kind,double x,double y,double z,
                             double dx,double dy,double dz){
        mc.particleEngine.createParticle(kind,x,y,z,dx,dy,dz);
    }
}

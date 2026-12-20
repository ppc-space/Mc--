package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

/** A single activation pulse, followed by sparse motes at the machine face. */
public final class FormationFx {
    private FormationFx(){}
    static DustParticleOptions dust(int rgb,float size){
        return new DustParticleOptions(new Vector3f(((rgb>>16)&255)/255f,((rgb>>8)&255)/255f,(rgb&255)/255f),size);
    }
    public static void flash(ServerLevel w,BlockPos pos,int rgb){
        w.sendParticles(dust(rgb,1.05f),pos.getX()+.5,pos.getY()+1.04,pos.getZ()+.5,16,.43,.16,.43,.02);
        w.sendParticles(ParticleTypes.END_ROD,pos.getX()+.5,pos.getY()+1.08,pos.getZ()+.5,5,.3,.08,.3,.032);
    }
    static void face(Level w,BlockPos pos,Direction face,int rgb){
        double t=w.getGameTime()*.09;
        var side=face.getClockWise();
        for(int i=0;i<2;i++){
            double a=t+i*Math.PI;
            w.addParticle(dust(rgb,.68f),pos.getX()+.5+face.getStepX()*.54+side.getStepX()*.46*Math.cos(a),
                pos.getY()+.55+.44*Math.sin(a),pos.getZ()+.5+face.getStepZ()*.54+side.getStepZ()*.46*Math.cos(a),0,.012,0);
        }
    }
}

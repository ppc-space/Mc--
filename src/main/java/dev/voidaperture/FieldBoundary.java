package dev.voidaperture;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A moving, local section of the spherical boundary. No world scans or chunk requests. */
final class FieldBoundary {
    private static final DustParticleOptions SAFE=new DustParticleOptions(new Vector3f(.30f,1f,.88f),.72f);
    private static final DustParticleOptions OUT=new DustParticleOptions(new Vector3f(1f,.66f,.27f),.75f);
    static void tick(Minecraft mc,boolean reduced){
        var state=ErosionSync.current();
        var level=mc.level;
        if(state==null||state.center()==null||state.radius()<=0||level.getGameTime()%(reduced?10:4)!=0)return;
        Vec3 center=Vec3.atCenterOf(state.center()),delta=mc.player.position().subtract(center);
        double r=state.radius(),dist=delta.length();
        if(Math.abs(dist-r)>5)return;
        Vec3 n=delta.normalize();
        Vec3 tangent=n.cross(Math.abs(n.y)>.93?new Vec3(1,0,0):new Vec3(0,1,0)).normalize();
        Vec3 up=tangent.cross(n);
        int count=reduced?1:3;
        for(int i=-count;i<=count;i++){
            double x=i*.83;
            double y=1.1+Math.sin(level.getGameTime()*.087+i*.42)*.52;
            Vec3 point=center.add(n.scale(Math.sqrt(r*r-x*x-y*y))).add(tangent.scale(x)).add(up.scale(y));
            BlockPos pos=BlockPos.containing(point);
            if(level.hasChunkAt(pos)&&!level.isOutsideBuildHeight(pos)&&level.isEmptyBlock(pos))
                mc.particleEngine.createParticle(dist<=r?SAFE:OUT,point.x,point.y,point.z,0,.008,0);
        }
    }
}

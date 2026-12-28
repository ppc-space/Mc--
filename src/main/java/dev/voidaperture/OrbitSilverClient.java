package dev.voidaperture;

import java.util.*;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Local styling only. The opaque cylinder is a genuine baked mesh, not a world block or a hitbox. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID,value=Dist.CLIENT)
public final class OrbitSilverClient {
    private static final MultiBufferSource.BufferSource BUFS=MultiBufferSource.immediate(new BufferBuilder(4096));
    private static final float[] PALE={.43f,.32f,.74f}, LIT={.13f,.83f,.94f};
    private static final DustParticleOptions WHITE=new DustParticleOptions(new Vector3f(1f,.84f,.48f),.74f),
            ICE=new DustParticleOptions(new Vector3f(.64f,.48f,1f),.66f);
    private static List<OrbitVisuals.Shape> live=List.of();
    private static volatile Set<Long> silver=Set.of();
    private static ClientLevel world;
    private static long updated;

    static boolean silver(long pos){return silver.contains(pos);}
    static void receive(OrbitVisuals.Snapshot packet){
        var mc=Minecraft.getInstance();
        if(mc.level==null||!mc.level.dimension().location().equals(packet.dimension()))return;
        if(world!=mc.level){reset();world=mc.level;}
        var supported=packet.shapes().stream().filter(x->OrbitVisualLayout.get(x.layout())!=null).toList();
        replace(mc,supported);updated=world.getGameTime();
    }
    private record SkinKey(BlockPos pos,int layout,int mask){}
    private static Set<SkinKey> keys(List<OrbitVisuals.Shape> shapes){
        var out=new HashSet<SkinKey>();
        for(var s:shapes)out.add(new SkinKey(s.pos(),s.layout(),s.skin()));
        return out;
    }
    private static void replace(Minecraft mc,List<OrbitVisuals.Shape> next){
        if(keys(live).equals(keys(next))){live=next;return;}
        var frames=new HashSet<Long>();
        for(var s:next){
            var geometry=OrbitVisualLayout.get(s.layout());
            for(var point:geometry.frames.get(s.skin()))frames.add(s.pos().offset(point.x(),point.y(),point.z()).asLong());
        }
        var changed=new HashSet<Long>();
        for(var pos:silver)if(!frames.contains(pos))changed.add(SectionPos.of(BlockPos.of(pos)).asLong());
        for(var pos:frames)if(!silver.contains(pos))changed.add(SectionPos.of(BlockPos.of(pos)).asLong());
        silver=Set.copyOf(frames);live=next;
        for(long section:changed)mc.levelRenderer.setSectionDirtyWithNeighbors(SectionPos.x(section),SectionPos.y(section),SectionPos.z(section));
    }
    private static void reset(){live=List.of();silver=Set.of();world=null;updated=0;}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){reset();}
    private static boolean present(OrbitVisuals.Shape s){
        return world.hasChunkAt(s.pos())&&world.getBlockState(s.pos()).is(OrbitMachine.CORE.get());
    }
    private static Vec3 center(OrbitVisuals.Shape shape,OrbitVisualLayout geom){
        return Vec3.atLowerCornerOf(shape.pos()).add(geom.cx,geom.cy,geom.cz);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event){
        var mc=Minecraft.getInstance();
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES||live.isEmpty()||world==null||mc.level!=world)return;
        var manager=mc.getModelManager();
        var cylinder=manager.getModel(OrbitSilverModels.CYLINDER);
        var camera=event.getCamera().getPosition();var ps=event.getPoseStack();var frustum=event.getFrustum();
        boolean submitted=false;
        for(var shape:live){
            if(shape.formed()==0||!present(shape))continue;
            var geom=OrbitVisualLayout.get(shape.layout());
            var center=center(shape,geom);
            if(center.distanceToSqr(camera)>OrbitVisuals.RANGE*OrbitVisuals.RANGE)continue;
            double half=geom.diameter/2,halfHeight=geom.height/2;
            var bounds=new AABB(center.x-half,center.y-halfHeight,center.z-half,center.x+half,center.y+halfHeight,center.z+half);
            if(shape.enabled()!=0&&mc.options.particles().get()!=ParticleStatus.MINIMAL){
                for(int i=0;i<geom.beacons.length;i++){
                    int bit=1<<i;if((shape.enabled()&bit)==0)continue;
                    var e=geom.beacons[i];var at=shape.pos().offset(e.x(),e.y(),e.z());
                    if(!world.hasChunkAt(at))continue;
                    var end=Vec3.atCenterOf(at);var delta=end.subtract(center);
                    if(!frustum.isVisible(new AABB(center,end).inflate(.18)))continue;
                    float length=(float)delta.length();if(length<.1f)continue;
                    boolean lit=(shape.working()&bit)!=0;
                    ps.pushPose();
                    try{
                        ps.translate(center.x-camera.x,center.y-camera.y,center.z-camera.z);
                        ps.mulPose(new Quaternionf().rotationTo(0,1,0,(float)delta.x/length,(float)delta.y/length,(float)delta.z/length));
                        ps.scale(1,length,1);ps.translate(-.5,0,-.5);
                        BeaconRenderer.renderBeaconBeam(ps,BUFS,BeaconRenderer.BEAM_LOCATION,event.getPartialTick(),1f,
                            world.getGameTime(),0,1,lit?LIT:PALE,lit?.048f:.022f,lit?.11f:.054f);
                        submitted=true;
                    }finally{ps.popPose();}
                }
            }
            if(cylinder!=manager.getMissingModel()&&frustum.isVisible(bounds)){
                var vertices=BUFS.getBuffer(Sheets.solidBlockSheet());
                ps.pushPose();
                try{
                    ps.translate(center.x-camera.x,center.y-camera.y,center.z-camera.z);
                    // Constant phase avoids jumps as an arm starts or finishes a batch.
                    if(shape.enabled()!=0){
                        float angle=(world.getGameTime()%640+event.getPartialTick())*(float)(Math.PI/320);
                        ps.mulPose(new Quaternionf().rotationY(angle));
                    }
                    ps.translate(-half,-halfHeight,-half);
                    ps.scale((float)geom.diameter,(float)geom.height,(float)geom.diameter);
                    mc.getBlockRenderer().getModelRenderer().renderModel(ps.last(),vertices,null,cylinder,1,1,1,
                            LevelRenderer.getLightColor(world,BlockPos.containing(center)),OverlayTexture.NO_OVERLAY,ModelData.EMPTY,null);
                    submitted=true;
                }finally{ps.popPose();}
            }
        }
        if(submitted)BUFS.endBatch();
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(mc.level!=world)reset();
        if(world==null||live.isEmpty()||mc.player==null||mc.isPaused())return;
        long now=world.getGameTime();
        if(now<updated||now-updated>80){replace(mc,List.of());return;}
        var setting=mc.options.particles().get();
        if(setting==ParticleStatus.MINIMAL)return;
        int frequency=setting==ParticleStatus.DECREASED?8:4,budget=setting==ParticleStatus.DECREASED?12:32;
        if(now%frequency!=0)return;
        for(var shape:live){
            if(budget<=0)break;
            if(shape.enabled()==0||!present(shape))continue;
            var geom=OrbitVisualLayout.get(shape.layout());var at=center(shape,geom);
            if(mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at)>48*48)continue;
            double phase=(now%160)*Math.PI/80;
            world.addParticle(ICE,at.x+Math.cos(phase)*geom.diameter*.55,at.y+Math.sin(phase*2)*geom.height*.27,
                    at.z+Math.sin(phase)*geom.diameter*.55,0,.012,0);
            budget--;
            for(int i=0;i<geom.beacons.length&&budget>0;i++){
                int bit=1<<i;
                if((shape.enabled()&bit)==0)continue;
                var p=geom.beacons[i];var end=shape.pos().offset(p.x(),p.y(),p.z());
                if(!world.hasChunkAt(end))continue;
                boolean working=(shape.working()&bit)!=0;
                int motes=working?3:1;
                for(int k=0;k<motes&&budget>0;k++,budget--){
                    double fraction=working?Math.floorMod(now+i*8-k*4,48)/48.0:.4+.13*Math.sin(phase+i);
                    Vec3 xyz=at.lerp(Vec3.atCenterOf(end),fraction);
                    if(working){
                        double theta=fraction*4*Math.PI+i*Math.PI/2;
                        double radius=.24*Math.sin(fraction*Math.PI);
                        xyz=xyz.add(radius*Math.cos(theta),0,radius*Math.sin(theta));
                    }
                    world.addParticle(working&&k==0?WHITE:ICE,xyz.x,xyz.y,xyz.z,0,0,0);
                }
            }
        }
    }
}

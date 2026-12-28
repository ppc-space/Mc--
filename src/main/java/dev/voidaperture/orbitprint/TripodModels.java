package dev.voidaperture.orbitprint;

import java.util.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.*;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Separate fixed and rotating position/color buffers per section. Each face belongs to a loaded block. */
@Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT)
public final class TripodModels {
    private record Batch(SectionPos section, BlockPos pivot){}
    private static final Map<Batch,VertexBuffer> meshes=new HashMap<>();
    private static final Map<BlockPos,Float> spins=new HashMap<>();
    private static final BufferBuilder builder=new BufferBuilder(1<<20);
    private static void clear(){
        meshes.values().forEach(VertexBuffer::close);
        meshes.clear();
        spins.clear();
    }
    @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event){
        clear();
        Member.dirty.clear();
        Member.visible.clear();Member.pending.clear();
    }
    // Split at the open air gap even when the base and pendants share a chunk section.
    private static BlockPos pivot(Member m){
        var v=PrismPlan.TRIO.get(m.tile()>>2);
        return v.y()<10?null:Printer.offset(m.getBlockPos(),m.tile()&3,-v.x(),-v.y(),-v.z());
    }
    private static void rebuild(Minecraft mc){
        meshes.entrySet().removeIf(e->{
            if(!Member.dirty.contains(e.getKey().section()))return false;
            e.getValue().close();
            return true;
        });
        Map<Batch,List<BlockPos>> cores=new HashMap<>();
        Map<Batch,List<Member>> groups=new HashMap<>();
        for(var m:Member.visible){
            if(m.isRemoved()||m.getLevel()!=mc.level||m.tile()<0)continue;
            var section=SectionPos.of(m.getBlockPos());
            if(Member.dirty.contains(section))
                groups.computeIfAbsent(new Batch(section,pivot(m)),k->new ArrayList<>()).add(m);
        }
        for(var p:Printer.CLIENT_PRINTERS){
            if(p.getLevel()!=mc.level||p.isRemoved())continue;
            var key=new Batch(SectionPos.of(p.getBlockPos()),null);
            if(!Member.dirty.contains(key.section()))continue;
            groups.computeIfAbsent(key,k->new ArrayList<>());
            cores.computeIfAbsent(key,k->new ArrayList<>()).add(p.getBlockPos());
        }
        groups.forEach((key,parts)->{
            var origin=key.section().origin();
            builder.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            for(var m:parts)build(TripodCells.at(m.tile()>>2),m.tile()&3,m.getBlockPos().subtract(origin));
            for(var at:cores.getOrDefault(key,List.of()))core(at.subtract(origin));
            var mesh=new VertexBuffer(VertexBuffer.Usage.STATIC);
            mesh.bind();
            mesh.upload(builder.end());
            meshes.put(key,mesh);
        });
        Member.dirty.clear();
        VertexBuffer.unbind();
    }
    static float spin(BlockPos center){return spins.getOrDefault(center,0f);}
    private static void animate(Minecraft mc,float partial){
        spins.clear();
        for(var p:Printer.CLIENT_PRINTERS){
            if(p.getLevel()==mc.level&&RotorPhysics.active(p))spins.put(p.center(),RotorPhysics.angle(p,partial));
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS)return;
        var mc=Minecraft.getInstance();
        if(mc.level==null)return;
        if(!Member.dirty.isEmpty())rebuild(mc);
        animate(mc,e.getPartialTick());
        if(meshes.isEmpty())return;
        var cam=e.getCamera().getPosition();
        double range=mc.options.getEffectiveRenderDistance()*16;
        var view=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(e.getPoseStack().last().pose());
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        try{
            for(var entry:meshes.entrySet()){
                var p=entry.getKey().section().origin();
                var c=entry.getKey().pivot();
                var bounds=c==null?new AABB(p,p.offset(16,16,16)):new AABB(c.offset(-14,9,-14),c.offset(15,19,15));
                if(bounds.distanceToSqr(cam)>range*range||!e.getFrustum().isVisible(bounds))continue;
                var model=new Matrix4f(view).translate((float)(p.getX()-cam.x),(float)(p.getY()-cam.y),(float)(p.getZ()-cam.z));
                if(c!=null){
                    float x=c.getX()-p.getX()+.5f,z=c.getZ()-p.getZ()+.5f;
                    model.translate(x,0,z).rotateY(spin(c)).translate(-x,0,-z);
                }
                var vbo=entry.getValue();
                vbo.bind();
                vbo.drawWithShader(model,e.getProjectionMatrix(),GameRenderer.getPositionColorShader());
            }
        }finally{VertexBuffer.unbind();RenderSystem.enableCull();}
    }
    private static void core(BlockPos pos){
        box(pos,0,0,0,1,1,1,0x19162a);
        for(int i=0;i<4;i++){
            float x=(i&1)*.86f,z=(i>>1)*.86f;
            box(pos,x-.002f,0,z-.002f,x+.142f,1,z+.142f,0x42465b);
        }
        for(int i=0;i<2;i++){
            float d=i*1.002f-.002f;
            box(pos,d,.43f,.22f,d+.002f,.52f,.78f,0x27d3ed);
            box(pos,.22f,.43f,d,.78f,.52f,d+.002f,0x27d3ed);
        }
        box(pos,.14f,1,.14f,.86f,1.003f,.86f,0xc08a3b);
        box(pos,.2f,1.003f,.2f,.8f,1.005f,.8f,0x272437);
    }
    private static void box(BlockPos pos,float x,float y,float z,float X,float Y,float Z,int c){
        for(int i:new int[]{0,1,3,2,4,5,7,6,0,1,5,4,2,3,7,6,0,2,6,4,1,3,7,5})
            builder.vertex(pos.getX()+((i&1)==0?x:X),pos.getY()+((i&2)==0?y:Y),pos.getZ()+((i&4)==0?z:Z))
                .color(c>>16&255,c>>8&255,c&255,255).endVertex();
    }
    private static void build(TripodCells.Cell cell,int turns,BlockPos pos){
        var buf=java.nio.ByteBuffer.wrap(cell.faces());

        var p=new Vector3f[]{new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
        while(buf.hasRemaining()){
            int r=buf.get()&255,g=buf.get()&255,b=buf.get()&255;
            for(var pt:p){
                float x=buf.getShort()/16384f,y=buf.getShort()/16384f,z=buf.getShort()/16384f;
                for(int i=0;i<turns;i++){float tmp=x;x=1-z;z=tmp;}
                pt.set(x,y,z);
            }
            var n=new Vector3f(p[1]).sub(p[0]).cross(new Vector3f(p[2]).sub(p[0]));
            if(n.lengthSquared()<1e-12f)continue;
            n.normalize();
            float lit=(g>=190&&b>=175||r>=246&&g>145)?1f:.82f+.17f*n.y-.11f*n.x+.06f*n.z;
            for(var pt:p)builder.vertex(pos.getX()+pt.x,pos.getY()+pt.y,pos.getZ()+pt.z)
                .color(Math.min(255,(int)(r*lit)),Math.min(255,(int)(g*lit)),Math.min(255,(int)(b*lit)),255).endVertex();
        }
    }
}

package dev.voidaperture.orbitprint;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.*;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Separate fixed and rotating textured buffers per section. Each face belongs to a loaded block. */
@Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT)
public final class TripodModels {
    private static final net.minecraft.resources.ResourceLocation ATLAS=OrbitPrint.id("textures/models/tripod_panels.png");
    private static ShaderInstance shader;
    @Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Shaders {
        @SubscribeEvent public static void register(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),OrbitPrint.id("tripod"),
                    DefaultVertexFormat.BLOCK),s->shader=s);
        }
    }

    private static final class Geometry {
        static final Map<Integer,byte[]> faces=read();
        static Map<Integer,byte[]> read(){
            var data=new HashMap<Integer,byte[]>();
            var source=Objects.requireNonNull(TripodModels.class.getResourceAsStream("/orbit-tripod.cells.gz"));
            try(var in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(source)))){
                for(var c:TripodCells.ALL){
                    if(c.x()!=in.readByte()||c.y()!=in.readByte()||c.z()!=in.readByte()||c.skin()!=in.readByte())
                        throw new IOException("Tripod mesh does not match layout at "+c);
                    // RGB, four signed XYZ triplets, four ambient occlusion samples.
                    var bytes=new byte[31*in.readUnsignedShort()];
                    in.readFully(bytes);
                    data.put(TripodCells.key(c.x(),c.y(),c.z()),bytes);
                }
                if(in.read()!=-1)throw new IOException("Extra tripod cells");
            }catch(IOException e){throw new UncheckedIOException(e);}
            return data;
        }
    }

    // A tiny lookup texture keeps the vertex buffer static, even when the ring moves
    // through a shadow or a temporary light changes. UV2 addresses its source block.
    private static final class Mesh implements AutoCloseable {
        final VertexBuffer buffer=new VertexBuffer(VertexBuffer.Usage.STATIC);
        final DynamicTexture lights=new DynamicTexture(256,16,true);
        final List<BlockPos> positions=new ArrayList<>();
        long lastSample=Long.MIN_VALUE;

        void relight(Minecraft mc,BlockPos center,float cos,float sin){
            var level=mc.level;
            long tick=level.getGameTime();
            if(lastSample!=Long.MIN_VALUE&&tick>=lastSample&&tick-lastSample<5)return;
            lastSample=tick;
            var pixels=lights.getPixels();
            boolean changed=false;
            var at=new BlockPos.MutableBlockPos();
            for(var src:positions){
                at.set(src);
                if(center!=null){
                    int x=src.getX()-center.getX(),z=src.getZ()-center.getZ();
                    at.set(center.getX()+Math.round(x*cos+z*sin),src.getY(),center.getZ()+Math.round(z*cos-x*sin));
                }
                int b=level.getBrightness(LightLayer.BLOCK,at);
                int sky=level.getBrightness(LightLayer.SKY,at.move(Direction.UP));
                b=Math.max(b,level.getBrightness(LightLayer.BLOCK,at));
                int u=(src.getX()&15)+16*(src.getZ()&15),v=src.getY()&15;
                int light=0xff000000|(sky<<8)|b;
                if(pixels.getPixelRGBA(u,v)!=light){
                    pixels.setPixelRGBA(u,v,light);
                    changed=true;
                }
            }
            if(changed)lights.upload();
        }
        @Override public void close(){
            buffer.close();
            lights.close();
        }
    }

    private record Batch(SectionPos section, BlockPos pivot){}
    private static final Map<Batch,Mesh> meshes=new HashMap<>();
    private static final Map<BlockPos,Float> spins=new HashMap<>();
    private static final BufferBuilder builder=new BufferBuilder(1<<20);
    private static ClientLevel meshLevel;
    private static void clear(){
        meshes.values().forEach(Mesh::close);
        meshes.clear();
        spins.clear();
    }
    private static void useLevel(ClientLevel level){
        if(meshLevel==level)return;
        // Section coordinates repeat across dimensions, and pending block
        // entity updates for the new level may arrive before its first frame.
        clear();
        meshLevel=level;
        Member.dirty.clear();
        Member.visible.removeIf(m->m.getLevel()!=level||m.isRemoved());
        Member.pending.removeIf(m->m.getLevel()!=level||m.isRemoved());
        Printer.CLIENT_PRINTERS.removeIf(p->p.getLevel()!=level||p.isRemoved());
        for(var m:Member.visible)Member.dirty.add(SectionPos.of(m.getBlockPos()));
        for(var p:Printer.CLIENT_PRINTERS)Member.dirty.add(SectionPos.of(p.getBlockPos()));
    }
    @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event){
        clear();
        meshLevel=null;
        Member.dirty.clear();
        Member.visible.clear();Member.pending.clear();
        Printer.CLIENT_PRINTERS.clear();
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
            var mesh=new Mesh();
            builder.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.BLOCK);
            for(var m:parts){
                mesh.positions.add(m.getBlockPos());
                build(TripodCells.at(m.tile()>>2),m.tile()&3,m.getBlockPos().subtract(origin));
            }
            for(var at:cores.getOrDefault(key,List.of())){
                mesh.positions.add(at);
                core(at.subtract(origin));
            }
            mesh.buffer.bind();
            mesh.buffer.upload(builder.end());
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
        useLevel(mc.level);
        if(mc.level==null)return;
        if(!Member.dirty.isEmpty())rebuild(mc);
        animate(mc,e.getPartialTick());
        if(meshes.isEmpty()||shader==null)return;
        var cam=e.getCamera().getPosition();
        double range=mc.options.getEffectiveRenderDistance()*16;
        var view=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(e.getPoseStack().last().pose());
        RenderSystem.enableDepthTest();
        int previous=RenderSystem.getShaderTexture(0),light=RenderSystem.getShaderTexture(2);
        int samples=RenderSystem.getShaderTexture(1);
        RenderSystem.disableCull();
        try{
            mc.gameRenderer.lightTexture().turnOnLightLayer();
            RenderSystem.setShaderTexture(0,ATLAS);
            for(var entry:meshes.entrySet()){
                var p=entry.getKey().section().origin();
                var c=entry.getKey().pivot();
                var bounds=c==null?new AABB(p,p.offset(16,16,16)).inflate(.5):new AABB(c.offset(-14,9,-14),c.offset(15,19,15));
                if(bounds.distanceToSqr(cam)>range*range||!e.getFrustum().isVisible(bounds))continue;
                var model=new Matrix4f(view).translate((float)(p.getX()-cam.x),(float)(p.getY()-cam.y),(float)(p.getZ()-cam.z));
                float angle=c==null?0:spin(c);
                if(c!=null){
                    float x=c.getX()-p.getX()+.5f,z=c.getZ()-p.getZ()+.5f;
                    model.translate(x,0,z).rotateY(angle).translate(-x,0,-z);
                }
                float cos=(float)Math.cos(angle),sin=(float)Math.sin(angle);
                var mesh=entry.getValue();
                mesh.relight(mc,c,cos,sin);
                RenderSystem.setShaderTexture(1,mesh.lights.getId());
                shader.safeGetUniform("Rotor").set(cos,sin);
                mesh.buffer.bind();
                mesh.buffer.drawWithShader(model,e.getProjectionMatrix(),shader);
            }
        }finally{
            VertexBuffer.unbind();
            RenderSystem.setShaderTexture(0,previous);
            RenderSystem.setShaderTexture(1,samples);
            RenderSystem.setShaderTexture(2,light);
            RenderSystem.enableCull();
        }
    }
    private static void core(BlockPos pos){
        box(pos,0,0,0,1,1,1,0x19162a);
        for(int i=0;i<4;i++){
            float x=(i&1)*.86f,z=(i>>1)*.86f;
            box(pos,x-.021f,.003f,z-.021f,x+.161f,.997f,z+.161f,0x42465b);
        }
        for(int i=0;i<2;i++){
            float d=i*1.026f-.026f;
            box(pos,d,.43f,.22f,d+.026f,.52f,.78f,0x27d3ed);
            box(pos,.22f,.43f,d,.78f,.52f,d+.026f,0x27d3ed);
        }
        box(pos,.14f,1,.14f,.86f,1.003f,.86f,0xc08a3b);
        box(pos,.2f,1.003f,.2f,.8f,1.005f,.8f,0x272437);
    }
    private static void box(BlockPos pos,float x,float y,float z,float X,float Y,float Z,int c){
        int tile=c==0x19162a?11:c==0x27d3ed?13:c==0xc08a3b?12:14;
        int index=0;
        var normal=new Vector3f();
        for(int i:new int[]{0,1,3,2,4,5,7,6,0,1,5,4,2,3,7,6,0,2,6,4,1,3,7,5}){
            float px=(i&1)==0?x:X,py=(i&2)==0?y:Y,pz=(i&4)==0?z:Z;
            int axis=index/8;
            float sign=(index++&4)==0?-1:1;
            normal.set(axis==2?sign:0,axis==1?sign:0,axis==0?sign:0);
            vertex(pos,px,py,pz,c>>16&255,c>>8&255,c&255,normal,255,tile,axis==2?pz:px,axis==1?pz:1-py);
        }
    }

    // Select by material before component: gold, signal glass and trim cross many cell types.
    private static int panel(TripodCells.Cell cell,int r,int g,int b,boolean top){
        if((r<70&&g>=190&&b>=175)||(r==255&&g==162&&b==19))return 13;
        if(r>125&&r>g&&g>b*1.4f)return 12;
        if(r>=134)return 14;
        int variant=Math.floorMod(cell.x()*31+cell.z()*17+cell.x()*cell.z()*3,4);
        return switch(cell.skin()){
            case 33 -> top?variant:4;
            case 34 -> top?9:5;
            case 35 -> cell.y()==0?4:cell.y()>=2?14:15;
            case 36 -> top?15:8;
            case 37 -> top?9:14;
            case 38 -> top?15:14;
            case 39 -> top?7:8;
            default -> 15;
        };
    }
    private static void vertex(BlockPos pos,float x,float y,float z,int r,int g,int b,Vector3f normal,int ao,int tile,float u,float v){
        // Inset the outer texel by a fraction of a pixel to prevent adjacent tile bleed.
        float s=((tile&3)*16+.05f+15.9f*Math.max(0,Math.min(1,u)))/64;
        float t=((tile>>2)*16+.05f+15.9f*Math.max(0,Math.min(1,v)))/64;
        float k=tile==13?1:tile==12?1.19f:1.57f;
        builder.vertex(pos.getX()+x,pos.getY()+y,pos.getZ()+z)
            .color(Math.min(255,(int)(r*k)),Math.min(255,(int)(g*k)),Math.min(255,(int)(b*k)),ao)
            .uv(s,t).uv2(tile==13?-1:pos.getX()+pos.getZ()*16,pos.getY())
            .normal(normal.x,normal.y,normal.z).endVertex();
    }
    // A clipped overhang belongs to its support but uses its own grid square for UVs.
    private static float uvOrigin(Vector3f[] quad,int axis){
        float mid=(quad[0].get(axis)+quad[1].get(axis)+quad[2].get(axis)+quad[3].get(axis))*.25f;
        return (float)Math.floor(mid);
    }
    private static void build(TripodCells.Cell cell,int turns,BlockPos pos){
        var buf=java.nio.ByteBuffer.wrap(Geometry.faces.get(TripodCells.key(cell.x(),cell.y(),cell.z())));
        var p=new Vector3f[]{new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
        var n=new Vector3f();
        var edge=new Vector3f();
        while(buf.hasRemaining()){
            int r=buf.get()&255,g=buf.get()&255,b=buf.get()&255;
            for(var pt:p)pt.set(buf.getShort()/16384f,buf.getShort()/16384f,buf.getShort()/16384f);
            int occlusion=buf.getInt();
            p[1].sub(p[0],n).cross(p[2].sub(p[0],edge));
            if(n.lengthSquared()<1e-12f)continue;
            n.normalize();
            // Project before rotating, so clipped faces share one continuous block-local UV grid.
            boolean side=Math.abs(n.x)>Math.abs(n.z);
            boolean top=Math.abs(n.y)>=Math.max(Math.abs(n.x),Math.abs(n.z));
            int color=(r<<16)|(g<<8)|b;
            boolean display=color==0x132733||color==0x329da6||color==0x56e5f2;
            int tile=display?13:panel(cell,r,g,b,top);
            float u0=uvOrigin(p,!top&&side?2:0);
            float v0=uvOrigin(p,top?2:1);
            for(int i=0;i<turns;i++)n.set(-n.z,n.y,n.x);
            for(var pt:p){
                float x=pt.x,z=pt.z;
                for(int i=0;i<turns;i++){float tmp=x;x=1-z;z=tmp;}
                // The glass uses an even tint across chunk and block boundaries.
                float u=display?.5f:(!top&&side?pt.z:pt.x)-u0;
                float v=display?.5f:top?pt.z-v0:1-(pt.y-v0);
                vertex(pos,x,pt.y,z,r,g,b,n,occlusion>>>24,tile,u,v);
                occlusion<<=8;
            }
        }
    }
}

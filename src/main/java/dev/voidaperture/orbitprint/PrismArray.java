package dev.voidaperture.orbitprint;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import net.minecraft.client.ParticleStatus;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import static java.lang.Math.*;

/** R5 coordinates are in preview units (0.6 per block), relative to the central floor. */
final class PrismArray {
    private static final float FLOOR=-2.4f, SKY=22*.6f+FLOOR;
    private static final Map<String,VertexBuffer> parts=new HashMap<>();
    private static final Map<Printer,Motion> animations=new WeakHashMap<>();
    private static final class Motion {
        double last=-1,angle;
        float update(double seconds,int mode){
            double dt=last<0?0:max(0,seconds-last);
            last=seconds;
            if(mode!=0)angle=(angle+dt*2*PI/(mode==2?24:60))%(2*PI);
            return (float)angle;
        }
    }
    // Upload once, independent of the number of stations. No world or atlas references.
    private static void upload(String file){
        try(var stream=new GZIPInputStream(Objects.requireNonNull(PrismArray.class.getResourceAsStream(file)));
            var data=new DataInputStream(new ByteArrayInputStream(stream.readAllBytes()))){
            var b=new BufferBuilder(1<<20);
            while(data.available()>0){
                String name=data.readUTF();
                int count=data.readInt();
                byte[] raw=data.readNBytes(count*29);
                for(int mode=0;mode<3;mode++){
                    var faces=new DataInputStream(new ByteArrayInputStream(raw));
                    b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
                    for(int f=0;f<count;f++){
                        int color=faces.readInt();
                        float shade=faces.readUnsignedByte()/200f;
                        if(color==-1)color=mode==2?0x22d3ee:0x282c45;
                        if(color==-2)color=mode==0?0x333952:0xa78bfa;
                        if(mode==0&&(name.equals("gem")||name.equals("lower")||name.equals("jewel")||name.equals("coil")||name.equals("pink")||name.equals("ice")||name.equals("tip")||name.equals("cap")))shade*=.5f;
                        int alpha=name.equals("haze")?15:name.equals("corona")?46:name.equals("aura")?32:name.equals("shine")?110:name.equals("glow")?76:name.equals("halo")?74:name.equals("mist")?22:255;
                        for(int v=0;v<4;v++)b.vertex(faces.readShort()/3000f,faces.readShort()/3000f,faces.readShort()/3000f)
                            .color(min(255,(int)((color>>16&255)*shade)),min(255,(int)((color>>8&255)*shade)),
                                min(255,(int)((color&255)*shade)),alpha).endVertex();
                    }
                    var buffer=new VertexBuffer(VertexBuffer.Usage.STATIC);
                    buffer.bind();
                    buffer.upload(b.end());
                    parts.put(name+mode,buffer);
                }
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
        finally{VertexBuffer.unbind();}
    }
    private static void draw(String name,int mode,Matrix4f matrix,Matrix4f projection){
        var buffer=parts.get(name+mode);
        buffer.bind();
        buffer.drawWithShader(matrix,projection,GameRenderer.getPositionColorShader());
    }
    static void render(Printer p,double time,Matrix4f pose,Matrix4f projection,ParticleStatus particles){
        boolean minimal=particles==ParticleStatus.MINIMAL;
        boolean trio=p.prism==PrismPlan.TRIO;
        if(!parts.containsKey(trio?"jewel0":"gem0"))upload(trio?"/orbit-tripod.fx.gz":"/orbit-r5.bin.gz");
        int mode=p.visualMode;
        float angle=animations.computeIfAbsent(p,k->new Motion()).update(time,mode);
        if(trio){tripod(pose,projection,mode,time,angle,particles,TripodModels.spin(p.center()));return;}
        var floor=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose).translate(0,-.5f,0).scale(1/.6f).translate(0,-FLOOR,0);
        var sky=new Matrix4f(floor).translate(0,SKY,0);
        float lift=mode==0?0:.09f*(float)sin(time*2);
        float lower=2.17f-lift, end=SKY-.48f+lift-.64f;
        var gem=new Matrix4f(sky).rotateY(angle).translate(0,-.48f+lift,0);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        try{
            draw("gem",mode,gem,projection);
            if(p.prism==PrismPlan.R5)
                draw("cap",mode,new Matrix4f(sky).translate(0,2.02f+lift,0).rotateY(-angle*2),projection);
            draw("lower",mode,new Matrix4f(floor).translate(0,lower,0).rotateY(2*angle),projection);
            if(mode==1)draw("focus",mode,gem,projection);
            if(mode!=2)return;
            draw("flow",mode,new Matrix4f(floor).translate(0,.12f,0),projection);
            // The top of the emitter is three blocks above the foundation.
            float start=FLOOR+3*.6f;
            var beam=new Matrix4f(floor).translate(0,start,0).scale(1,end-start,1);
            draw("axis",mode,beam,projection);
            draw("helix",mode,new Matrix4f(floor).translate(0,lower,0).rotateY((float)(-time*1.55)).scale(1,end-lower,1),projection);
            draw("spark",mode,new Matrix4f(floor).translate(0,start+(float)(time*.76%1)*(end-start),0).scale(.21f,.025f*(end-start),.21f),projection);
            if(!minimal)for(int i=0;i<4;i++)for(int j=0;j<5;j++){
                double u=(time*.65+1-j*.034)%1;
                float size=(float)((.2-j*.028)*pow(sin(u*PI),.45));
                draw("spark",mode,new Matrix4f(floor).rotateY((float)(i*PI/2)).translate(0,.29f,(float)(1.46+5.86*u)).scale(size),projection);
            }
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
            try{
                float pulse=1+.13f*(float)sin(time*4);
                draw("halo",mode,beam,projection);
                if(!minimal)draw("mist",mode,new Matrix4f(beam).scale(pulse,1,pulse),projection);
            }finally{
                RenderSystem.depthMask(true);
                RenderSystem.disableBlend();
            }
        }finally{
            VertexBuffer.unbind();
            RenderSystem.enableCull();
        }
    }
    private static void tripod(Matrix4f origin,Matrix4f projection,int mode,double time,float angle,ParticleStatus particles,float spin){
        boolean minimal=particles==ParticleStatus.MINIMAL;
        float wave=(float)sin(time*1.9),lift=mode==0?0:.11f*wave;
        var base=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(origin).translate(0,-.5f,0);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        try{
            var jewel=new Matrix4f(base).translate(0,4.42f+lift,0).rotateY(angle);
            draw("jewel",mode,jewel,projection);
            var rotor=new Matrix4f(base).rotateY(spin);
            draw("pink",mode,new Matrix4f(rotor).translate(0,17.15f-lift,0),projection);
            for(int i=0;i<3;i++){
                float a=(float)(-2.29+i*2*PI/3);
                var shaft=new Matrix4f(rotor).rotateY(a).translate(0,0,11.46f);
                for(float y:new float[]{13.72f,14.25f})draw("coil",mode,new Matrix4f(shaft).translate(0,y+lift,0),projection);
                for(float y:new float[]{9.6f,18.05f}){
                    var cap=new Matrix4f(shaft).translate(0,y+lift,0).rotateY(2*angle);
                    draw("ice",mode,cap,projection);
                    draw("tip",mode,new Matrix4f(cap).translate(0,y>15?-.25f:.29f,0),projection);
                }
            }

            if(mode==0){
                TripodDrift.draw(origin,time,spin,mode,particles,lift);
                return;
            }
            float y0=5.88f+lift,len=15.48f-y0;
            var beam=new Matrix4f(base).translate(0,y0,0).scale(1,len,1);
            draw("core",mode,beam,projection);
            double phase=time*.25;
            var spiral=new Matrix4f(base).translate(0,y0,0).rotateY((float)(phase*2*PI)).scale(1,len/10.6f,1);
            if(mode==2){
                draw("spiral",mode,spiral,projection);
                if(!minimal)for(int i=0;i<2;i++){
                    double t=(phase*2+i*.5)%1,a=4*PI*t+i*PI;
                    float r=(float)(1.16*sin(PI*.5*min(1,min(t,1-t)*8)));
                    float fade=(float)min(1,min(t,1-t)*12);
                    draw("flare",mode,new Matrix4f(spiral).translate((float)cos(a)*r,10.6f*(float)t,(float)sin(a)*r)
                        .scale(.74f*fade),projection);
                }
            }
            if(!minimal){
                float pulse=(float)(.5+.5*cos(phase*8*PI));
                var glint=new Matrix4f(jewel).rotateY((float)(floor(phase*4+.5)*PI/3)).translate(0,0,1.097f);
                draw("flare",mode,glint.scale(.24f+.82f*pulse*pulse),projection);
                RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.depthMask(false);
                try{
                    draw("glow",mode,beam,projection);
                    RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                        com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
                    draw("haze",mode,beam,projection);
                    if(mode==2)draw("corona",mode,spiral,projection);
                    draw("aura",mode,new Matrix4f(jewel).scale(1+.05f*pulse),projection);
                    draw("shine",mode,jewel,projection);
                }finally{RenderSystem.defaultBlendFunc();RenderSystem.depthMask(true);RenderSystem.disableBlend();}
            }
            TripodDrift.draw(origin,time,spin,mode,particles,lift);
        }finally{VertexBuffer.unbind();RenderSystem.enableCull();}
    }

}

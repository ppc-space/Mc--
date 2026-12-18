package dev.voidaperture.orbitprint;

import java.io.*;
import java.util.zip.GZIPInputStream;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import static java.lang.Math.*;
import static dev.voidaperture.orbitprint.Blueprint.*;

/** The client never mutates inventory, world blocks or server formation. */
@Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class PrintRenderer implements BlockEntityRenderer<Printer> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(OrbitPrint.printerType,ctx->new PrintRenderer());
    }
    private static final RenderType SOLID=RenderType.entityCutoutNoCull(OrbitPrint.id("textures/block/orbit_print_white.png"));
    private static final int[] GHOST={0x42d6ff,0xbb8dff,0xffb051},BUILT={0x9eafbf,0x9670c7,0xc77c43};
    private static final int[][] FACES={{0,4,6,2},{5,1,3,7},{1,0,2,3},{4,5,7,6},{2,6,7,3},{1,5,4,0}};
    private static final float[] SHADE={.93f,.73f,.63f,.84f,1,.5f};
    private static final Mesh[] PARTS=read();
    private record Mesh(int[] colors,float[] xyz){}
    private static Mesh[] read(){
        try(var in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(
                PrintRenderer.class.getResourceAsStream("/assets/void_aperture/orbitprint/b.mesh.gz"))))){
            if(in.readInt()!=0x4f524231||in.readInt()!=13)throw new IOException("Unexpected orbit mesh header");
            Mesh[] result=new Mesh[13];
            for(int i=0;i<result.length;i++){
                int n=in.readInt();if(n<=0||n>20000)throw new IOException("Bad face count");
                int[] colors=new int[n];float[] coords=new float[12*n];
                for(int j=0;j<n;j++){
                    colors[j]=in.readInt();
                    for(int k=0;k<12;k++)coords[j*12+k]=in.readShort()/768f;
                }
                result[i]=new Mesh(colors,coords);
            }
            return result;
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    @Override public boolean shouldRenderOffScreen(Printer p){return true;}
    @Override public int getViewDistance(){return 128;}
    @Override public boolean shouldRender(Printer p,Vec3 camera){
        var a=p.getBlockPos();
        return camera.distanceToSqr(a.getX()+.5,a.getY()+16.5,a.getZ()-13.5)<128*128;
    }
    private static void vertex(VertexConsumer b,Matrix4f m,float x,float y,float z,int color,float shade){
        b.vertex(m,x,y,z).color((int)((color>>16&255)*shade),(int)((color>>8&255)*shade),(int)((color&255)*shade),255)
            .uv(.5f,.5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
    }
    private static void mesh(VertexConsumer b,PoseStack pose,int part){
        var m=pose.last().pose();Mesh data=PARTS[part];int j=0;
        for(int color:data.colors)for(int k=0;k<4;k++)vertex(b,m,data.xyz[j++],data.xyz[j++],data.xyz[j++],color,1);
    }
    private static void light(VertexConsumer b,Matrix4f m,double x,double y,double z,int c,int alpha){
        b.vertex(m,(float)x,(float)y,(float)z).color(c>>16&255,c>>8&255,c&255,alpha).endVertex();
    }
    private static void cube(VertexConsumer b,Matrix4f m,double x,double y,double z,double r,int c,int alpha){
        for(int f=0;f<6;f++)for(int id:FACES[f]){
            float u=(float)(x+((id&1)==0?-r:r)),v=(float)(y+((id&2)==0?-r:r)),w=(float)(z+((id&4)==0?-r:r));
            if(alpha<0)vertex(b,m,u,v,w,c,SHADE[f]);else light(b,m,u,v,w,c,alpha);
        }
    }
    private static void construction(Printer p,Matrix4f m,MultiBufferSource buffers,double t){
        VertexConsumer b=buffers.getBuffer(SOLID);
        for(int i=p.built.nextSetBit(0);i>=0&&i<SIZE;i=p.built.nextSetBit(i+1)){
            Cell c=PLAN.get(i);cube(b,m,c.x(),c.y(),c.z(),.489,BUILT[c.material().ordinal()],-1);
        }
        if(p.phase==Printer.Phase.IDLE)return;
        b=buffers.getBuffer(RenderType.lightning());
        for(int i=p.built.nextClearBit(0);i<SIZE;i=p.built.nextClearBit(i+1)){
            Cell c=PLAN.get(i);
            int a=(int)(39+21*cos(4*t-c.y()*.51));
            cube(b,m,c.x(),c.y(),c.z(),.454,GHOST[c.material().ordinal()],a);
        }
    }
    @Override public void render(Printer p,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        if(p.getLevel()==null||p.phase==Printer.Phase.IDLE&&p.built.isEmpty())return;
        double time=(p.getLevel().getGameTime()+(double)partial)/20d;
        pose.pushPose();
        try{
            pose.translate(.5,.5,-13.5);
            if(p.phase!=Printer.Phase.FORMED||p.built.cardinality()!=SIZE){
                construction(p,pose.last().pose(),buffers,time);return;
            }
            double age=max(0,(p.getLevel().getGameTime()-p.formedAt+(double)partial)/20d);
            VertexConsumer b=buffers.getBuffer(SOLID);
            // 分组顺序与 demo/export.cjs 一致，0 为外架，1 为封板，2–9 为八角，10–11 为断环，12 为底座光效。
            mesh(b,pose,0);
            if(age>1.82)mesh(b,pose,1);
            double slide=1-min(1,age/1.85);slide*=slide*1.9;
            for(int n=0;n<8;n++){
                pose.pushPose();
                pose.translate((n&4)==0?-slide:slide,(n&2)==0?-slide:slide,(n&1)==0?-slide:slide);
                mesh(b,pose,2+n);pose.popPose();
            }
            if(age<1.85)return;
            mesh(b,pose,12);
            for(int i=0;i<2;i++){
                pose.pushPose();pose.translate(0,16+(i==0?2.44:-2.44),0);
                pose.mulPose(new Quaternionf().rotationXYZ(i==0?-.17f:.12f,0,i==0?-.2f:.22f)
                    .rotateY((float)((time*(i==0?-.42:.42)+.74+i*.52)%(2*PI))));
                mesh(b,pose,10+i);pose.popPose();
            }
            effects(buffers.getBuffer(RenderType.lightning()),pose.last().pose(),time,age);
        }finally{pose.popPose();}
    }
    private static void effects(VertexConsumer b,Matrix4f m,double t,double age){
        // Counter-rotating particle paths run outside all four towers.
        for(int band=0;band<2;band++){
            int dir=band==0?-1:1;
            for(int j=0;j<320;j++){
                double phi=2*PI*j/320+dir*.335*t+band*.88;
                double r=15.85+band*.49+.26*sin(3*phi+.55*t);
                double y=16+dir*(5.76+9.18*cos(phi+.16*sin(.32*t)+1-band*.48));
                double wave=pow(.5+.5*cos(phi*5-dir*t*3.04+band*.88),7);
                cube(b,m,r*sin(phi),y,r*cos(phi),.051+.078*wave,
                     wave>.83?0xe7ffff:band==0?0xb99aff:0x52dfff,(int)(95+149*wave));
            }
        }
        for(int j=0;j<200;j++){
            double a=j*2.4+.35*t,y=(j*11.127+t*(1.6+j%5*.28))%33,r=16.18+.72*sin(5*j+t);
            cube(b,m,r*sin(a),y,r*cos(a),.046,j%2==0?0xbbaaff:0x7cdfff,136);
        }
        double h=min(100,(age-3)*42);
        if(h<=0)return;
        for(int layer=0;layer<4;layer++){
            int c=layer==0?0xf2ffff:layer==1?0x49caff:0x226fff;
            int alpha=switch(layer){case 0->237;case 1->116;case 2->52;default->24;};
            for(int j=0;j<16;j++){
                double a=PI*j/8,u=a+PI/8;
                for(double y=0;y<h;y+=4){
                    double top=min(h,y+4),r=radius(y,layer,t),s=radius(top,layer,t);
                    light(b,m,r*sin(a),20.44+y,r*cos(a),c,alpha);
                    light(b,m,r*sin(u),20.44+y,r*cos(u),c,alpha);
                    light(b,m,s*sin(u),20.44+top,s*cos(u),c,alpha);
                    light(b,m,s*sin(a),20.44+top,s*cos(a),c,alpha);
                }
            }
        }
        for(int i=0;i<190;i++){
            double y=(i*4.51+t*(5+i%7))%58;
            if(y>h)continue;
            double r=radius(y,2,t)+.93+.73*sin(i),a=2.4*i+y*.15;
            cube(b,m,r*sin(a),20.44+y,r*cos(a),.055,0x8de9ff,184);
        }
    }
    private static double radius(double y,int layer,double t){
        return (.43+.35*layer)*(1+.05*sin(5*t-y)+min(1.25,max(0,y-11)*.126));
    }
}

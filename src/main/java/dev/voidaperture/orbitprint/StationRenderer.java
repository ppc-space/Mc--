package dev.voidaperture.orbitprint;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import static java.lang.Math.*;
import static dev.voidaperture.orbitprint.WarpPreview.Node;

/** Time is shared with the server. All geometry here is local to the core centre. */
final class StationRenderer {
    private static final double TAU=2*PI;
    private static final RenderType DARK=RenderType.entityCutoutNoCull(ResourceLocation.parse("minecraft:textures/block/black_concrete.png"));
    private static final double[] HEIGHT={.95,1.46,1.84,2.66,4.10,4.55};
    private static double ease(double x){x=max(0,min(1,x));return x*x*(3-2*x);}
    private static void point(VertexConsumer b,Matrix4f m,double x,double y,double z,int c,int alpha){
        b.vertex(m,(float)x,(float)y,(float)z).color(c>>16&255,c>>8&255,c&255,alpha).endVertex();
    }
    // A tapered ribbon with independent pitch and radial drift.
    private static void arc(VertexConsumer b,Matrix4f m,double y,double radius,double dr,double width,
                            double angle,double length,double tilt,int color,int opacity,int count){
        for(int i=0;i<count;i++){
            for(int j=0;j<4;j++){
                double q=(i+(j==1||j==2?1:0))/(double)count,a=angle+length*q;
                double r=radius+dr*q+(j<2?0:width*(dr==0?1:1-.85*q));
                point(b,m,r*cos(a),y+tilt*sin(a),r*sin(a),color,(int)(opacity*(dr==0?1:1-q*.87)));
            }
        }
    }
    private static void beam(VertexConsumer b,Matrix4f m,double x,double z,double low,double high,double width,int rgb,int opacity){
        for(int axis=0;axis<2;axis++)for(int j=0;j<4;j++){
            double d=(j<2?1:-1)*width;
            point(b,m,x+(axis==0?d:0),j==1||j==2?high:low,z+(axis==1?d:0),rgb,opacity);
        }
    }
    private static void star(VertexConsumer b,Matrix4f m,double x,double y,double z,double size,int rgb){
        beam(b,m,x,z,y-size,y+size,size*.29,rgb,229);
        beam(b,m,x,z,y-size*.24,y+size*.24,size*.86,rgb,185);
    }
    private static void aperture(PoseStack pose,MultiBufferSource buffers,double h,double time,double scale){
        pose.pushPose();
        pose.translate(0,h,0);
        pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        pose.scale((float)scale,(float)scale,(float)scale);
        var m=pose.last().pose();
        var black=buffers.getBuffer(DARK);
        for(int i=0;i<48;i++)for(int j=0;j<4;j++){
            double a=TAU*(i+(j==1?1:0))/48,r=j<2?.435:0;
            black.vertex(m,(float)(r*cos(a)),(float)(r*sin(a)),0).color(6,13,26,255).uv(.5f,.5f)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0,0,1).endVertex();
        }
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-90));
        var b=buffers.getBuffer(RenderType.lightning());m=pose.last().pose();
        arc(b,m,-.008,.398,0,.104,0,TAU,0,0x0769eb,113,56);
        arc(b,m,-.013,.419,0,.025,0,TAU,0,0x65faff,235,56);
        for(int i=0;i<7;i++){
            double a=time*1.82+i*TAU/7;
            arc(b,m,-.016,.449,.305,.094,a,-3.52,0,i%2==0?0x22acff:0x2858c9,155,32);
            arc(b,m,-.019,.466,.235,.017,a+.08,-2.32,0,0xb1ffff,225,24);
        }
        pose.popPose();
    }
    private static void unfolding(Node n,PoseStack pose,MultiBufferSource buffers,double q){
        var job=n.lift;
        var renderer=Minecraft.getInstance().getBlockRenderer();
        for(int i=0;i<n.plan().size();i++){
            if((job.mask()&(1L<<i))==0)continue;
            var c=n.plan().get(i);
            double t=ease((q-(c.part()==0?.23:.12))/.69);
            if(t<.001)continue;
            double reach=c.tier()==1?t:.52+.48*ease(t*1.75)+.065*sin(t*PI);
            double lift=c.y()+(c.tier()==1?.22*sin(t*PI):.075*sin(t*PI));
            pose.pushPose();
            try{
                pose.translate(c.x()*reach,lift,c.z()*reach);
                float span=(float)(c.tier()==1?t:.43+.57*t);
                pose.scale(span,(float)t,span);
                pose.translate(-.5,0,-.5);
                renderer.renderSingleBlock(c.state(),pose,buffers,
                    LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            }finally{pose.popPose();}
        }
    }
    private static int spectrum(double y){
        double f=ease((y-1.75)/2.25);
        return ((int)(34+105*f)<<16)|((int)(211-119*f)<<8)|(int)(238+8*f);
    }
    private static void prismBeam(VertexConsumer b,Matrix4f m,double top,double time,boolean crown){
        // Two thin helical ribbons around a luminous square core and a softer outer sleeve.
        for(int i=0;i<96;i++){
            for(int band=0;band<3;band++)for(int side=0;side<4;side++)for(int j=0;j<4;j++){
                double y=.4+(top-.4)*(i+(j==1||j==2?1:0))/96;
                double a=(side+(j>=2?1:0))*PI/2+PI/4;
                double r=band==0?.044:band==1?.11:.19+.014*sin(6*y-time*3);
                point(b,m,r*cos(a),y,r*sin(a),band==0?0xc9fcff:spectrum(y),band==0?148:band==1?90:22);
            }
            for(int side=0;side<2;side++)for(int j=0;j<4;j++){
                double y=.4+(top-.4)*(i+(j==1||j==2?1:0))/96;
                double a=y*3.8-time*1.45+side*PI,r=.33+.035*sin(y*5-time*2);
                point(b,m,r*cos(a),y+(j<2?-.027:.027),r*sin(a),spectrum(y),215);
            }
        }
        for(int i=0;i<12;i++){
            double y=1+(top-1)*((time*.23+i*.618)%1),a=y*3.8-time*1.45+i*PI;
            star(b,m,.35*cos(a),y,.35*sin(a),.031,spectrum(y));
        }
        if(crown)star(b,m,0,6.01,0,.085+.037*sin(time*5),0xf472b6);
    }
    static void draw(Node n,float partial,PoseStack pose,MultiBufferSource buffers){
        var world=n.getLevel();
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double distance=n.getBlockPos().distToCenterSqr(camera);
        if(distance>72*72)return;
        int rank=n.visualTier;
        if(n.lastVisualTick>world.getGameTime()||world.getGameTime()-n.lastVisualTick>=6||rank<0){
            rank=n.rank;
            for(var c:n.plan()){
                if(c.tier()>rank)break;
                var at=n.getBlockPos().offset(c.x(),c.y(),c.z());
                if(!world.hasChunkAt(at)||!c.matches(world.getBlockState(at))){rank=c.tier()-1;break;}
            }
            n.visualTier=rank;n.lastVisualTick=world.getGameTime();
        }
        var job=n.lift;
        if(rank==0&&job==null)return;
        double time=(world.getGameTime()%24000+partial)/20.;
        double q=job==null?1:max(0,min(1,(world.getGameTime()-job.start()+partial)/StationLift.DURATION));
        int tier=job==null?rank:job.layer();
        double rise=ease((q-.16)/.7),h=HEIGHT[rank]+(HEIGHT[tier]-HEIGHT[rank])*rise+.034*sin(time*2.5);
        pose.pushPose();
        try{
            pose.translate(.5,0,.5);
            if(job!=null)unfolding(n,pose,buffers,q);
            if(n.prism()){
                var light=buffers.getBuffer(RenderType.lightning());
                double top=1+rank+(tier-rank)*rise;
                prismBeam(light,pose.last().pose(),min(5,top),time,rank==5);
                if(job!=null)arc(light,pose.last().pose(),.15+q*tier,2.3,0,.05,time,TAU,0,0x22d3ee,(int)(185*sin(q*PI)),72);
                return;
            }
            if(tier==5&&rise>.01)aperture(pose,buffers,h,time,rise);
            var b=buffers.getBuffer(RenderType.lightning());var m=pose.last().pose();
            double top=tier==5?h-.38*rise:h;
            beam(b,m,0,0,1,top,.044,0x83f7ff,207);
            beam(b,m,0,0,1,top,.18,0x1675ff,61);
            if(tier<5||rise<.4)star(b,m,0,h,0,.12+.029*tier,0xc4ffff);
            double r=.16+.13*rank+rise*.13*(tier-rank);
            for(int i=0;i<4;i++){
                double a=time*1.24+i*PI/2;
                arc(b,m,h-.09,r,0,.033,a,1.29,.047,0x4cebff,208,16);
                if(tier>=3)arc(b,m,h-.14,r+.14,0,.023,-a,.88,-.125,0x436dff,181,13);
                if(tier>=4)arc(b,m,h-.21,r+.22,0,.021,a,.49,.13,0xffbc60,184,10);
            }
            if(distance<40*40)for(int i=0;i<6+tier*3;i++){
                double f=(time*.27+i*.618)%1,a=TAU*f+i*2.4,rho=r+.16+.09*sin(i);
                star(b,m,cos(a)*rho,h+.54*(f-.5)+sin(a)*.16,sin(a)*rho,.036*sin(PI*f),i%4==0?0xffcf81:0x74faff);
            }
            if(job==null)return;
            double sweep=ease(q*2.5),height=.12+(tier+.24)*ease((q-.14)/.82);
            int opacity=(int)(217*sin(PI*q));
            arc(b,m,height,.22+1.8*sweep,0,.043,0,TAU,0,0x55faff,opacity,84);
            arc(b,m,height+.1,.22+1.82*sweep,0,.12,0,TAU,0,0x167aff,opacity/3,84);
            for(int i=0;i<4;i++){
                double a=i*PI/2+PI/4;
                beam(b,m,cos(a)*1.41,sin(a)*1.41,.18,height,.032,0x56caff,opacity);
                arc(b,m,.18,1.96*sweep,0,.08,a+q*TAU,1.2,0,0x37baff,opacity,18);
            }
            for(int i=0;i<40;i++){
                double f=(q*1.8+i*.618)%1,a=i*2.4+q*4;
                star(b,m,cos(a)*1.83*sweep,height*f,sin(a)*1.83*sweep,.072*sin(PI*q)*sin(PI*f),0xb2ffff);
            }
        }finally{pose.popPose();}
    }
}

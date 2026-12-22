package dev.voidaperture.orbitprint;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import static java.lang.Math.*;
import static dev.voidaperture.orbitprint.WarpPreview.Node;

/** Time is shared with the server. All geometry here is local to the core centre. */
final class StationRenderer {
    private static final double TAU=2*PI;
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
        double rise=ease((q-.16)/.7);
        pose.pushPose();
        try{
            pose.translate(.5,0,.5);
            if(job==null){
                PrismLight.draw(pose,buffers,rank,time,Math.sqrt(distance));
                return;
            }
            unfolding(n,pose,buffers,q);
            var light=buffers.getBuffer(RenderType.lightning());
            double top=1+rank+(tier-rank)*rise;
            prismBeam(light,pose.last().pose(),min(5,top),time,rank==5);
            arc(light,pose.last().pose(),.15+q*tier,2.3,0,.05,time,TAU,0,0x22d3ee,(int)(185*sin(q*PI)),72);
        }finally{pose.popPose();}
    }
}
